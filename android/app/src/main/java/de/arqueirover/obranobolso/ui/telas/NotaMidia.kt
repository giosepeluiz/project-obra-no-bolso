package de.arqueirover.obranobolso.ui.telas

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import de.arqueirover.obranobolso.R
import java.io.File
import java.util.UUID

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
fun GravadorNota(obraId: String, onGravado: (tipo: String, arquivo: File) -> Unit) {
    val context = LocalContext.current
    val entregar by rememberUpdatedState(onGravado)
    val semPermissao = stringResource(R.string.notas_erro_midia)
    fun avisar() = Toast.makeText(context, semPermissao, Toast.LENGTH_LONG).show()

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

    val alvo = Modifier.defaultMinSize(minHeight = 48.dp)
    if (gravador != null) {
        OutlinedButton(onClick = ::pararAudio, modifier = alvo.fillMaxWidth()) {
            Text("■ ${stringResource(R.string.notas_gravando)} · ${stringResource(R.string.notas_parar)}")
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                if (permitido(context, Manifest.permission.RECORD_AUDIO)) gravarAudio()
                else pedirMicrofone.launch(Manifest.permission.RECORD_AUDIO)
            },
            modifier = alvo.weight(1f),
        ) { Text(stringResource(R.string.notas_gravar_audio)) }
        OutlinedButton(
            onClick = {
                val permissoes = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                if (permissoes.all { permitido(context, it) }) abrirCamera() else pedirCamera.launch(permissoes)
            },
            modifier = alvo.weight(1f),
        ) { Text(stringResource(R.string.notas_gravar_video)) }
    }
}

/** Ouve o áudio aqui mesmo; o vídeo abre no reprodutor do aparelho. */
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

    OutlinedButton(
        onClick = {
            if (tocando != null) {
                parar()
                return@OutlinedButton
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
            }.onFailure { Toast.makeText(context, erro, Toast.LENGTH_LONG).show() }
        },
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
    ) {
        Text(
            when {
                tocando != null -> "■ ${stringResource(R.string.notas_parar_ouvir)}"
                tipo == "audio" -> "▶ ${stringResource(R.string.notas_ouvir)}"
                else -> "▶ ${stringResource(R.string.notas_ver_video)}"
            }
        )
    }
}
