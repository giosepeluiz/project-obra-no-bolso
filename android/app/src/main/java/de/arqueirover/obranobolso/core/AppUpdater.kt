package de.arqueirover.obranobolso.core

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant

data class AssetReleaseAndroid(
    val nome: String,
    val urlDownload: String,
)

data class ReleasePublicadaAndroid(
    val versao: String,
    val notas: String,
    val urlPagina: String,
    val assets: List<AssetReleaseAndroid>,
)

data class InfoAtualizacaoAndroid(
    val versaoAtual: String,
    val disponivel: Boolean,
    val semRelease: Boolean,
    val versaoNova: String? = null,
    val notas: String = "",
    val urlPagina: String? = null,
    val nomeAsset: String? = null,
    val urlAsset: String? = null,
    val sha256Esperado: String? = null,
    val verificadaEm: String = "",
)

/**
 * Verificador e aplicador seguro de atualizações:
 * fonte única de releases, proteção anti-downgrade, verificação SHA-256 e transporte HTTPS.
 */
object AtualizadorApp {
    private const val LIMITE_BYTES = 400L * 1024 * 1024

    /** Só baixa arquivos de release deste repositório no GitHub, por HTTPS (a URL vem de um JSON de rede). */
    fun urlDeReleaseOficial(url: String): Boolean {
        val u = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        return u.scheme == "https" && u.host == "github.com" && u.port == -1 && u.userInfo == null &&
            (u.rawPath ?: "").startsWith("/giosepeluiz/project-obra-no-bolso/releases/download/")
    }

    const val REPOSITORIO_RELEASES = "giosepeluiz/project-obra-no-bolso"
    const val API_RELEASES_GITHUB =
        "https://api.github.com/repos/$REPOSITORIO_RELEASES/releases/latest"

    fun parseSemver(versao: String): Triple<Int, Int, Int>? {
        val limpo = versao.trim().removePrefix("v").substringBefore('-')
        val partes = limpo.split('.')
        if (partes.size != 3) return null
        val maior = partes[0].toIntOrNull() ?: return null
        val menor = partes[1].toIntOrNull() ?: return null
        val correcao = partes[2].toIntOrNull() ?: return null
        return Triple(maior, menor, correcao)
    }

    fun ehVersaoMaisNova(versaoAtual: String, versaoCandidata: String): Boolean {
        val a = parseSemver(versaoAtual) ?: return false
        val c = parseSemver(versaoCandidata) ?: return false
        if (c.first != a.first) return c.first > a.first
        if (c.second != a.second) return c.second > a.second
        return c.third > a.third
    }

    fun interpretarReleaseGithub(jsonTexto: String): ReleasePublicadaAndroid {
        val obj = JsonMin.parseObject(jsonTexto)
        if ((obj["draft"] as? Boolean == true) || (obj["prerelease"] as? Boolean == true)) {
            error("Rascunhos e pré-lançamentos não são considerados atualizações.")
        }
        val tag = (obj["tag_name"] as? String).orEmpty().trim()
        val versao = tag.removePrefix("v")
        require(parseSemver(versao) != null) { "Release com formato de versão inválido." }

        val notas = (obj["body"] as? String).orEmpty().trim()
        val urlPagina = (obj["html_url"] as? String).orEmpty().takeIf { it.startsWith("https://") }.orEmpty()
        val assets = mutableListOf<AssetReleaseAndroid>()
        val arr = obj["assets"] as? List<*>
        if (arr != null) {
            for (raw in arr) {
                val item = raw as? Map<*, *> ?: continue
                val nome = (item["name"] as? String).orEmpty().trim()
                val url = (item["browser_download_url"] as? String).orEmpty().trim()
                if (nome.isNotBlank() && url.startsWith("https://")) {
                    assets.add(AssetReleaseAndroid(nome, url))
                }
            }
        }
        return ReleasePublicadaAndroid(versao, notas, urlPagina, assets)
    }

    fun selecionarAssetApk(assets: List<AssetReleaseAndroid>): AssetReleaseAndroid? =
        assets.firstOrNull { it.nome.lowercase().endsWith(".apk") }

    fun extrairSha256(checksumsTexto: String, nomeArquivo: String): String? {
        val alvo = nomeArquivo.trim().lowercase()
        if (alvo.isEmpty()) return null
        for (linha in checksumsTexto.lineSequence()) {
            val limpa = linha.trim()
            if (limpa.isEmpty() || limpa.startsWith("#")) continue
            val partes = limpa.split(Regex("\\s+"), limit = 2)
            if (partes.size < 2) continue
            val hash = partes[0].trim().lowercase()
            val nome = partes[1].trim()
                .removePrefix("*")
                .removePrefix("./")
                .removePrefix(".\\")
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .lowercase()
            if (nome == alvo && hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' }) {
                return hash
            }
        }
        return null
    }

    fun calcularSha256Hex(arquivo: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        arquivo.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun verificarAgora(versaoAtual: String): InfoAtualizacaoAndroid = withContext(Dispatchers.IO) {
        val agora = Instant.now().toString()
        val conn = (URL(API_RELEASES_GITHUB).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "ObraNoBolso/$versaoAtual")
        }
        val (code, body) = try {
            val status = conn.responseCode
            val txt = if (status in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            } else {
                ""
            }
            status to txt
        } finally {
            conn.disconnect()
        }

        if (code == 404) {
            return@withContext InfoAtualizacaoAndroid(
                versaoAtual = versaoAtual,
                disponivel = false,
                semRelease = true,
                urlPagina = "https://github.com/$REPOSITORIO_RELEASES/releases",
                verificadaEm = agora,
            )
        }
        if (code !in 200..299) {
            error("Servidor de releases respondeu HTTP $code.")
        }

        val release = interpretarReleaseGithub(body)
        val maisNova = ehVersaoMaisNova(versaoAtual, release.versao)
        val apk = selecionarAssetApk(release.assets)
        var sha256: String? = null
        if (maisNova && apk != null) {
            val chkAsset = release.assets.firstOrNull { it.nome.equals("checksums.sha256", ignoreCase = true) }
            if (chkAsset != null && chkAsset.urlDownload.startsWith("https://")) {
                sha256 = runCatching {
                    val c2 = (URL(chkAsset.urlDownload).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "ObraNoBolso/$versaoAtual")
                    }
                    try {
                        if (c2.responseCode in 200..299) {
                            val txt = c2.inputStream.bufferedReader(Charsets.UTF_8).readText()
                            extrairSha256(txt, apk.nome)
                        } else {
                            null
                        }
                    } finally {
                        c2.disconnect()
                    }
                }.getOrNull()
            }
        }

        InfoAtualizacaoAndroid(
            versaoAtual = versaoAtual,
            disponivel = maisNova && apk != null,
            semRelease = false,
            versaoNova = release.versao,
            notas = release.notas,
            urlPagina = release.urlPagina.ifBlank { null },
            nomeAsset = apk?.nome,
            urlAsset = apk?.urlDownload,
            sha256Esperado = sha256,
            verificadaEm = agora,
        )
    }

    suspend fun baixarEValidarApk(
        context: Context,
        versaoAtual: String,
        info: InfoAtualizacaoAndroid,
    ): File = withContext(Dispatchers.IO) {
        val nova = info.versaoNova ?: error("Versão de destino ausente.")
        require(ehVersaoMaisNova(versaoAtual, nova)) {
            "Downgrade bloqueado: a versão candidata não é mais nova."
        }
        val url = info.urlAsset?.takeIf { it.startsWith("https://") }
            ?: error("URL da atualização recusada (exige HTTPS).")
        require(urlDeReleaseOficial(url)) { "URL da atualização recusada (não é uma release oficial do projeto)." }
        val nomeSeguro = info.nomeAsset?.trim()?.takeIf {
            it.isNotEmpty() && !it.contains("..") && !it.contains('/') && !it.contains('\\')
        } ?: error("Nome do APK inválido.")
        val shaEsperado = info.sha256Esperado?.trim()?.lowercase()?.takeIf { it.length == 64 }
            ?: error("Checksum SHA-256 esperado ausente.")

        val pasta = File(context.cacheDir, "updates").apply { mkdirs() }
        val destino = File(pasta, nomeSeguro)
        val tmp = File(pasta, "$nomeSeguro.tmp")

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 25_000
            readTimeout = 120_000
            setRequestProperty("User-Agent", "ObraNoBolso/$versaoAtual")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Falha ao baixar APK (HTTP $code).")
            }
            if (conn.contentLengthLong > LIMITE_BYTES) error("Atualização recusada: arquivo maior que o limite.")
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > LIMITE_BYTES) { tmp.delete(); error("Atualização recusada: arquivo maior que o limite.") }
                        out.write(buf, 0, n)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        val shaCalculado = calcularSha256Hex(tmp)
        if (!shaCalculado.equals(shaEsperado, ignoreCase = true)) {
            tmp.delete()
            error("Verificação de integridade (SHA-256) falhou.")
        }
        if (destino.exists()) destino.delete()
        if (!tmp.renameTo(destino)) {
            tmp.copyTo(destino, overwrite = true)
            tmp.delete()
        }
        destino
    }

    fun abrirInstaladorApk(context: Context, arquivoApk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivoApk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

/** Parser JSON puro sem depender de org.json Android para rodar igual em testes JVM e no aparelho. */
private class JsonMin(private val src: String) {
    private var i = 0

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun parseObject(txt: String): Map<String, Any?> {
            val res = JsonMin(txt).lerValor()
            return res as? Map<String, Any?> ?: error("JSON raiz não é um objeto.")
        }
    }

    private fun pularEspacos() {
        while (i < src.length && src[i].isWhitespace()) i++
    }

    private fun lerValor(): Any? {
        pularEspacos()
        if (i >= src.length) error("Fim inesperado do JSON.")
        return when (src[i]) {
            '{' -> lerObjeto()
            '[' -> lerLista()
            '"' -> lerString()
            't' -> { i += 4; true }
            'f' -> { i += 5; false }
            'n' -> { i += 4; null }
            else -> lerNumero()
        }
    }

    private fun lerObjeto(): Map<String, Any?> {
        i++
        val mapa = LinkedHashMap<String, Any?>()
        pularEspacos()
        if (i < src.length && src[i] == '}') { i++; return mapa }
        while (i < src.length) {
            pularEspacos()
            val chave = lerString()
            pularEspacos()
            if (i < src.length && src[i] == ':') i++
            mapa[chave] = lerValor()
            pularEspacos()
            if (i < src.length && src[i] == ',') { i++; continue }
            if (i < src.length && src[i] == '}') { i++; break }
            break
        }
        return mapa
    }

    private fun lerLista(): List<Any?> {
        i++
        val lista = mutableListOf<Any?>()
        pularEspacos()
        if (i < src.length && src[i] == ']') { i++; return lista }
        while (i < src.length) {
            lista.add(lerValor())
            pularEspacos()
            if (i < src.length && src[i] == ',') { i++; continue }
            if (i < src.length && src[i] == ']') { i++; break }
            break
        }
        return lista
    }

    private fun lerString(): String {
        if (src[i] != '"') error("String JSON esperada.")
        i++
        val sb = StringBuilder()
        while (i < src.length) {
            val c = src[i++]
            if (c == '"') break
            if (c == '\\' && i < src.length) {
                when (val esc = src[i++]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '\\', '"', '/' -> sb.append(esc)
                    'u' -> if (i + 4 <= src.length) {
                        sb.append(src.substring(i, i + 4).toInt(16).toChar())
                        i += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun lerNumero(): Number {
        val ini = i
        while (i < src.length && (src[i].isDigit() || src[i] in "-+.eE")) i++
        val s = src.substring(ini, i)
        return s.toLongOrNull() ?: s.toDoubleOrNull() ?: 0L
    }
}
