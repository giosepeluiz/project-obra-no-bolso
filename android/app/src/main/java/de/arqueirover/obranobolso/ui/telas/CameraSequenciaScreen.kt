package de.arqueirover.obranobolso.ui.telas

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.nucleo.Legenda
import de.arqueirover.obranobolso.nucleo.Midia
import de.arqueirover.obranobolso.nucleo.ObraRepository
import de.arqueirover.obranobolso.ui.comum.Vazio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun CameraSequenciaScreen(
    obraId: String,
    contextoFoto: String,
    usarJxl: Boolean,
    repository: ObraRepository,
    onVoltar: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var temPermissao by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { temPermissao = it }

    var tiradas by rememberSaveable { mutableIntStateOf(0) }
    var ultima by remember { mutableStateOf<Bitmap?>(null) }
    var erroMsg by remember { mutableStateOf<String?>(null) }
    var flash by rememberSaveable { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var temFlash by remember { mutableStateOf(true) }
    // A legenda escrita vale para as próximas fotos da sequência.
    var legendaJson by rememberSaveable { mutableStateOf("") }
    var editarLegenda by remember { mutableStateOf(false) }
    val legenda = Legenda.ler(legendaJson)

    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    imageCapture.flashMode = flash
    BackHandler(onBack = onVoltar)

    if (!temPermissao) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Vazio(Icons.Rounded.CameraAlt, stringResource(R.string.camera_permissao))
            Button(onClick = { pedirPermissao.launch(Manifest.permission.CAMERA) }) {
                Text(stringResource(R.string.camera_permitir))
            }
            Button(onClick = onVoltar, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.comum_voltar))
            }
        }
        return
    }

    fun fotografar() {
        val temp = File(context.cacheDir, "cap_${System.currentTimeMillis()}.jpg")
        val texto = legendaJson
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(temp).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    scope.launch {
                        runCatching {
                            // Garante flush em disco antes do processamento JXL
                            FileOutputStream(temp, true).use { it.fd.sync() }
                            val foto = repository.registrarFotoJpeg(obraId, contextoFoto, temp, usarJxl, texto)
                            tiradas += 1
                            ultima = withContext(Dispatchers.IO) { Midia.miniatura(context, foto) }
                        }.onFailure { erroMsg = it.message }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    erroMsg = exception.message
                }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    val provider = future.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                    runCatching {
                        provider.unbindAll()
                        val camera = provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture,
                        )
                        temFlash = camera.cameraInfo.hasFlashUnit()
                    }.onFailure { erroMsg = it.message }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
        )

        Row(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f)).statusBarsPadding().padding(4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onVoltar) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.comum_voltar), tint = Color.White)
            }
            IconButton(onClick = { editarLegenda = true }) {
                Icon(
                    Icons.Rounded.TextFields,
                    contentDescription = stringResource(R.string.legenda_titulo),
                    tint = if (legenda.texto.isEmpty()) Color.White else MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (legenda.texto.isNotEmpty()) {
            val canto = when (legenda.canto) {
                "se" -> Alignment.TopStart
                "sd" -> Alignment.TopEnd
                "id" -> Alignment.BottomEnd
                else -> Alignment.BottomStart
            }
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.align(canto)
                    .statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 120.dp)
                    .clickable { editarLegenda = true },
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

        Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f)).navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            erroMsg?.let { Text(it, color = Color(0xFFF97066), style = MaterialTheme.typography.bodySmall) }
            Box(Modifier.fillMaxWidth()) {
                // Última foto e quantas foram tiradas; tocar volta à galeria.
                Box(Modifier.align(Alignment.CenterStart)) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.15f)).clickable(onClick = onVoltar),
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
                    if (tiradas > 0) Badge(Modifier.align(Alignment.TopEnd)) { Text("$tiradas") }
                }
                FilledIconButton(
                    onClick = ::fotografar,
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.Center).size(76.dp),
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = stringResource(R.string.camera_fotografar), modifier = Modifier.size(36.dp))
                }
                if (temFlash) {
                    IconButton(
                        onClick = {
                            flash = when (flash) {
                                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                                else -> ImageCapture.FLASH_MODE_OFF
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).size(56.dp),
                    ) {
                        val (icone, nome) = when (flash) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn to R.string.camera_flash_ligado
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto to R.string.camera_flash_auto
                            else -> Icons.Rounded.FlashOff to R.string.camera_flash_desligado
                        }
                        Icon(icone, contentDescription = stringResource(nome), tint = Color.White)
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
