package de.arqueirover.obranobolso.core

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

internal class PlanilhaSemAcessoPublicoException(message: String) : IllegalStateException(message)

/**
 * Leitor estritamente somente leitura para planilhas Google Sheets liberadas com
 * "Qualquer pessoa com o link" via exportação `.xlsx`, respeitando limites de tamanho,
 * redirecionamentos HTTPS e proteção XXE no parser XML.
 */
object LeitorXlsxPublico {
    private const val LIMITE_BYTES_DOWNLOAD = 25 * 1024 * 1024
    private const val LIMITE_TOTAL_DESCOMPACTADO = 50 * 1024 * 1024
    private const val LIMITE_ENTRADA_DESCOMPACTADA = 20 * 1024 * 1024

    private data class SharedEntrada(
        val texto: String,
        val negrito: String?,
        val vermelho: Boolean,
        val textoSemVermelho: String? = null,
    )
    private data class FonteEstilo(val negrito: Boolean, val vermelho: Boolean)
    private data class XfEstilo(val fontId: Int, val ehData: Boolean)

    private fun criarDocBuilderFactorySeguro(): DocumentBuilderFactory {
        return DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            isXIncludeAware = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
    }

    private fun parseXml(bytes: ByteArray): Document {
        val db = criarDocBuilderFactorySeguro().newDocumentBuilder()
        return db.parse(ByteArrayInputStream(bytes))
    }

    private fun elementosFilhos(el: Element, nomeLocal: String): List<Element> {
        val out = mutableListOf<Element>()
        val children = el.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n is Element && (n.localName == nomeLocal || n.nodeName.substringAfter(':') == nomeLocal)) {
                out.add(n)
            }
        }
        return out
    }

    private fun todosElementosPorTag(doc: Document, nomeLocal: String): List<Element> {
        val out = mutableListOf<Element>()
        val all = doc.getElementsByTagName("*")
        for (i in 0 until all.length) {
            val n = all.item(i)
            if (n is Element && (n.localName == nomeLocal || n.nodeName.substringAfter(':') == nomeLocal)) {
                out.add(n)
            }
        }
        return out
    }

    private fun attr(el: Element, localOuCompleto: String): String {
        val direto = el.getAttribute(localOuCompleto)
        if (direto.isNotEmpty()) return direto
        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val a = attrs.item(i)
            val nome = a.localName ?: a.nodeName.substringAfter(':')
            if (nome == localOuCompleto) return a.nodeValue.orEmpty()
        }
        return ""
    }

    private fun extrairNomeContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        Regex("""filename\*=UTF-8''([^;\r\n]+)""", RegexOption.IGNORE_CASE).find(header)?.let { m ->
            val dec = runCatching { URLDecoder.decode(m.groupValues[1].trim('"', ' '), "UTF-8") }.getOrNull()
            val limpo = dec?.removeSuffix(".xlsx")?.trim()
            if (!limpo.isNullOrBlank()) return limpo
        }
        Regex("""filename="([^"]+)"""", RegexOption.IGNORE_CASE).find(header)?.let { m ->
            val limpo = m.groupValues[1].removeSuffix(".xlsx").trim()
            if (limpo.isNotBlank()) return limpo
        }
        return null
    }

    private fun rgbEhVermelho(rgb: String): Boolean {
        val limpo = rgb.trim().removePrefix("#")
        val hex = when (limpo.length) {
            8 -> limpo.substring(2)
            6 -> limpo
            else -> return false
        }
        val r = hex.substring(0, 2).toIntOrNull(16) ?: return false
        val g = hex.substring(2, 4).toIntOrNull(16) ?: return false
        val b = hex.substring(4, 6).toIntOrNull(16) ?: return false
        return r > 165 && g < 90 && b < 90
    }

    private fun elementoTemNegrito(el: Element): Boolean {
        return elementosFilhos(el, "b").any { b ->
            val v = attr(b, "val")
            v != "0" && !v.equals("false", ignoreCase = true)
        }
    }

    private fun elementoTemVermelho(el: Element): Boolean {
        return elementosFilhos(el, "color").any { c -> rgbEhVermelho(attr(c, "rgb")) }
    }

    private fun parseRels(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val doc = parseXml(bytes)
        val mapa = LinkedHashMap<String, String>()
        for (rel in todosElementosPorTag(doc, "Relationship")) {
            val id = attr(rel, "Id")
            val target = attr(rel, "Target")
            if (id.isNotEmpty() && target.isNotEmpty()) {
                mapa[id] = target
            }
        }
        return mapa
    }

    private fun parseSharedStrings(bytes: ByteArray?): List<SharedEntrada> {
        if (bytes == null) return emptyList()
        val doc = parseXml(bytes)
        return todosElementosPorTag(doc, "si").map { si ->
            val runs = elementosFilhos(si, "r")
            if (runs.isEmpty()) {
                val txt = StringBuilder()
                for (t in collectTextNodes(si)) txt.append(t)
                SharedEntrada(txt.toString(), null, false)
            } else {
                val sb = StringBuilder()
                val sbSemVermelho = StringBuilder()
                var neg: String? = null
                var verm = false
                for (r in runs) {
                    val part = elementosFilhos(r, "t").joinToString("") { it.textContent.orEmpty() }
                    val rpr = elementosFilhos(r, "rPr").firstOrNull()
                    var runVermelho = false
                    if (rpr != null) {
                        if (neg == null && elementoTemNegrito(rpr) && part.trim().isNotEmpty()) {
                            neg = part.trim()
                        }
                        if (elementoTemVermelho(rpr)) {
                            verm = true
                            runVermelho = true
                        }
                    }
                    sb.append(part)
                    if (!runVermelho) sbSemVermelho.append(part)
                }
                val semVerm = if (verm) sbSemVermelho.toString().takeIf { it.isNotBlank() } else null
                SharedEntrada(sb.toString(), neg, verm, semVerm)
            }
        }
    }

    private fun collectTextNodes(si: Element): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: Node) {
            if (n is Element && (n.localName == "t" || n.nodeName.substringAfter(':') == "t")) {
                out.add(n.textContent.orEmpty())
                return
            }
            val list = n.childNodes
            for (i in 0 until list.length) walk(list.item(i))
        }
        walk(si)
        return out
    }

    private fun parseStyles(bytes: ByteArray?): Pair<List<FonteEstilo>, List<XfEstilo>> {
        if (bytes == null) return emptyList<FonteEstilo>() to emptyList()
        val doc = parseXml(bytes)
        val customFmts = HashMap<Int, String>()
        for (nf in todosElementosPorTag(doc, "numFmt")) {
            val id = attr(nf, "numFmtId").toIntOrNull() ?: continue
            customFmts[id] = attr(nf, "formatCode")
        }
        val fontes = todosElementosPorTag(doc, "fonts").firstOrNull()?.let { fBlk ->
            elementosFilhos(fBlk, "font").map { f ->
                FonteEstilo(elementoTemNegrito(f), elementoTemVermelho(f))
            }
        }.orEmpty()
        val xfs = todosElementosPorTag(doc, "cellXfs").firstOrNull()?.let { cBlk ->
            elementosFilhos(cBlk, "xf").map { xf ->
                val fontId = attr(xf, "fontId").toIntOrNull() ?: 0
                val numFmtId = attr(xf, "numFmtId").toIntOrNull() ?: 0
                val code = customFmts[numFmtId]?.lowercase(Locale.ROOT).orEmpty()
                val ehData = numFmtId in 14..22 || numFmtId in 45..47 ||
                    ((code.contains("dd") || code.contains("yy")) && !code.contains("red"))
                XfEstilo(fontId, ehData)
            }
        }.orEmpty()
        return fontes to xfs
    }

    private fun indiceColunaRef(r: String): Int? {
        val letras = r.takeWhile { it in 'A'..'Z' || it in 'a'..'z' }
        if (letras.isEmpty()) return null
        var col = 0
        for (c in letras.uppercase(Locale.ROOT)) {
            col = col * 26 + (c - 'A' + 1)
        }
        return (col - 1).takeIf { it >= 0 }
    }

    private fun formatarSerialDataExcel(v: Double): String? {
        if (!v.isFinite() || v < 1.0 || v > 100_000.0) return null
        val d = LocalDate.of(1899, 12, 30).plusDays(v.toLong())
        return "%02d-%02d-%04d".format(Locale.ROOT, d.dayOfMonth, d.monthValue, d.year)
    }

    private fun parseWorksheet(
        bytes: ByteArray,
        shared: List<SharedEntrada>,
        fontes: List<FonteEstilo>,
        xfs: List<XfEstilo>,
        rels: Map<String, String>,
    ): List<List<CelulaPlanilha>> {
        val doc = parseXml(bytes)
        val hyperlinks = HashMap<String, String>()
        for (hl in todosElementosPorTag(doc, "hyperlink")) {
            val ref = attr(hl, "ref")
            val rid = attr(hl, "id")
            val loc = attr(hl, "location")
            val target = if (rid.isNotEmpty()) rels[rid].orEmpty() else loc
            if (ref.isNotEmpty() && (target.startsWith("http://") || target.startsWith("https://"))) {
                hyperlinks[ref] = target
            }
        }

        val rowsOut = mutableListOf<List<CelulaPlanilha>>()
        for (rowEl in todosElementosPorTag(doc, "row")) {
            val cells = mutableListOf<CelulaPlanilha>()
            for (cEl in elementosFilhos(rowEl, "c")) {
                val rRef = attr(cEl, "r")
                val colIdx = (indiceColunaRef(rRef) ?: cells.size).coerceAtMost(80)
                while (cells.size <= colIdx) cells.add(CelulaPlanilha())

                val tipo = attr(cEl, "t")
                val xf = attr(cEl, "s").toIntOrNull()?.let { xfs.getOrNull(it) }
                val fonte = xf?.let { fontes.getOrNull(it.fontId) }

                var texto = ""
                var negritoTrecho: String? = null
                var vermelho = fonte?.vermelho == true
                var textoSemVermelho: String? = null

                if (tipo == "inlineStr") {
                    texto = collectTextNodes(cEl).joinToString("")
                } else {
                    val rawV = elementosFilhos(cEl, "v").firstOrNull()?.textContent.orEmpty()
                    when (tipo) {
                        "s" -> {
                            val ent = rawV.trim().toIntOrNull()?.let { shared.getOrNull(it) }
                            if (ent != null) {
                                texto = ent.texto
                                negritoTrecho = ent.negrito
                                if (ent.vermelho) vermelho = true
                                textoSemVermelho = ent.textoSemVermelho
                            }
                        }
                        "b" -> texto = if (rawV.trim() == "1") "TRUE" else "FALSE"
                        else -> {
                            texto = if (xf?.ehData == true) {
                                rawV.trim().toDoubleOrNull()?.let { formatarSerialDataExcel(it) } ?: rawV
                            } else {
                                rawV
                            }
                        }
                    }
                }
                if (negritoTrecho == null && fonte?.negrito == true && texto.isNotBlank()) {
                    negritoTrecho = texto.trim()
                }
                cells[colIdx] = CelulaPlanilha(
                    texto = texto,
                    hiperlink = hyperlinks[rRef],
                    negritoTrecho = negritoTrecho,
                    ehAlertaVermelho = vermelho,
                    textoSemVermelho = textoSemVermelho,
                )
            }
            rowsOut.add(cells)
        }
        return rowsOut
    }

    fun parsearXlsx(
        bytes: ByteArray,
        tituloSugerido: String?,
        spreadsheetId: String,
        hoje: LocalDate,
    ): Pair<MetadadosPlanilha, List<AbaPlanilha>> {
        if (bytes.size < 4 || bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte() ||
            bytes[2] != 3.toByte() || bytes[3] != 4.toByte()
        ) {
            throw PlanilhaSemAcessoPublicoException("Arquivo XLSX inválido ou protegido por login.")
        }

        val entradas = HashMap<String, ByteArray>()
        var totalLido = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                val nome = entry.name.trimStart('/')
                if (nome.endsWith(".xml", ignoreCase = true) || nome.endsWith(".rels", ignoreCase = true)) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var entryBytes = 0
                    while (true) {
                        val n = zis.read(buf)
                        if (n <= 0) break
                        entryBytes += n
                        totalLido += n
                        if (entryBytes > LIMITE_ENTRADA_DESCOMPACTADA || totalLido > LIMITE_TOTAL_DESCOMPACTADO) {
                            error("Planilha XLSX excede o tamanho seguro permitido.")
                        }
                        out.write(buf, 0, n)
                    }
                    entradas[nome] = out.toByteArray()
                }
            }
        }

        val wbBytes = entradas["xl/workbook.xml"] ?: error("XLSX sem xl/workbook.xml.")
        val wbRels = parseRels(entradas["xl/_rels/workbook.xml.rels"])
        val wbDoc = parseXml(wbBytes)
        val abasPaths = todosElementosPorTag(wbDoc, "sheet").mapNotNull { sh ->
            val nome = attr(sh, "name")
            val rid = attr(sh, "id")
            val target = wbRels[rid] ?: return@mapNotNull null
            val caminho = target.trimStart('/').let { if (it.startsWith("xl/")) it else "xl/$it" }
            nome to caminho
        }

        val titulo = tituloSugerido?.trim()?.takeIf { it.isNotEmpty() } ?: spreadsheetId
        val nomesAbas = abasPaths.map { it.first }
        var alvo = LeitorPlanilha.selecionarAbasAtuaisEFuturas(nomesAbas, titulo, hoje)
        if (alvo.isEmpty()) {
            alvo = nomesAbas.filterNot { it.trim().equals("MODELO", ignoreCase = true) }.take(2)
        }

        val shared = parseSharedStrings(entradas["xl/sharedStrings.xml"])
        val (fontes, xfs) = parseStyles(entradas["xl/styles.xml"])
        val abasLidas = abasPaths.filter { it.first in alvo }.mapNotNull { (nome, caminho) ->
            val sheetBytes = entradas[caminho] ?: return@mapNotNull null
            val relPath = if ('/' in caminho) {
                val dir = caminho.substringBeforeLast('/')
                val file = caminho.substringAfterLast('/')
                "$dir/_rels/$file.rels"
            } else {
                "_rels/$caminho.rels"
            }
            val sheetRels = parseRels(entradas[relPath])
            AbaPlanilha(nome, parseWorksheet(sheetBytes, shared, fontes, xfs, sheetRels))
        }

        return MetadadosPlanilha(titulo, nomesAbas) to abasLidas
    }

    fun baixarELer(spreadsheetId: String, hoje: LocalDate): Pair<MetadadosPlanilha, List<AbaPlanilha>> {
        val idLimpo = spreadsheetId.trim()
        require(idLimpo.length >= 10 && idLimpo.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }) {
            "ID de planilha inválido."
        }
        var urlAtual = URL("https://docs.google.com/spreadsheets/d/$idLimpo/export?format=xlsx")
        var saltos = 0
        while (true) {
            if (!urlAtual.protocol.equals("https", ignoreCase = true)) {
                throw PlanilhaSemAcessoPublicoException("Redirecionamento não HTTPS bloqueado.")
            }
            val conn = (urlAtual.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 25_000
                readTimeout = 45_000
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    if (saltos >= 5) throw PlanilhaSemAcessoPublicoException("Muitos redirecionamentos.")
                    val loc = conn.getHeaderField("Location").orEmpty()
                    if (loc.isBlank()) throw PlanilhaSemAcessoPublicoException("Redirecionamento vazio.")
                    val prox = URL(urlAtual, loc)
                    if (!prox.protocol.equals("https", ignoreCase = true) ||
                        prox.host.equals("accounts.google.com", ignoreCase = true)
                    ) {
                        throw PlanilhaSemAcessoPublicoException("Planilha requer login.")
                    }
                    urlAtual = prox
                    saltos++
                    continue
                }
                if (code == 401 || code == 403 || code == 404) {
                    throw PlanilhaSemAcessoPublicoException("Sem acesso público HTTP $code.")
                }
                if (code !in 200..299) {
                    error("Erro HTTP $code ao exportar planilha pública.")
                }
                val contentLen = conn.contentLengthLong
                if (contentLen > LIMITE_BYTES_DOWNLOAD) {
                    error("Planilha excede o limite de 25 MB.")
                }
                val titulo = extrairNomeContentDisposition(conn.getHeaderField("Content-Disposition"))
                val out = ByteArrayOutputStream()
                conn.inputStream.use { inp ->
                    val buf = ByteArray(16_384)
                    while (true) {
                        val n = inp.read(buf)
                        if (n <= 0) break
                        if (out.size() + n > LIMITE_BYTES_DOWNLOAD) {
                            error("Planilha excede o limite de 25 MB.")
                        }
                        out.write(buf, 0, n)
                    }
                }
                return parsearXlsx(out.toByteArray(), titulo, idLimpo, hoje)
            } finally {
                conn.disconnect()
            }
        }
    }
}
