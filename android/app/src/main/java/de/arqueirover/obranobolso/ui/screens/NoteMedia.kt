package de.arqueirover.obranobolso.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import de.arqueirover.obranobolso.ui.common.ToastBus
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun novaGravacao(context: Context, obraId: String, extensao: String): File {
    val pasta = File(context.filesDir, "midia/$obraId/notas").apply { mkdirs() }
    return File(pasta, "nota_${UUID.randomUUID()}.$extensao")
}

private fun uriDe(context: Context, arquivo: File) =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivo)

private fun permitido(context: Context, permissao: String) =
    ContextCompat.checkSelfPermission(context, permissao) == PackageManager.PERMISSION_GRANTED

/**
 * Grava áudio dentro do app e vídeo pela câmera do aparelho. Ao parar (ou sair da tela),
 * a gravação é guardada sozinha.
 */
@Composable
fun GravadorNota(
    obraId: String,
    pedido: String?, // "audio" | "video": começa a gravar
    onPedidoAtendido: () -> Unit,
    onGravado: (tipo: String, arquivo: File) -> Unit,
) {
    val context = LocalContext.current
    val entregar by rememberUpdatedState(onGravado)
    val semPermissao = stringResource(R.string.notas_erro_midia)
    fun avisar() = ToastBus.aviso(semPermissao)

    var gravador by remember { mutableStateOf<MediaRecorder?>(null) }
    var audio by remember { mutableStateOf<File?>(null) }
    // Sobrevive à troca de tela enquanto a câmera está aberta.
    var video by rememberSaveable { mutableStateOf<String?>(null) }

    fun pararAudio() {
        val g = gravador ?: return
        gravador = null
        // stop() falha se nada chegou a ser gravado; nesse caso não há o que guardar.
        val ok = runCatching { g.stop() }.isSuccess
        g.release()
        audio?.let { if (ok) entregar("audio", it) else it.delete() }
    }
    DisposableEffect(obraId) { onDispose { pararAudio() } }

    fun gravarAudio() {
        val destino = novaGravacao(context, obraId, "m4a")
        val g = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        runCatching {
            g.setAudioSource(MediaRecorder.AudioSource.MIC)
            g.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            g.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            g.setOutputFile(destino.absolutePath)
            g.prepare()
            g.start()
            audio = destino
            gravador = g
        }.onFailure {
            g.release()
            destino.delete()
            avisar()
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { _ ->
        // Algumas câmeras respondem "falhou" mesmo tendo gravado: vale o arquivo.
        video?.let { caminho ->
            val arquivo = File(caminho)
            if (arquivo.length() > 0) entregar("video", arquivo) else arquivo.delete()
        }
        video = null
    }
    fun abrirCamera() {
        val destino = novaGravacao(context, obraId, "mp4")
        video = destino.absolutePath
        try {
            camera.launch(uriDe(context, destino))
        } catch (_: ActivityNotFoundException) {
            video = null
            avisar()
        }
    }

    val pedirMicrofone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) gravarAudio() else avisar()
    }
    val pedirCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.all { concedida -> concedida }) abrirCamera() else avisar()
    }

    LaunchedEffect(pedido) {
        when (pedido) {
            "audio" -> if (permitido(context, Manifest.permission.RECORD_AUDIO)) gravarAudio()
            else pedirMicrofone.launch(Manifest.permission.RECORD_AUDIO)
            "video" -> {
                val permissoes = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                if (permissoes.all { permitido(context, it) }) abrirCamera() else pedirCamera.launch(permissoes)
            }
            else -> return@LaunchedEffect
        }
        onPedidoAtendido()
    }
    if (gravador != null) {
        Button(onClick = ::pararAudio, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
            Text("■ ${stringResource(R.string.notas_gravando)} · ${stringResource(R.string.notas_parar)}")
        }
    }
}

private val ALTURAS_ONDA = floatArrayOf(
    0.28f, 0.52f, 0.36f, 0.78f, 0.62f, 0.92f, 0.45f, 0.70f, 0.85f,
    0.40f, 0.65f, 0.95f, 0.55f, 0.74f, 0.38f, 0.60f, 0.44f, 0.26f,
)

/** Pré-visualização com Play ao meio: ondas sonoras para áudio e primeiro frame real para vídeo. */
@Composable
fun TocadorNota(tipo: String, caminho: String) {
    val context = LocalContext.current
    var tocando by remember(caminho) { mutableStateOf<MediaPlayer?>(null) }
    val erro = stringResource(R.string.notas_erro_midia)
    fun parar() {
        tocando?.release()
        tocando = null
    }
    DisposableEffect(caminho) { onDispose { parar() } }

    fun acionar() {
        if (tocando != null) {
            parar()
            return
        }
        runCatching {
            if (tipo == "audio") {
                tocando = MediaPlayer().apply {
                    setDataSource(caminho)
                    setOnCompletionListener { parar() }
                    prepare()
                    start()
                }
            } else {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uriDe(context, File(caminho)), "video/mp4")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            }
        }.onFailure { ToastBus.erro(erro) }
    }

    if (tipo == "audio") {
        val corOnda = if (tocando != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        val descricao = stringResource(if (tocando != null) R.string.notas_parar_ouvir else R.string.notas_ouvir)
        Surface(
            shape = FormaBotao,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(FormaBotao)
                .clickable(onClick = ::acionar),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 14.dp)) {
                    val total = ALTURAS_ONDA.size
                    val passo = size.width / total
                    val larguraBarra = (passo * 0.48f).coerceAtLeast(3.dp.toPx())
                    ALTURAS_ONDA.forEachIndexed { idx, fator ->
                        val h = size.height * fator
                        val x = idx * passo + (passo - larguraBarra) / 2f
                        val y = (size.height - h) / 2f
                        drawRoundRect(
                            color = corOnda,
                            topLeft = Offset(x, y),
                            size = Size(larguraBarra, h),
                            cornerRadius = CornerRadius(larguraBarra / 2f, larguraBarra / 2f),
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                ) {
                    Icon(
                        if (tocando != null) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = descricao,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    } else {
        var quadro by remember(caminho) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(caminho) {
            quadro = withContext(Dispatchers.IO) {
                runCatching {
                    val ret = MediaMetadataRetriever()
                    try {
                        ret.setDataSource(caminho)
                        ret.getFrameAtTime(0)
                    } finally {
                        ret.release()
                    }
                }.getOrNull()
            }
        }
        Surface(
            shape = FormaBotao,
            color = Color(0xFF15191E),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(FormaBotao)
                .clickable(onClick = ::acionar),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val bmp = quadro
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = stringResource(R.string.notas_ver_video),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
                } else {
                    Icon(
                        Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(36.dp),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.62f), CircleShape),
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.notas_ver_video),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
    }
}
