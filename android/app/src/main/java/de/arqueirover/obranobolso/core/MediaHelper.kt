package de.arqueirover.obranobolso.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import de.arqueirover.obranobolso.data.FotoEntity
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Nomes, miniaturas e cópias das fotos. O arquivo guardado nunca é alterado aqui. */
object Midia {
    private val PROIBIDOS = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
    private val CARIMBO = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

    /** Sem os caracteres proibidos em arquivos. */
    fun nomeArquivo(nome: String) = nome.replace(PROIBIDOS, " ").replace(Regex("\\s+"), " ").trim(' ', '.').take(80)

    /** "Nome da obra (ou cliente)_2026-12-13_22-39-05", sem caracteres proibidos em arquivos. */
    fun nomeBase(obraNome: String, cliente: String, capturadaEm: String, fuso: ZoneId = ZoneId.systemDefault()): String {
        val origem = obraNome.ifBlank { cliente }.ifBlank { "Obra" }
        val limpo = nomeArquivo(origem).take(60).ifBlank { "Obra" }
        val quando = runCatching { CARIMBO.withZone(fuso).format(Instant.parse(capturadaEm)) }.getOrDefault("sem-data")
        return "${limpo}_$quando"
    }

    /** Nome de cada foto da obra; repetidas no mesmo segundo ganham (2), (3)… na ordem de captura. */
    fun nomes(fotos: List<FotoEntity>, obraNome: String, cliente: String): Map<String, String> {
        val usados = HashMap<String, Int>()
        return fotos.sortedWith(compareBy({ it.capturadaEm }, { it.id })).associate { f ->
            val base = nomeBase(obraNome, cliente, f.capturadaEm)
            val n = (usados[base] ?: 0) + 1
            usados[base] = n
            f.id to if (n == 1) "$base.jpg" else "$base ($n).jpg"
        }
    }

    private fun ehJpeg(arquivo: File): Boolean = runCatching {
        arquivo.inputStream().use { it.read() == 0xFF && it.read() == 0xD8 }
    }.getOrDefault(false)

    /** JPEG original da foto (reconstruído do JPEG XL quando preciso). */
    fun jpegDaFoto(context: Context, foto: FotoEntity, bridge: CoreBridge = CoreBridgeNativo): File? {
        val origem = File(foto.caminhoLocal)
        if (!origem.isFile) return null
        if (ehJpeg(origem)) return origem
        // O nome do arquivo entra no cache: foto girada em outro aparelho tem arquivo novo.
        val destino = File(context.cacheDir, "vista/${origem.nameWithoutExtension}.jpg")
        if (!ehJpeg(destino)) {
            destino.parentFile?.mkdirs()
            bridge.reconstruirJxlParaJpeg(origem, destino)
        }
        return destino.takeIf { ehJpeg(it) }
    }

    /** Decodifica já girada conforme o EXIF, com o lado maior próximo de `ladoMax`. */
    fun decodificar(jpeg: File, ladoMax: Int): Bitmap? {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(jpeg.absolutePath, limites)
        var amostra = 1
        while (maxOf(limites.outWidth, limites.outHeight) / (amostra * 2) >= ladoMax) amostra *= 2
        val bmp = BitmapFactory.decodeFile(jpeg.absolutePath, BitmapFactory.Options().apply { inSampleSize = amostra })
            ?: return null
        val graus = runCatching {
            when (ExifInterface(jpeg.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (graus == 0f) return bmp
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(graus) }, true)
    }

    /** Miniatura leve de 360 px na pasta `_thumbnails` (padrão Steam Screenshots), já na orientação certa. */
    fun miniatura(context: Context, foto: FotoEntity): Bitmap? {
        val dirObra = File(foto.caminhoLocal).parentFile
        val arquivo = File(dirObra, "_thumbnails/${foto.id}.jpg")
        BitmapFactory.decodeFile(arquivo.absolutePath)?.let { return it }
        val legado = File(dirObra, "thumbs/${foto.id}.r.jpg")
        BitmapFactory.decodeFile(legado.absolutePath)?.let { return it }
        val jpeg = jpegDaFoto(context, foto) ?: return foto.caminhoMiniatura?.let { BitmapFactory.decodeFile(it) }
        val bmp = decodificar(jpeg, 360) ?: return null
        runCatching {
            arquivo.parentFile?.mkdirs()
            arquivo.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        }
        return bmp
    }

    /** Desenha o texto da legenda no canto escolhido, sobre uma cópia da foto. */
    fun desenharLegenda(bmp: Bitmap, legenda: Legenda): Bitmap {
        val copia = bmp.copy(Bitmap.Config.ARGB_8888, true)
        val tela = Canvas(copia)
        // Pelo lado menor: o texto sai do mesmo tamanho em pé e deitado.
        val tamanho = minOf(copia.width, copia.height) * Legenda.ESCALAS[legenda.tamanho.coerceIn(0, 2)]
        val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = tamanho
            typeface = Typeface.create(
                when (legenda.fonte) {
                    "serif" -> Typeface.SERIF
                    "mono" -> Typeface.MONOSPACE
                    else -> Typeface.SANS_SERIF
                },
                if (legenda.negrito) Typeface.BOLD else Typeface.NORMAL,
            )
        }
        val fundo = Paint().apply { color = Color.argb(150, 0, 0, 0) }
        val margem = tamanho * 0.6f
        val linhas = legenda.texto.lines().take(6)
        val largura = linhas.maxOf { tinta.measureText(it) }.coerceAtMost(copia.width - margem * 2)
        val alturaLinha = tamanho * 1.3f
        val altura = alturaLinha * linhas.size
        val x = if (legenda.canto.endsWith("e")) margem else copia.width - margem - largura
        val y = if (legenda.canto.startsWith("s")) margem else copia.height - margem - altura
        tela.drawRect(x - margem / 2, y - margem / 3, x + largura + margem / 2, y + altura + margem / 3, fundo)
        linhas.forEachIndexed { i, linha -> tela.drawText(linha, x, y + alturaLinha * i + tamanho, tinta) }
        return copia
    }

    /**
     * Copia as fotos para "Imagens/Obra no Bolso". Sem legenda, a cópia é o JPEG original;
     * com legenda, o texto é desenhado na cópia. Devolve quantas foram salvas.
     */
    fun baixar(context: Context, fotos: List<FotoEntity>, nomes: Map<String, String>): Int = fotos.count { foto ->
        runCatching {
            val jpeg = jpegDaFoto(context, foto) ?: return@runCatching false
            val nome = nomes[foto.id] ?: "${foto.id}.jpg"
            val legenda = Legenda.ler(foto.legendaJson)
            val escrever: (java.io.OutputStream) -> Unit = { saida ->
                if (legenda.texto.isBlank()) {
                    jpeg.inputStream().use { it.copyTo(saida) }
                } else {
                    val bmp = checkNotNull(decodificar(jpeg, 4000))
                    desenharLegenda(bmp, legenda).compress(Bitmap.CompressFormat.JPEG, 95, saida)
                }
            }
            if (Build.VERSION.SDK_INT >= 29) {
                val valores = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, nome)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$PASTA")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores))
                try {
                    checkNotNull(resolver.openOutputStream(uri)).use(escrever)
                    resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val pasta = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), PASTA)
                pasta.mkdirs()
                var destino = File(pasta, nome)
                var n = 2
                // Nunca sobrescreve um arquivo que já existe.
                while (destino.exists()) destino = File(pasta, "${nome.removeSuffix(".jpg")} ($n).jpg").also { n++ }
                destino.outputStream().use(escrever)
                MediaScannerConnection.scanFile(context, arrayOf(destino.absolutePath), null, null)
            }
            true
        }.getOrDefault(false)
    }

    private const val PASTA = "Obra no Bolso"
}
