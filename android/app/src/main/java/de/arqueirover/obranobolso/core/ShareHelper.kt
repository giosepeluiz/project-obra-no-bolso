package de.arqueirover.obranobolso.core

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import de.arqueirover.obranobolso.data.FotoEntity
import java.io.File

/**
 * Envio para o WhatsApp. Vão sempre CÓPIAS, na pasta de cache do app, com um nome legível;
 * os arquivos guardados não são tocados nem expostos. Quem escolhe o contato e confirma é a pessoa.
 */
object Compartilhar {
    private const val VALIDADE_MS = 24 * 60 * 60 * 1000L

    private fun pasta(context: Context): File {
        val dir = File(context.cacheDir, "export/enviar").apply { mkdirs() }
        // Cópias antigas saem; as recentes ficam porque o WhatsApp pode ainda estar lendo.
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > VALIDADE_MS }?.forEach { it.delete() }
        return dir
    }

    /** Cópias em JPEG, com o texto sobre a foto quando houver. Chamar fora da tela principal. */
    fun copiasDeFotos(context: Context, fotos: List<FotoEntity>, nomes: Map<String, String>): List<File> {
        val dir = pasta(context)
        return fotos.mapNotNull { foto ->
            runCatching {
                val jpeg = Midia.jpegDaFoto(context, foto) ?: return@runCatching null
                val destino = File(dir, nomes[foto.id] ?: "${foto.id}.jpg")
                val legenda = Legenda.ler(foto.legendaJson)
                if (legenda.texto.isBlank()) {
                    jpeg.copyTo(destino, overwrite = true)
                } else {
                    val bmp = checkNotNull(Midia.decodificar(jpeg, 4000))
                    destino.outputStream().use { Midia.desenharLegenda(bmp, legenda).compress(Bitmap.CompressFormat.JPEG, 95, it) }
                }
                destino.setLastModified(System.currentTimeMillis())
                destino
            }.getOrNull()
        }
    }

    /** Cópia de um áudio, vídeo ou desenho, mantendo a extensão. */
    fun copiaDeArquivo(context: Context, caminho: String, nome: String): File? = runCatching {
        val origem = File(caminho)
        val destino = File(pasta(context), "$nome.${origem.extension}")
        origem.copyTo(destino, overwrite = true)
        destino.setLastModified(System.currentTimeMillis())
        destino
    }.getOrNull()

    fun tipoMime(arquivos: List<File>): String {
        val tipos = arquivos.map {
            when (it.extension.lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "pdf" -> "application/pdf"
                "eml" -> "message/rfc822"
                "txt" -> "text/plain"
                else -> "*/*"
            }
        }.distinct()
        return when {
            tipos.isEmpty() -> "text/plain"
            tipos.size == 1 -> tipos[0]
            else -> "*/*"
        }
    }

    /**
     * Abre o WhatsApp (ou o WhatsApp Business) com os arquivos e o texto. Sem nenhum dos dois,
     * abre a lista de compartilhamento do aparelho. Devolve falso se nada pôde ser aberto.
     */
    fun enviar(context: Context, arquivos: List<File>, texto: String = ""): Boolean {
        if (arquivos.isEmpty() && texto.isBlank()) return false
        val uris = ArrayList<Uri>(arquivos.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
        val pedido = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            type = tipoMime(arquivos)
            if (texto.isNotBlank()) putExtra(Intent.EXTRA_TEXT, texto)
            if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0])
            if (uris.isNotEmpty()) {
                // A permissão de leitura acompanha os itens do ClipData.
                clipData = ClipData.newRawUri(null, uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        for (pacote in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                context.startActivity(Intent(pedido).setPackage(pacote))
                return true
            } catch (_: ActivityNotFoundException) {
                // Tenta o próximo.
            }
        }
        return runCatching { context.startActivity(Intent.createChooser(pedido, null)) }.isSuccess
    }
}
