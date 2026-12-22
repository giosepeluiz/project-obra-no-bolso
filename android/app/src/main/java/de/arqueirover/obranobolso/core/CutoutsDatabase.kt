package de.arqueirover.obranobolso.core

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Cópia local da base de encastres. Uma base inválida nunca substitui a que já existe. */
object BaseEncastres {
    /**
     * API de encastres (Apps Script, só leitura). URL e chave vêm do build
     * (config/google.local.toml), nunca do código; a chave vai codificada (pode ter "#").
     */
    fun enderecoBase(url: String = de.arqueirover.obranobolso.BuildConfig.ENCASTRES_URL, chave: String = de.arqueirover.obranobolso.BuildConfig.ENCASTRES_KEY): URL {
        check(url.isNotBlank() && chave.isNotBlank()) { "Esta versão foi compilada sem o endereço da base de encastres." }
        val u = URL(url.trim())
        check(u.protocol == "https" && u.host == "script.google.com" && u.path.endsWith("/exec")) { "Endereço da base de encastres fora do permitido." }
        val k = java.net.URLEncoder.encode(chave.trim(), "UTF-8")
        return URL("https://script.google.com${u.path}?key=$k")
    }
    /**
     * Cópia da API. O nome é novo de propósito: as cópias do JSON antigo (arquivo público
     * no Drive) nunca mais são lidas e são apagadas na primeira leitura.
     */
    private const val ARQUIVO = "encastres_api.json"
    private val ARQUIVOS_ANTIGOS = listOf("base_encastres.json", "base_encastres.anterior.json")
    private const val LISTA_IMPORTADA = "catalogo_equipamentos.txt"
    private const val UM_DIA = 24 * 3_600_000L
    private const val MAX_SALTOS = 5
    private val travaEscrita = Mutex()

    private fun hostGooglePermitido(url: URL): Boolean {
        val h = url.host.lowercase()
        return url.protocol == "https" && (h.endsWith(".google.com") || h.endsWith(".googleusercontent.com"))
    }

    /** Só a cópia da API; as do JSON antigo são cache baixado (não são dados da pessoa) e saem. */
    private fun ficheiro(context: Context): File {
        ARQUIVOS_ANTIGOS.forEach { File(context.filesDir, it).delete() }
        return File(context.filesDir, ARQUIVO)
    }

    /** Quando a cópia foi atualizada; nulo se ainda não existe. */
    fun atualizadaEm(context: Context): Long? = ficheiro(context).takeIf { it.isFile }?.lastModified()

    private var emMemoria: Pair<Pair<Long, Long>, List<ItemCatalogo>>? = null

    /** Base de encastres mais a lista importada, sem repetidos; só relê quando um dos ficheiros muda. */
    @Synchronized
    fun ler(context: Context): List<ItemCatalogo> {
        val principal = ficheiro(context)
        val importada = File(context.filesDir, LISTA_IMPORTADA)
        val propria = CatalogoProprio.arquivo(context)
        val marca = principal.lastModified() to (importada.lastModified() + propria.lastModified() * 31)
        emMemoria?.let { if (it.first == marca) return it.second }
        val base = principal.takeIf { it.isFile }?.let { Catalogo.lerBase(it.readText()) }.orEmpty()
        val extra = importada.takeIf { it.isFile }?.let { Catalogo.ler(it.readText()) }.orEmpty()
        val minha = propria.takeIf { it.isFile }?.let { Catalogo.ler(it.readText()) }.orEmpty()
        // A lista da própria pessoa vem primeiro: no mesmo marca+modelo vale o que ela importou.
        return (minha + base + extra).distinctBy { it.nome.lowercase() }.also { emMemoria = marca to it }
    }

    /** Verdadeiro enquanto a base está sendo baixada; a tela de Personalizar mostra um ícone girando. */
    val atualizando = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Muda a cada atualização gravada, para quem mostra o total recarregar. */
    val versao = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun total(context: Context): Int = ficheiro(context).takeIf { it.isFile }?.let { Catalogo.lerBase(it.readText()).size } ?: 0

    /**
     * Sem [forcar], só vai à internet se a cópia for mais velha que [validadeMs] (padrão: um dia).
     * Lança se falhar.
     */
    suspend fun atualizar(context: Context, forcar: Boolean, validadeMs: Long = UM_DIA) = withContext(Dispatchers.IO) {
        travaEscrita.withLock {
            val quando = atualizadaEm(context)
            if (!forcar && quando != null && System.currentTimeMillis() - quando < validadeMs) return@withLock
            atualizando.value = true
            val texto = try { descarregarSeguro(enderecoBase()) } finally { atualizando.value = false }
            Catalogo.erroDaApi(texto)?.let { error(it) }
            check(Catalogo.lerBase(texto).isNotEmpty()) { "A base de encastres veio vazia ou mal formada." }
            val destino = ficheiro(context)
            if (destino.isFile && destino.readText() != texto) {
                destino.copyTo(File(context.filesDir, "encastres_api.anterior.json"), overwrite = true)
            }
            val provisorio = File(context.filesDir, "$ARQUIVO.tmp")
            provisorio.writeText(texto)
            if (!provisorio.renameTo(destino)) {
                provisorio.delete()
                error("Não foi possível substituir a base local.")
            }
            versao.value += 1
        }
    }

    /** Segue redirecionamentos manualmente validando HTTPS e domínio Google antes de cada salto. */
    private fun descarregarSeguro(inicial: URL): String {
        var atual = inicial
        for (salto in 0..MAX_SALTOS) {
            check(hostGooglePermitido(atual)) { "Endereço fora dos domínios Google permitidos." }
            val ligacao = atual.openConnection() as HttpsURLConnection
            try {
                ligacao.instanceFollowRedirects = false
                ligacao.connectTimeout = 15_000
                ligacao.readTimeout = 30_000
                val codigo = ligacao.responseCode
                if (codigo in listOf(301, 302, 303, 307, 308)) {
                    val proximo = ligacao.getHeaderField("Location") ?: error("Redirecionamento sem destino.")
                    atual = URL(atual, proximo)
                    continue
                }
                check(codigo == 200) { "Falha HTTP $codigo ao descarregar a base." }
                val bytes = ByteArrayOutputStream()
                ligacao.inputStream.use { entrada ->
                    val parte = ByteArray(8192)
                    while (true) {
                        val n = entrada.read(parte)
                        if (n < 0) break
                        bytes.write(parte, 0, n)
                        check(bytes.size() <= Catalogo.MAX_BYTES)
                    }
                }
                return bytes.toString("UTF-8")
            } finally {
                ligacao.disconnect()
            }
        }
        error("Demasiados redirecionamentos ao descarregar a base.")
    }
}
