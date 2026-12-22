package de.arqueirover.obranobolso.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.media.MediaActionSound
import android.os.SystemClock
import android.view.GestureDetector
import android.view.OrientationEventListener
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.ZoomState
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.CameraRecursos
import de.arqueirover.obranobolso.core.CapacidadesCamera
import de.arqueirover.obranobolso.core.Legenda
import de.arqueirover.obranobolso.core.Midia
import de.arqueirover.obranobolso.core.ObraRepository
import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.girarQuartos
import de.arqueirover.obranobolso.ui.common.Vazio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Limite para uma foto em andamento não prender a tela se a câmera travar. */
private const val ESPERA_FOTO_MS = 10_000L

private const val FLASH_DESLIGADO = 0
private const val FLASH_AUTO = 1
private const val FLASH_LIGADO = 2
private const val FLASH_LANTERNA = 3

/** Procura uma câmera física traseira ultra-angular separada, quando o sistema não a expõe via minZoomRatio. */
@OptIn(ExperimentalCamera2Interop::class)
private fun descobrirUltraWideExterna(provider: ProcessCameraProvider): Pair<String, Float?>? {
    val principal = runCatching {
        CameraSelector.DEFAULT_BACK_CAMERA.filter(provider.availableCameraInfos).firstOrNull()
    }.getOrNull() ?: return null
    val principalId = runCatching { Camera2CameraInfo.from(principal).cameraId }.getOrNull()
    val focalPrincipal = runCatching {
        Camera2CameraInfo.from(principal)
            .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.minOrNull()
    }.getOrNull() ?: return null

    var melhorId: String? = null
    var menorFocal = focalPrincipal
    for (info in provider.availableCameraInfos) {
        val c2 = runCatching { Camera2CameraInfo.from(info) }.getOrNull() ?: continue
        val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING) ?: continue
        if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
        if (c2.cameraId == principalId) continue
        val focal = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.minOrNull() ?: continue
        if (focal < focalPrincipal * 0.85f && focal < menorFocal) {
            menorFocal = focal
            melhorId = c2.cameraId
        }
    }
    return melhorId?.let { id ->
        id to CameraRecursos.estimarRazaoUltraWide(menorFocal, focalPrincipal)
    }
}

/** Zoom, exposição e foco que a câmera oferece neste modo. */
private fun capacidades(info: CameraInfo): CapacidadesCamera {
    val zoom = info.zoomState.value
    val ponto = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f)
    return CapacidadesCamera(
        zoomMin = zoom?.minZoomRatio ?: 1f,
        zoomMax = zoom?.maxZoomRatio ?: 1f,
        exposicao = info.exposureState.isExposureCompensationSupported,
        focoAoTocar = info.isFocusMeteringSupported(FocusMeteringAction.Builder(ponto, FocusMeteringAction.FLAG_AF).build()),
    )
}

/**
 * Seletor com o tratamento de imagem do fabricante (automático ou, na falta dele, HDR), que junta vários
 * quadros numa foto mais nítida. O modo noturno fica de fora por demorar. `null` = o aparelho não tem.
 */
private fun seletorTratado(provider: ProcessCameraProvider, extensoes: ExtensionsManager, base: CameraSelector): CameraSelector? =
    runCatching {
        val normal = capacidades(provider.getCameraInfo(base))
        listOf(ExtensionMode.AUTO, ExtensionMode.HDR)
            .filter { extensoes.isExtensionAvailable(base, it) }
            .filter { modo ->
                val previsto = runCatching { extensoes.getEstimatedCaptureLatencyRange(base, modo)?.upper }.getOrNull()
                previsto == null || previsto <= CameraRecursos.FOTO_LENTA_MS
            }
            .map { extensoes.getExtensionEnabledCameraSelector(base, it) }
            .firstOrNull { CameraRecursos.tratamentoServe(normal, capacidades(provider.getCameraInfo(it))) }
    }.getOrNull()

/** Texto que vai sair na foto, mostrado ao vivo sobre a câmera e virado conforme o celular. */
@Composable
internal fun BoxScope.LegendaNaCamera(legenda: Legenda, quartos: Int, onEditar: () -> Unit) {
    if (legenda.texto.isEmpty()) return
    // O texto acompanha o celular: em pé ou deitado, fica legível e no mesmo canto da foto.
    val canto = when (CameraRecursos.cantoNaTela(legenda.canto, quartos)) {
        "se" -> Alignment.TopStart
        "sd" -> Alignment.TopEnd
        "id" -> Alignment.BottomEnd
        else -> Alignment.BottomStart
    }
    Surface(
        color = Color.Black.copy(alpha = 0.6f),
        modifier = Modifier.align(canto)
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 148.dp)
            .girarQuartos(quartos)
            .clickable { onEditar() },
    ) {
        Text(
            legenda.texto,
            color = Color.White,
            fontSize = listOf(13.sp, 18.sp, 26.sp)[legenda.tamanho.coerceIn(0, 2)],
            fontWeight = if (legenda.negrito) FontWeight.Bold else FontWeight.Normal,
            fontFamily = when (legenda.fonte) {
                "serif" -> FontFamily.Serif
                "mono" -> FontFamily.Monospace
                else -> FontFamily.SansSerif
            },
            modifier = Modifier.padding(8.dp),
        )
    }
}

@SuppressLint("ClickableViewAccessibility")
@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun CameraSequenciaScreen(
    obraId: String,
    contextoFoto: String,
    usarJxl: Boolean,
    repository: ObraRepository,
    equipamentoId: String? = null,
    onVoltar: () -> Unit,
) {
    val fechar by rememberUpdatedState(onVoltar)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var temPermissao by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var temAudio by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { temPermissao = it }
    val pedirAudio = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { temAudio = it }

    val somObturador = remember {
        runCatching {
            MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK) }
        }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { somObturador?.release() } }
    }

    val permiteVideo = contextoFoto != "desenho_tecnico"
    var modoVideo by rememberSaveable { mutableStateOf(false) }
    var mutarAudio by rememberSaveable { mutableStateOf(false) }
    var gravacaoAtiva by remember { mutableStateOf<Recording?>(null) }
    var segundosGravando by remember { mutableIntStateOf(0) }
    var processandoVideo by remember { mutableStateOf(false) }

    var tiradas by rememberSaveable { mutableIntStateOf(0) }
    var ultima by remember { mutableStateOf<Bitmap?>(null) }
    var erroMsg by remember { mutableStateOf<String?>(null) }
    var modoFlash by rememberSaveable { mutableIntStateOf(FLASH_DESLIGADO) }
    var temFlash by remember { mutableStateOf(false) }

    // Estado da câmera ativa, lentes e recursos do aparelho
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraAtiva by remember { mutableStateOf<Camera?>(null) }
    var usandoFrontal by rememberSaveable { mutableStateOf(false) }
    var temFrontal by remember { mutableStateOf(false) }
    var cameraIdExternaAtiva by remember { mutableStateOf<String?>(null) }
    var ultraWideDescoberta by remember { mutableStateOf<Pair<String, Float?>?>(null) }
    var zoomPendente by remember { mutableFloatStateOf(1.0f) }
    var aplicarZoomPendente by remember { mutableStateOf(false) }

    // Zoom contínuo, presets e sliders
    var zoomAtual by remember { mutableFloatStateOf(1.0f) }
    var zoomMin by remember { mutableFloatStateOf(1.0f) }
    var zoomMax by remember { mutableFloatStateOf(1.0f) }
    var mostrarZoomFino by remember { mutableStateOf(false) }
    var pinchAtivo by remember { mutableStateOf(false) }
    var seloZoomSeq by remember { mutableIntStateOf(0) }

    // Exposição EV
    var expMin by remember { mutableIntStateOf(0) }
    var expMax by remember { mutableIntStateOf(0) }
    var expPasso by remember { mutableFloatStateOf(0f) }
    var expIndice by remember { mutableIntStateOf(0) }
    var mostrarExposicao by remember { mutableStateOf(false) }

    // Grade 3x3 e indicador de foco ao tocar na tela
    var mostrarGrade by rememberSaveable { mutableStateOf(false) }
    var pontoFoco by remember { mutableStateOf<Offset?>(null) }
    var focoSeq by remember { mutableIntStateOf(0) }

    // A legenda escrita vale para as próximas fotos da sequência.
    var legendaJson by rememberSaveable { mutableStateOf("") }
    var editarLegenda by remember { mutableStateOf(false) }
    val legenda = Legenda.ler(legendaJson)

    // Qualidade máxima: espera o foco e a luz acertarem antes do clique e usa a melhor redução de ruído do
    // aparelho. A compressão fica nos 95 de antes, para a foto não pesar mais sem ganho visível.
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setJpegQuality(95).build()
    }
    var extensoes by remember { mutableStateOf<ExtensionsManager?>(null) }
    var tratamentoLento by rememberSaveable { mutableStateOf(false) }
    var tratamentoAtivo by remember { mutableStateOf(false) }
    var fotografando by remember { mutableIntStateOf(0) }
    var guardando by remember { mutableIntStateOf(0) }
    var saindo by remember { mutableStateOf(false) }
    // Sair logo depois do clique não pode perder a foto: a tela só fecha com tudo guardado.
    val sair: () -> Unit = { saindo = true }
    LaunchedEffect(saindo) {
        if (saindo) {
            withTimeoutOrNull(ESPERA_FOTO_MS) { snapshotFlow { fotografando + guardando }.first { it == 0 } }
            fechar()
        }
    }
    // O tratamento do fabricante junta vários quadros e não combina com o flash nem com a lanterna.
    val querTratamento = !tratamentoLento && modoFlash == FLASH_DESLIGADO && !modoVideo
    val rotacaoTela = LocalView.current.display?.rotation ?: 0
    var rotacaoCelular by remember { mutableIntStateOf(rotacaoTela) }
    val videoCapture = remember {
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
            .build()
        VideoCapture.withOutput(recorder)
    }
    // A foto sai na posição real do celular (pelo sensor), não na da tela: com a rotação automática
    // desligada a tela fica sempre em pé, e uma foto tirada com o celular deitado saía virada.
    DisposableEffect(imageCapture, videoCapture) {
        val ouvinte = object : OrientationEventListener(context) {
            override fun onOrientationChanged(graus: Int) {
                val rot = CameraRecursos.rotacaoDoAparelho(graus, imageCapture.targetRotation) ?: return
                rotacaoCelular = rot
                if (imageCapture.targetRotation != rot) imageCapture.targetRotation = rot
                if (videoCapture.targetRotation != rot) videoCapture.targetRotation = rot
            }
        }
        if (ouvinte.canDetectOrientation()) ouvinte.enable()
        onDispose { ouvinte.disable() }
    }

    imageCapture.flashMode = when (modoFlash) {
        FLASH_LIGADO -> ImageCapture.FLASH_MODE_ON
        FLASH_AUTO -> ImageCapture.FLASH_MODE_AUTO
        else -> ImageCapture.FLASH_MODE_OFF
    }

    LaunchedEffect(gravacaoAtiva != null) {
        if (gravacaoAtiva != null) {
            segundosGravando = 0
            while (gravacaoAtiva != null) {
                delay(1000)
                segundosGravando += 1
            }
        } else {
            segundosGravando = 0
        }
    }

    BackHandler {
        if (gravacaoAtiva != null) {
            runCatching { gravacaoAtiva?.stop() }
            gravacaoAtiva = null
        }
        sair()
    }

    LaunchedEffect(focoSeq) {
        if (focoSeq > 0) {
            delay(1400)
            pontoFoco = null
        }
    }
    LaunchedEffect(seloZoomSeq) {
        if (seloZoomSeq > 0) {
            delay(1100)
            pinchAtivo = false
        }
    }

    val alternarFrontal: () -> Unit by rememberUpdatedState {
        if (temFrontal) {
            cameraIdExternaAtiva = null
            aplicarZoomPendente = false
            mostrarZoomFino = false
            mostrarExposicao = false
            usandoFrontal = !usandoFrontal
        }
    }

    if (!temPermissao) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Vazio(Icones.Camera, stringResource(R.string.camera_permissao))
            Button(onClick = { pedirPermissao.launch(Manifest.permission.CAMERA) }) {
                Text(stringResource(R.string.camera_permitir))
            }
            Button(onClick = onVoltar, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.comum_voltar))
            }
        }
        return
    }

    // Obtém o ProcessCameraProvider uma vez quando há permissão
    LaunchedEffect(temPermissao) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                temFrontal = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                ultraWideDescoberta = descobrirUltraWideExterna(provider)
                // Espera um pouco pelos recursos do fabricante, para não abrir a câmera duas vezes.
                val ext = ExtensionsManager.getInstanceAsync(context, provider)
                ext.addListener({
                    extensoes = runCatching { ext.get() }.getOrNull()
                    cameraProvider = provider
                }, ContextCompat.getMainExecutor(context))
                scope.launch {
                    delay(1_500)
                    cameraProvider = provider
                }
            }.onFailure { erroMsg = it.message }
        }, ContextCompat.getMainExecutor(context))
    }

    // Faz o bind/rebind da câmera sempre que mudar provider, frontal, lente externa ou modo foto/vídeo
    LaunchedEffect(cameraProvider, extensoes, querTratamento, previewViewRef, usandoFrontal, cameraIdExternaAtiva, modoVideo) {
        val provider = cameraProvider ?: return@LaunchedEffect
        val pv = previewViewRef ?: return@LaunchedEffect
        // Reabrir a câmera cancela a foto em andamento: espera ela terminar.
        withTimeoutOrNull(ESPERA_FOTO_MS) { snapshotFlow { fotografando }.first { it == 0 } }
        val preview = Preview.Builder().build().also { it.surfaceProvider = pv.surfaceProvider }
        val seletor = when {
            !usandoFrontal && cameraIdExternaAtiva != null -> CameraSelector.Builder()
                .addCameraFilter { lista ->
                    val alvo = lista.filter { runCatching { Camera2CameraInfo.from(it).cameraId == cameraIdExternaAtiva }.getOrDefault(false) }
                    alvo.ifEmpty { CameraSelector.DEFAULT_BACK_CAMERA.filter(lista) }
                }
                .build()
            usandoFrontal -> CameraSelector.DEFAULT_FRONT_CAMERA
            else -> CameraSelector.DEFAULT_BACK_CAMERA
        }
        runCatching {
            cameraAtiva?.cameraControl?.enableTorch(false)
            provider.unbindAll()
            val tratado = extensoes?.takeIf { querTratamento }?.let { seletorTratado(provider, it, seletor) }
            tratamentoAtivo = false
            val cam = if (modoVideo) {
                provider.bindToLifecycle(lifecycleOwner, seletor, preview, videoCapture)
            } else {
                // Se o recurso do fabricante falhar, a câmera abre no modo normal.
                tratado?.let { runCatching { provider.bindToLifecycle(lifecycleOwner, it, preview, imageCapture) }.getOrNull() }
                    ?.also { tratamentoAtivo = true }
                    ?: run {
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, seletor, preview, imageCapture)
                    }
            }
            cameraAtiva = cam
            // Pela câmera normal: com o tratamento ligado o flash pode não ser anunciado, e o botão sumiria.
            temFlash = runCatching { provider.getCameraInfo(seletor).hasFlashUnit() }.getOrDefault(cam.cameraInfo.hasFlashUnit())
            if (!temFlash && modoFlash != FLASH_DESLIGADO) {
                modoFlash = FLASH_DESLIGADO
            } else if (temFlash && modoFlash == FLASH_LANTERNA) {
                cam.cameraControl.enableTorch(true)
            }
            val exp = cam.cameraInfo.exposureState
            if (exp.isExposureCompensationSupported) {
                expMin = exp.exposureCompensationRange.lower
                expMax = exp.exposureCompensationRange.upper
                expPasso = exp.exposureCompensationStep.toFloat()
                expIndice = exp.exposureCompensationIndex
            } else {
                expMin = 0
                expMax = 0
                expPasso = 0f
                expIndice = 0
                mostrarExposicao = false
            }
            if (aplicarZoomPendente) {
                val zs = cam.cameraInfo.zoomState.value
                val minZ = zs?.minZoomRatio ?: 1.0f
                val maxZ = zs?.maxZoomRatio ?: 1.0f
                cam.cameraControl.setZoomRatio(zoomPendente.coerceIn(minZ, maxZ))
                aplicarZoomPendente = false
            }
            erroMsg = null
        }.onFailure { erroMsg = it.message }
    }

    // Observa mudanças de zoom e garante desligamento da lanterna ao sair
    DisposableEffect(cameraAtiva) {
        val cam = cameraAtiva
        val observer = Observer<ZoomState> { zs ->
            zoomAtual = zs.zoomRatio
            zoomMin = zs.minZoomRatio
            zoomMax = zs.maxZoomRatio
        }
        cam?.cameraInfo?.zoomState?.observe(lifecycleOwner, observer)
        onDispose {
            cam?.cameraInfo?.zoomState?.removeObserver(observer)
            cam?.cameraControl?.enableTorch(false)
        }
    }

    // Mantém a lanterna sincronizada ao alternar o modo de flash
    LaunchedEffect(cameraAtiva, modoFlash, temFlash) {
        val cam = cameraAtiva ?: return@LaunchedEffect
        if (temFlash) {
            cam.cameraControl.enableTorch(modoFlash == FLASH_LANTERNA)
        }
    }

    val presets = remember(zoomMin, zoomMax, usandoFrontal, ultraWideDescoberta) {
        val uw = if (!usandoFrontal) ultraWideDescoberta else null
        CameraRecursos.calcularPresetsZoom(
            minZoom = zoomMin,
            maxZoom = zoomMax,
            ultraWideCameraId = uw?.first,
            ultraWideRatioEstimado = uw?.second,
        )
    }

    fun fotografar() {
        if (saindo) return
        val temp = File(context.cacheDir, "cap_${System.currentTimeMillis()}.jpg")
        val texto = legendaJson
        val inicio = SystemClock.elapsedRealtime()
        val sozinha = fotografando == 0
        val comTratamento = tratamentoAtivo
        fotografando += 1
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(temp).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                // O som sai na hora do clique de verdade, já com o foco feito: até lá, celular parado.
                override fun onCaptureStarted() {
                    runCatching { somObturador?.play(MediaActionSound.SHUTTER_CLICK) }
                }

                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    fotografando -= 1
                    guardando += 1
                    if (comTratamento && sozinha && SystemClock.elapsedRealtime() - inicio > CameraRecursos.FOTO_LENTA_MS) {
                        zoomPendente = zoomAtual
                        aplicarZoomPendente = true
                        tratamentoLento = true
                    }
                    scope.launch {
                        runCatching {
                            // Garante flush em disco antes do processamento JXL
                            FileOutputStream(temp, true).use { it.fd.sync() }
                            val foto = repository.registrarFotoJpeg(
                                obraId = obraId,
                                contexto = contextoFoto,
                                arquivoJpegTemp = temp,
                                usarJxl = usarJxl,
                                legendaJson = texto,
                                equipamentoId = equipamentoId,
                            )
                            tiradas += 1
                            ultima = withContext(Dispatchers.IO) { Midia.miniatura(context, foto) }
                        }.onFailure { erroMsg = it.message }
                        guardando -= 1
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    fotografando -= 1
                    erroMsg = exception.message
                }
            },
        )
    }

    @SuppressLint("MissingPermission")
    fun alternarGravacaoVideo() {
        val ativa = gravacaoAtiva
        if (ativa != null) {
            runCatching { ativa.stop() }
            gravacaoAtiva = null
            return
        }
        if (processandoVideo) return
        val temp = File(context.cacheDir, "vid_${System.currentTimeMillis()}.mp4")
        val saida = FileOutputOptions.Builder(temp).build()
        var pendente = videoCapture.output.prepareRecording(context, saida)
        if (!mutarAudio && temAudio) {
            pendente = pendente.withAudioEnabled()
        }
        gravacaoAtiva = pendente.start(ContextCompat.getMainExecutor(context)) { evento ->
            if (evento is VideoRecordEvent.Finalize) {
                gravacaoAtiva = null
                if (evento.hasError()) {
                    temp.delete()
                    erroMsg = evento.cause?.message ?: "Falha ao gravar vídeo"
                } else {
                    processandoVideo = true
                    scope.launch {
                        runCatching {
                            repository.registrarVideoCamera(obraId, temp, mutarAudio)
                            tiradas += 1
                        }.onFailure { erroMsg = it.message }
                        processandoVideo = false
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val pv = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FIT_CENTER
                }
                val scaleDetector = ScaleGestureDetector(
                    ctx,
                    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        override fun onScale(detector: ScaleGestureDetector): Boolean {
                            val cam = cameraAtiva ?: return false
                            val zs = cam.cameraInfo.zoomState.value ?: return false
                            val novo = CameraRecursos.calcularZoomPinch(
                                atual = zs.zoomRatio,
                                fatorEscala = detector.scaleFactor,
                                minZoom = zs.minZoomRatio,
                                maxZoom = zs.maxZoomRatio,
                            )
                            cam.cameraControl.setZoomRatio(novo)
                            pinchAtivo = true
                            seloZoomSeq += 1
                            return true
                        }
                    },
                )
                val gestureDetector = GestureDetector(
                    ctx,
                    object : GestureDetector.SimpleOnGestureListener() {
                        override fun onDown(e: MotionEvent): Boolean = true

                        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                            if (scaleDetector.isInProgress) return false
                            val cam = cameraAtiva ?: return false
                            val ponto = pv.meteringPointFactory.createPoint(e.x, e.y)
                            val acao = FocusMeteringAction.Builder(
                                ponto,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(acao)
                            pontoFoco = Offset(e.x, e.y)
                            focoSeq += 1
                            return true
                        }

                        override fun onDoubleTap(e: MotionEvent): Boolean {
                            if (scaleDetector.isInProgress) return false
                            alternarFrontal()
                            return true
                        }
                    },
                )
                pv.setOnTouchListener { _, event ->
                    scaleDetector.onTouchEvent(event)
                    gestureDetector.onTouchEvent(event)
                    true
                }
                previewViewRef = pv
                pv
            },
        )

        if (mostrarGrade) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cor = Color.White.copy(alpha = 0.35f)
                val traco = 1.dp.toPx()
                for (i in 1..2) {
                    val x = size.width * (i / 3f)
                    drawLine(cor, Offset(x, 0f), Offset(x, size.height), strokeWidth = traco)
                    val y = size.height * (i / 3f)
                    drawLine(cor, Offset(0f, y), Offset(size.width, y), strokeWidth = traco)
                }
            }
        }

        // Anel visual temporário onde o usuário tocou para focar/medir
        pontoFoco?.let { pos ->
            Box(
                modifier = Modifier
                    .offset { IntOffset((pos.x - 36.dp.toPx()).roundToInt(), (pos.y - 36.dp.toPx()).roundToInt()) }
                    .size(72.dp)
                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    if (gravacaoAtiva != null) {
                        runCatching { gravacaoAtiva?.stop() }
                        gravacaoAtiva = null
                    }
                    sair()
                }) {
                    Icon(Icones.Esq, contentDescription = stringResource(R.string.comum_voltar), tint = Color.White)
                }
                if (modoVideo && gravacaoAtiva != null) {
                    val mm = segundosGravando / 60
                    val ss = segundosGravando % 60
                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFD92D20)) {
                        Text(
                            String.format(java.util.Locale.US, "%02d:%02d", mm, ss),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (modoVideo) {
                        IconButton(onClick = {
                            if (!temAudio && mutarAudio) pedirAudio.launch(Manifest.permission.RECORD_AUDIO)
                            mutarAudio = !mutarAudio
                        }) {
                            Icon(
                                if (mutarAudio || !temAudio) Icones.Mudo else Icones.Som,
                                contentDescription = stringResource(R.string.acesso_sem_audio),
                                tint = if (mutarAudio || !temAudio) Color(0xFFF97066) else Color.White,
                            )
                        }
                    }
                    IconButton(onClick = { mostrarGrade = !mostrarGrade }) {
                        Icon(
                            if (mostrarGrade) Icones.Grade else Icones.GradeNao,
                            contentDescription = stringResource(R.string.camera_grade),
                            tint = if (mostrarGrade) MaterialTheme.colorScheme.primary else Color.White,
                        )
                    }
                    if (expMin < expMax) {
                        IconButton(onClick = { mostrarExposicao = !mostrarExposicao }) {
                            Icon(
                                Icones.Exposicao,
                                contentDescription = stringResource(R.string.camera_exposicao),
                                tint = if (mostrarExposicao || expIndice != 0) MaterialTheme.colorScheme.primary else Color.White,
                            )
                        }
                    }
                    if (temFrontal) {
                        IconButton(onClick = alternarFrontal) {
                            Icon(
                                Icones.CameraVira,
                                contentDescription = stringResource(R.string.camera_trocar),
                                tint = Color.White,
                            )
                        }
                    }
                    IconButton(onClick = { editarLegenda = true }) {
                        Icon(
                            Icones.Texto,
                            contentDescription = stringResource(R.string.legenda_titulo),
                            tint = if (legenda.texto.isEmpty()) Color.White else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = mostrarExposicao && expMin < expMax) {
                val evValor = expIndice * expPasso
                val evTexto = if (expIndice == 0) "0 EV" else String.format(Locale.US, "%+.1f EV", evValor)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(evTexto, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = expIndice.toFloat(),
                        onValueChange = { v ->
                            val idx = v.roundToInt().coerceIn(expMin, expMax)
                            expIndice = idx
                            cameraAtiva?.cameraControl?.setExposureCompensationIndex(idx)
                        },
                        valueRange = expMin.toFloat()..expMax.toFloat(),
                        steps = (expMax - expMin - 1).coerceAtLeast(0),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                    )
                }
            }
        }

        LegendaNaCamera(legenda, CameraRecursos.quartosNaTela(rotacaoCelular, rotacaoTela)) { editarLegenda = true }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            erroMsg?.let { Text(it, color = Color(0xFFF97066), style = MaterialTheme.typography.bodySmall) }

            AnimatedVisibility(visible = pinchAtivo && !mostrarZoomFino, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                ) {
                    Text(
                        CameraRecursos.formatarZoom(zoomAtual),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            AnimatedVisibility(visible = mostrarZoomFino && zoomMax > zoomMin + 0.05f) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        CameraRecursos.formatarZoom(zoomAtual),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Slider(
                        value = zoomAtual.coerceIn(zoomMin, zoomMax),
                        onValueChange = { novo ->
                            cameraAtiva?.cameraControl?.setZoomRatio(novo)
                        },
                        valueRange = zoomMin..zoomMax,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f),
                        ),
                    )
                }
            }

            // Seletor rápido de lentes (0.6x, 1x, 2x, 3x, 5x conforme hardware)
            if (presets.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    presets.forEach { preset ->
                        val selecionado = if (preset.cameraIdExterna != null) {
                            cameraIdExternaAtiva == preset.cameraIdExterna
                        } else {
                            cameraIdExternaAtiva == null && abs(zoomAtual - preset.zoomAlvo) < 0.22f
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (selecionado) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (selecionado) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .clickable {
                                    if (selecionado) {
                                        if (zoomMax > zoomMin + 0.05f) mostrarZoomFino = !mostrarZoomFino
                                    } else if (preset.cameraIdExterna != null) {
                                        mostrarZoomFino = false
                                        aplicarZoomPendente = false
                                        cameraIdExternaAtiva = preset.cameraIdExterna
                                    } else if (cameraIdExternaAtiva != null) {
                                        zoomPendente = preset.zoomAlvo
                                        aplicarZoomPendente = true
                                        cameraIdExternaAtiva = null
                                    } else {
                                        cameraAtiva?.cameraControl?.setZoomRatio(preset.zoomAlvo.coerceIn(zoomMin, zoomMax))
                                    }
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (selecionado && cameraIdExternaAtiva == null && !mostrarZoomFino && abs(zoomAtual - preset.zoomAlvo) >= 0.1f) {
                                        CameraRecursos.formatarZoom(zoomAtual)
                                    } else {
                                        preset.rotulo
                                    },
                                    color = if (selecionado) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (selecionado) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            if (permiteVideo && gravacaoAtiva == null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (!modoVideo) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (!modoVideo) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f)),
                        modifier = Modifier.clickable { modoVideo = false },
                    ) {
                        Text(
                            stringResource(R.string.camera_modo_foto),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (modoVideo) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (modoVideo) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f)),
                        modifier = Modifier.clickable {
                            modoVideo = true
                            if (!temAudio) pedirAudio.launch(Manifest.permission.RECORD_AUDIO)
                        },
                    ) {
                        Text(
                            stringResource(R.string.camera_modo_video),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Box(Modifier.fillMaxWidth()) {
                // Última foto deslocada e contador grande de capturas; tocar volta à galeria.
                Box(Modifier.align(Alignment.CenterStart).padding(top = 8.dp, end = 8.dp)) {
                    Box(
                        Modifier
                            .padding(top = 6.dp, end = 6.dp)
                            .size(62.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = sair),
                    ) {
                        ultima?.let {
                            Image(
                                it.asImageBitmap(),
                                contentDescription = stringResource(R.string.camera_ultima),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                    if (tiradas > 0) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            border = BorderStroke(1.5.dp, Color.White),
                            modifier = Modifier.align(Alignment.TopEnd).defaultMinSize(minWidth = 28.dp, minHeight = 28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(
                                    "$tiradas",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }
                if (modoVideo) {
                    val gravando = gravacaoAtiva != null
                    FilledIconButton(
                        onClick = ::alternarGravacaoVideo,
                        shape = CircleShape,
                        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color(0xFFD92D20),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.align(Alignment.Center).size(76.dp).border(3.dp, Color.White, CircleShape),
                    ) {
                        Icon(
                            if (gravando) Icones.Parar else Icones.Gravar,
                            contentDescription = stringResource(if (gravando) R.string.camera_parar_video else R.string.camera_gravar_video),
                            modifier = Modifier.size(36.dp),
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = ::fotografar,
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.Center).size(76.dp),
                    ) {
                        Icon(Icones.Camera, contentDescription = stringResource(R.string.camera_fotografar), modifier = Modifier.size(36.dp))
                    }
                    if (fotografando > 0 || saindo) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center).size(84.dp))
                    }
                }
                if (temFlash) {
                    IconButton(
                        onClick = {
                            // Ligar ou desligar o flash pode reabrir a câmera: o zoom continua onde estava.
                            zoomPendente = zoomAtual
                            aplicarZoomPendente = tratamentoAtivo || modoFlash == FLASH_LANTERNA
                            modoFlash = when (modoFlash) {
                                FLASH_DESLIGADO -> FLASH_AUTO
                                FLASH_AUTO -> FLASH_LIGADO
                                FLASH_LIGADO -> FLASH_LANTERNA
                                else -> FLASH_DESLIGADO
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).size(56.dp),
                    ) {
                        val (icone, nome) = when (modoFlash) {
                            FLASH_LIGADO -> Icones.Raio to R.string.camera_flash_ligado
                            FLASH_AUTO -> Icones.RaioAuto to R.string.camera_flash_auto
                            FLASH_LANTERNA -> Icones.Lanterna to R.string.camera_lanterna
                            else -> Icones.RaioNao to R.string.camera_flash_desligado
                        }
                        Icon(
                            icone,
                            contentDescription = stringResource(nome),
                            tint = if (modoFlash == FLASH_LANTERNA) MaterialTheme.colorScheme.primary else Color.White,
                        )
                    }
                }
            }
        }
    }

    if (editarLegenda) {
        LegendaEditor(
            inicial = legenda,
            onAplicar = { legendaJson = if (it.texto.isBlank()) "" else it.gravarSobre("") },
            onFechar = { editarLegenda = false },
        )
    }
}
