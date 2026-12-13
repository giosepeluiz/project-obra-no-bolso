package de.arqueirover.obranobolso.nucleo

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Compressor de vídeo para a seção "Acesso à obra" usando AndroidX Media3 Transformer (Apache-2.0),
 * com suporte explícito ao interruptor "Silenciar áudio antes de enviar".
 */
object VideoAcessoCompressor {
    @OptIn(UnstableApi::class)
    suspend fun comprimirVideo(
        context: Context,
        origemUri: Uri,
        destinoArquivo: File,
        mutarAudio: Boolean,
        aoProgresso: (Int) -> Unit,
    ): File = withContext(Dispatchers.Main) {
        destinoArquivo.parentFile?.mkdirs()
        if (destinoArquivo.exists()) {
            destinoArquivo.delete()
        }

        val mediaItem = MediaItem.fromUri(origemUri)
        val edited = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(mutarAudio)
            .build()

        suspendCancellableCoroutine { cont ->
            val handler = Handler(Looper.getMainLooper())
            val holder = ProgressHolder()
            var finalizado = false

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finalizado = true
                        aoProgresso(100)
                        if (cont.isActive) {
                            cont.resume(destinoArquivo)
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        finalizado = true
                        if (cont.isActive) {
                            cont.resumeWithException(exportException)
                        }
                    }
                })
                .build()

            transformer.start(edited, destinoArquivo.absolutePath)

            val updater = object : Runnable {
                override fun run() {
                    if (finalizado || !cont.isActive) return
                    val state = transformer.getProgress(holder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        aoProgresso(holder.progress.coerceIn(0, 99))
                    }
                    handler.postDelayed(this, 200L)
                }
            }
            handler.postDelayed(updater, 150L)

            cont.invokeOnCancellation {
                finalizado = true
                handler.removeCallbacks(updater)
                transformer.cancel()
            }
        }
    }
}
