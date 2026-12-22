package de.arqueirover.obranobolso.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.Etiqueta
import de.arqueirover.obranobolso.core.ItemCatalogo
import de.arqueirover.obranobolso.core.PalavraLida
import de.arqueirover.obranobolso.ui.common.Icones
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

private val AZUL = Color(0xFF4C8DFF)

/** Pausa entre leituras: o texto acompanha a câmera sem aquecer o aparelho. */
private const val PAUSA_LEITURA_MS = 250L

/** A parte da imagem que se vê na tela, já em pé. */
private fun ImageProxy.visivel(): Bitmap {
    val inteira = toBitmap()
    val r = cropRect
    val gira = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(inteira, r.left, r.top, r.width(), r.height(), gira, true)
}

private fun guardar(context: Context, quadro: Bitmap): File {
    val dir = File(context.filesDir, "midia/leituras").apply { mkdirs() }
    return File(dir, "captura_${System.currentTimeMillis()}.jpg").also { f ->
        FileOutputStream(f).use {
            quadro.compress(Bitmap.CompressFormat.JPEG, 92, it)
            it.fd.sync()
        }
    }
}

/**
 * Lê a etiqueta com a câmera aberta: o texto aparece marcado ao vivo e escolhe-se por cima da imagem.
 * Se o equipamento estiver na lista de encastres, preenche sem perguntar.
 */
@Composable
fun CameraEtiqueta(
    lista: List<ItemCatalogo>,
    onReconhecido: (ItemCatalogo, File?) -> Unit,
    onTexto: (String, File?) -> Unit,
    onFechar: () -> Unit,
) {
    Dialog(onFechar, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            (view.parent as? DialogWindowProvider)?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { }
        }
        val context = LocalContext.current
        val dono = LocalLifecycleOwner.current
        var permitida by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
        var falhou by remember { mutableStateOf(false) }
        val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) permitida = true else falhou = true }
        LaunchedEffect(Unit) { if (!permitida) pedir.launch(Manifest.permission.CAMERA) }

        val procurador = remember(lista) { Etiqueta(lista) }
        val procuradorAtual by rememberUpdatedState(procurador)
        val achou by rememberUpdatedState(onReconhecido)
        var lida by remember { mutableStateOf<Pair<Bitmap, List<PalavraLida>>?>(null) }
        // Ao começar a escolher, a imagem para no quadro que foi lido.
        var parada by remember { mutableStateOf<Pair<Bitmap, List<PalavraLida>>?>(null) }
        val paradaAgora by rememberUpdatedState(parada)
        var camera by remember { mutableStateOf<Camera?>(null) }
        var lanterna by remember { mutableStateOf(false) }
        val previa = remember {
            PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        }

        DisposableEffect(permitida) {
            if (!permitida) return@DisposableEffect onDispose { }
            val fila = Executors.newSingleThreadExecutor()
            val leitor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val principal = ContextCompat.getMainExecutor(context)
            val futuro = ProcessCameraProvider.getInstance(context)
            var vivo = true
            var provedor: ProcessCameraProvider? = null
            var ligados: UseCaseGroup? = null
            var anterior: ItemCatalogo? = null

            fun ler(imagem: ImageProxy) {
                val quadro = imagem.use { if (!vivo || paradaAgora != null) null else runCatching { it.visivel() }.getOrNull() } ?: return
                val texto = runCatching { Tasks.await(leitor.process(InputImage.fromBitmap(quadro, 0))) }.getOrNull() ?: return
                val palavras = texto.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { e ->
                    e.boundingBox?.let { b ->
                        PalavraLida(e.text, b.left.toFloat() / quadro.width, b.top.toFloat() / quadro.height, b.width().toFloat() / quadro.width, b.height().toFloat() / quadro.height)
                    }
                }.take(300)
                val item = procuradorAtual.achar(texto.text)
                // Duas leituras seguidas iguais: um quadro tremido não preenche nada sozinho.
                val certo = item != null && item == anterior
                anterior = item
                val foto = if (certo && vivo && paradaAgora == null) runCatching { guardar(context, quadro) }.getOrNull() else null
                principal.execute {
                    if (!vivo || paradaAgora != null) {
                        foto?.delete()
                        return@execute
                    }
                    lida = quadro to palavras
                    if (certo && item != null) {
                        vivo = false
                        achou(item, foto)
                    }
                }
                Thread.sleep(PAUSA_LEITURA_MS)
            }

            fun abrir() {
                if (!vivo) return
                // O recorte da análise só bate com o que se vê depois de a prévia ter tamanho.
                val porta = previa.viewPort ?: return previa.post { abrir() }.let { }
                runCatching {
                    val p = futuro.get()
                    provedor = p
                    val preview = Preview.Builder().build().apply { surfaceProvider = previa.surfaceProvider }
                    val analise = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                                .build(),
                        )
                        .build()
                        .apply { setAnalyzer(fila) { runCatching { ler(it) } } }
                    val grupo = UseCaseGroup.Builder().setViewPort(porta).addUseCase(preview).addUseCase(analise).build()
                    ligados = grupo
                    camera = p.bindToLifecycle(dono, CameraSelector.DEFAULT_BACK_CAMERA, grupo)
                }.onFailure { falhou = true }
            }
            futuro.addListener({ abrir() }, principal)
            onDispose {
                vivo = false
                ligados?.let { g -> provedor?.unbind(*g.useCases.toTypedArray()) }
                fila.shutdownNow()
                leitor.close()
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (permitida) AndroidView({ previa }, Modifier.fillMaxSize())
            parada?.let { Image(it.first.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
            CamadaEtiqueta(
                palavras = (parada ?: lida)?.second.orEmpty(),
                parada = parada != null,
                erro = if (falhou) stringResource(R.string.etiqueta_sem_camera) else "",
                lanterna = lanterna.takeIf { camera?.cameraInfo?.hasFlashUnit() == true },
                onLanterna = { lanterna = !lanterna; camera?.cameraControl?.enableTorch(lanterna) },
                onTocar = { if (parada == null) parada = lida },
                onContinuar = { lida = null; parada = null },
                onUsar = { t -> onTexto(t, parada?.let { p -> runCatching { guardar(context, p.first) }.getOrNull() }) },
                onFechar = onFechar,
            )
        }
    }
}

/** O texto lido sobre a imagem: tocar escolhe uma palavra, arrastar escolhe as do meio. */
@Composable
internal fun CamadaEtiqueta(
    palavras: List<PalavraLida>,
    parada: Boolean,
    erro: String,
    /** Nulo: o aparelho não tem lanterna. */
    lanterna: Boolean?,
    onLanterna: () -> Unit,
    onTocar: () -> Unit,
    onContinuar: () -> Unit,
    onUsar: (String) -> Unit,
    onFechar: () -> Unit,
) {
    var marcadas by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val lidas by rememberUpdatedState(palavras)
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val toque = awaitFirstDown()
                    fun em(o: Offset, folga: Float) = Etiqueta.palavraEm(lidas, o.x / size.width, o.y / size.height, folga)
                    val de = em(toque.position, 0.03f)
                    if (de < 0) return@awaitEachGesture
                    onTocar()
                    val antes = marcadas
                    var andou = false
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == toque.id } ?: break
                        val i = em(c.position, 1f)
                        if (i >= 0 && (andou || i != de)) {
                            andou = true
                            marcadas = antes + (minOf(de, i)..maxOf(de, i))
                        }
                        c.consume()
                        if (!c.pressed) break
                    }
                    if (!andou) marcadas = if (de in antes) antes - de else antes + de
                }
            },
        ) {
            palavras.forEachIndexed { i, p ->
                val sim = i in marcadas
                Box(
                    Modifier
                        .offset(maxWidth * p.x, maxHeight * p.y)
                        .size(maxWidth * p.w, maxHeight * p.h)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (sim) AZUL.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.28f))
                        .semantics {
                            contentDescription = p.texto
                            selected = sim
                            onClick { onTocar(); marcadas = if (i in marcadas) marcadas - i else marcadas + i; true }
                        },
                )
            }
        }
        val fundo = Color.Black.copy(alpha = 0.6f)
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().background(fundo).safeDrawingPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onFechar) { Icon(Icones.Fechar, stringResource(R.string.comum_fechar), tint = Color.White) }
            Text(
                stringResource(if (parada) R.string.etiqueta_escolher else R.string.etiqueta_apontar),
                Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodyMedium,
            )
            if (lanterna != null && !parada) IconButton(onLanterna) {
                Icon(if (lanterna) Icones.Lanterna else Icones.RaioNao, stringResource(R.string.etiqueta_lanterna), tint = Color.White)
            }
        }
        val escolhido = marcadas.sorted().mapNotNull { palavras.getOrNull(it)?.texto }.joinToString(" ").take(200)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(fundo).safeDrawingPadding().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val aviso = erro.ifEmpty { if (escolhido.isNotEmpty()) "“$escolhido”" else if (palavras.isEmpty()) stringResource(R.string.etiqueta_procurando) else "" }
            if (aviso.isNotEmpty()) Text(aviso, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (parada) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton({ marcadas = emptySet(); onContinuar() }) { Text(stringResource(R.string.etiqueta_continuar), color = Color.White) }
                Button({ onUsar(escolhido) }, enabled = escolhido.isNotEmpty()) { Text(stringResource(R.string.catalogo_usar)) }
            }
        }
    }
}
