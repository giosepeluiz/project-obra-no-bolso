package de.arqueirover.obranobolso.core

import android.content.Context
import java.io.File

/**
 * Base de equipamentos da própria pessoa ou empresa. É somada à base oficial, nunca a substitui;
 * o que repete categoria, marca e modelo fica com o valor importado. Espelha `commands.rs` do PC.
 */
object CatalogoProprio {
    private const val ARQUIVO = "catalogo_personalizado.json"
    private val EXTENSOES = setOf("json", "csv", "txt", "xlsx")

    fun arquivo(context: Context) = File(context.filesDir, ARQUIVO)

    fun ler(context: Context): List<ItemCatalogo> =
        arquivo(context).takeIf { it.isFile }?.let { Catalogo.ler(it.readText()) }.orEmpty()

    fun total(context: Context) = ler(context).size

    /** Lê o arquivo escolhido (JSON, CSV, TXT ou Excel), soma à base própria e devolve quantos itens vieram dele. */
    @Synchronized
    fun importar(context: Context, nome: String, bytes: ByteArray): Int {
        val ext = nome.substringAfterLast('.', "").lowercase()
        require(ext in EXTENSOES) { "Use um arquivo JSON, CSV ou Excel (.xlsx)." }
        require(bytes.isNotEmpty()) { "O arquivo está vazio." }
        require(bytes.size <= Catalogo.MAX_BYTES) { "O arquivo é grande demais (máximo 5 MB)." }
        val novos = if (ext == "xlsx") {
            Catalogo.itensDeTabela(TabelaXlsx.primeiraAba(bytes))
        } else {
            Catalogo.ler(String(bytes, Charsets.UTF_8))
        }
        require(novos.isNotEmpty()) {
            "Nenhum equipamento encontrado. Baixe o arquivo de exemplo e use os mesmos cabeçalhos (só Modelo é obrigatório)."
        }
        val destino = arquivo(context)
        val somada = Catalogo.somar(ler(context), novos)
        if (destino.isFile) destino.copyTo(File(context.filesDir, "catalogo_personalizado.anterior.json"), overwrite = true)
        val provisorio = File(context.filesDir, "$ARQUIVO.tmp")
        provisorio.writeText(Catalogo.paraJson(somada))
        check(provisorio.renameTo(destino) || (destino.delete() && provisorio.renameTo(destino))) { "Não foi possível guardar a lista." }
        return novos.size
    }

    /** Remove só o que a pessoa importou; a base oficial continua. */
    @Synchronized
    fun limpar(context: Context) {
        arquivo(context).delete()
    }
}
