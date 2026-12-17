package de.arqueirover.obranobolso.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/** Lê a primeira aba de um arquivo Excel (.xlsx) como linhas de texto. Espelha `xlsx_simples.rs` do PC. */
object TabelaXlsx {
    private const val MAX_ENTRADA = 20 * 1024 * 1024
    private const val MAX_ENTRADAS = 200
    private const val MAX_LINHAS = 60_000

    private fun doc(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        isNamespaceAware = false
        isXIncludeAware = false
        isExpandEntityReferences = false
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes)).documentElement

    private fun Element.filhos(nome: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName.substringAfter(':') == nome }

    private fun Element.todos(nome: String): List<Element> {
        val achados = mutableListOf<Element>()
        fun anda(n: Node) {
            (0 until n.childNodes.length).forEach { i ->
                val f = n.childNodes.item(i)
                if (f is Element) {
                    if (f.tagName.substringAfter(':') == nome) achados += f
                    anda(f)
                }
            }
        }
        anda(this)
        return achados
    }

    /** Texto dos nós `<t>` de um `<si>` ou `<is>` (ignora a fonética `<rPh>`). */
    private fun Element.texto(): String {
        val sb = StringBuilder()
        fun anda(n: Node) {
            (0 until n.childNodes.length).forEach { i ->
                val f = n.childNodes.item(i)
                if (f is Element) {
                    when (f.tagName.substringAfter(':')) {
                        "t" -> sb.append(f.textContent)
                        "rPh" -> Unit
                        else -> anda(f)
                    }
                }
            }
        }
        anda(this)
        return sb.toString()
    }

    private fun indiceColuna(ref: String): Int {
        var n = 0
        for (c in ref) {
            if (c !in 'A'..'Z') break
            n = n * 26 + (c - 'A' + 1)
        }
        return n - 1
    }

    /** Lança [IllegalArgumentException] se o arquivo não for um .xlsx legível. */
    fun primeiraAba(bytes: ByteArray): List<List<String>> {
        val entradas = HashMap<String, ByteArray>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    require(entradas.size < MAX_ENTRADAS)
                    if (e.isDirectory || !e.name.startsWith("xl/")) continue
                    val saida = ByteArrayOutputStream()
                    val bloco = ByteArray(16 * 1024)
                    while (true) {
                        val n = zip.read(bloco)
                        if (n < 0) break
                        saida.write(bloco, 0, n)
                        require(saida.size() <= MAX_ENTRADA)
                    }
                    entradas[e.name] = saida.toByteArray()
                }
            }
        }.getOrElse { throw IllegalArgumentException("O arquivo não é uma planilha Excel (.xlsx) válida.") }
        require("xl/workbook.xml" in entradas) { "O arquivo não é uma planilha Excel (.xlsx) válida." }

        return runCatching {
            val textos = entradas["xl/sharedStrings.xml"]?.let { b -> doc(b).filhos("si").map { it.texto() } }.orEmpty()
            // A primeira aba na ordem do livro; se a leitura dos vínculos falhar, vale sheet1.
            val caminho = runCatching {
                val primeira = doc(entradas.getValue("xl/workbook.xml")).todos("sheet").first()
                val rid = primeira.getAttribute("r:id")
                val alvo = doc(entradas.getValue("xl/_rels/workbook.xml.rels")).todos("Relationship")
                    .first { it.getAttribute("Id") == rid }.getAttribute("Target")
                if (alvo.startsWith("/")) alvo.removePrefix("/") else "xl/$alvo"
            }.getOrDefault("xl/worksheets/sheet1.xml")
            val folha = doc(entradas.getValue(caminho))
            val linhas = mutableListOf<List<String>>()
            for (linha in folha.todos("row").take(MAX_LINHAS)) {
                val celulas = HashMap<Int, String>()
                var ultima = -1
                for (c in linha.filhos("c")) {
                    val col = indiceColuna(c.getAttribute("r")).takeIf { it >= 0 } ?: (ultima + 1)
                    val valor = when (c.getAttribute("t")) {
                        "s" -> c.filhos("v").firstOrNull()?.textContent?.trim()?.toIntOrNull()?.let { textos.getOrNull(it) }.orEmpty()
                        "inlineStr" -> c.filhos("is").firstOrNull()?.texto().orEmpty()
                        else -> c.filhos("v").firstOrNull()?.textContent.orEmpty()
                    }
                    celulas[col] = valor.trim()
                    ultima = col
                }
                val largura = (celulas.keys.maxOrNull() ?: -1) + 1
                linhas += List(largura) { celulas[it].orEmpty() }
            }
            linhas
        }.getOrElse { throw IllegalArgumentException("Não consegui ler a primeira aba da planilha.") }
    }
}
