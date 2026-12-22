package de.arqueirover.obranobolso.core

/**
 * Texto da nota escrita com formatação, igual ao do PC (`desktop/ui/src/data/richText.ts`).
 * A formatação fica no próprio texto, linha a linha, para a junção entre aparelhos continuar a valer:
 *   ⟦T⟧ ou ⟦S⟧ no começo da linha = título ou subtítulo
 *   ⟦n;i;c:#B5594C|palavras⟧ = trecho formatado (n negrito, i itálico, s sublinhado, r riscado,
 *   c: cor, m: marca-texto, t: tamanho p/g/e, f: fonte mao/serif/mono)
 */
data class DocRico(
    val t: String,
    /** Um atributo por letra. */
    val a: List<String>,
    /** Um estilo por linha: "", "T" ou "S". */
    val l: List<String>,
)

class TrechoRico(val t: String, val a: String)
class LinhaRica(val estilo: String, val texto: String, val inicio: Int, val trechos: List<TrechoRico>)
class MarcaLista(val recuo: String, val marca: String, val tamanho: Int, val ordenada: Boolean)

object TextoRico {
    const val MAX_VISIVEL = 5000
    /** Com as marcas de formatação o texto guardado é maior do que o que se lê. */
    const val MAX_GUARDADO = 20_000
    private const val ORDEM = "nisrcmtf"
    private val VALIDO = Regex("[nisr]|[cm]:#[0-9A-Fa-f]{6}|t:[pge]|f:(?:mao|serif|mono)")
    private val TRECHO = Regex("⟦([^⟦⟧|]*)\\|([^⟦⟧]*)⟧?")
    private val LISTA = Regex("^(\\s*)([-–*•]|(?:\\d{1,3}|[A-Za-z])[.)])[ \\t]")

    private fun semMarcas(s: String) = s.replace("⟦", "").replace("⟧", "").replace("\r\n", "\n").replace('\r', '\n')

    fun atributos(a: String): Map<String, String> =
        a.split(';').filter { it.isNotEmpty() }.associate { it.take(1) to it.drop(2) }

    private fun juntar(m: Map<String, String>) =
        ORDEM.map { "$it" }.filter { it in m }.joinToString(";") { if (m[it].isNullOrEmpty()) it else "$it:${m[it]}" }

    private fun limpar(codigos: String) = juntar(atributos(codigos.split(';').filter { VALIDO.matches(it) }.joinToString(";")))

    fun ler(texto: String): DocRico {
        val t = StringBuilder()
        val a = ArrayList<String>()
        val l = ArrayList<String>()
        fun por(s: String, atributo: String) {
            val limpo = semMarcas(s)
            t.append(limpo)
            repeat(limpo.length) { a += atributo }
        }
        texto.replace("\r\n", "\n").replace('\r', '\n').split('\n').forEachIndexed { i, linha ->
            if (i > 0) {
                t.append('\n')
                a += ""
            }
            val estilo = if (linha.startsWith("⟦T⟧")) "T" else if (linha.startsWith("⟦S⟧")) "S" else ""
            l += estilo
            val corpo = if (estilo.isEmpty()) linha else linha.drop(3)
            var resto = 0
            // Marca sem fecho (texto cortado) vale até o fim da linha.
            for (m in TRECHO.findAll(corpo)) {
                por(corpo.substring(resto, m.range.first), "")
                por(m.groupValues[2], limpar(m.groupValues[1]))
                resto = m.range.last + 1
            }
            por(corpo.substring(resto), "")
        }
        return DocRico(t.toString(), a, l)
    }

    /** Trechos seguidos com os mesmos atributos, linha a linha. */
    fun linhas(doc: DocRico): List<LinhaRica> {
        var inicio = 0
        return doc.t.split('\n').mapIndexed { i, texto ->
            val trechos = ArrayList<TrechoRico>()
            var de = 0
            for (k in 1..texto.length) {
                if (k == texto.length || doc.a[inicio + k] != doc.a[inicio + de]) {
                    trechos += TrechoRico(texto.substring(de, k), doc.a[inicio + de])
                    de = k
                }
            }
            LinhaRica(doc.l.getOrElse(i) { "" }, texto, inicio, trechos).also { inicio += texto.length + 1 }
        }
    }

    fun escrever(doc: DocRico): String = linhas(doc).joinToString("\n") { l ->
        (if (l.estilo.isNotEmpty() && l.texto.isNotEmpty()) "⟦${l.estilo}⟧" else "") +
            l.trechos.joinToString("") { if (it.a.isEmpty()) it.t else "⟦${it.a}|${it.t}⟧" }
    }

    /** Só o texto: mantém as quebras de linha e deixa uma linha em branco depois do título. */
    fun semFormato(texto: String): String {
        if ('⟦' !in texto) return texto
        val linhas = linhas(ler(texto))
        return linhas.withIndex().joinToString("\n") { (i, l) ->
            if (l.estilo == "T" && l.texto.isNotBlank() && !linhas.getOrNull(i + 1)?.texto.isNullOrBlank()) l.texto + "\n" else l.texto
        }
    }

    // ---------- Listas ----------

    /** "- ", "* ", "• " são lista; "1. ", "1) ", "a. ", "a) " são lista ordenada. */
    fun marcaDeLista(linha: String): MarcaLista? = LISTA.find(linha)?.let {
        val (recuo, marca) = it.destructured
        MarcaLista(recuo, marca, it.value.length, marca.length > 1)
    }

    fun proximaMarca(m: MarcaLista): String {
        if (!m.ordenada) return "${m.recuo}${m.marca} "
        val v = m.marca.dropLast(1)
        val seguinte = when {
            v[0].isDigit() -> "${v.toInt() + 1}"
            v == "z" || v == "Z" -> v
            else -> "${v[0] + 1}"
        }
        return "${m.recuo}$seguinte${m.marca.last()} "
    }

    // ---------- Mudanças ----------

    private fun linhaDe(t: String, pos: Int) = t.substring(0, pos).count { it == '\n' }

    fun substituir(doc: DocRico, ini: Int, fim: Int, novo: String, a: String = ""): DocRico {
        val texto = semMarcas(novo).take(maxOf(0, MAX_VISIVEL - (doc.t.length - (fim - ini))))
        val p = linhaDe(doc.t, ini)
        val u = linhaDe(doc.t, fim)
        return DocRico(
            doc.t.substring(0, ini) + texto + doc.t.substring(fim),
            doc.a.subList(0, ini) + texto.map { if (it == '\n') "" else a } + doc.a.subList(fim, doc.a.size),
            doc.l.take(p + 1) + List(texto.count { it == '\n' }) { "" } + doc.l.drop(u + 1),
        )
    }

    /** Liga, troca ([valor]) ou tira (nulo) um atributo no trecho. */
    fun formatar(doc: DocRico, ini: Int, fim: Int, chave: String, valor: String?): DocRico =
        doc.copy(a = doc.a.mapIndexed { i, x -> if (i < ini || i >= fim || doc.t[i] == '\n') x else mudarAtributo(x, chave, valor) })

    fun mudarAtributo(a: String, chave: String, valor: String?): String =
        juntar(if (valor == null) atributos(a) - chave else atributos(a) + (chave to valor))

    fun temEmTudo(doc: DocRico, ini: Int, fim: Int, chave: String): Boolean {
        val letras = (ini until fim).filter { doc.t[it] != '\n' }
        return letras.isNotEmpty() && letras.all { chave in atributos(doc.a[it]) }
    }

    fun estilizar(doc: DocRico, ini: Int, fim: Int, estilo: String): DocRico {
        val alvo = linhaDe(doc.t, ini)..linhaDe(doc.t, fim)
        return doc.copy(l = doc.l.mapIndexed { i, x -> if (i in alvo) estilo else x })
    }

    fun estiloEm(doc: DocRico, pos: Int): String = doc.l.getOrElse(linhaDe(doc.t, pos)) { "" }

    /** Enter: continua a lista, sai dela na linha vazia, e depois de um título volta ao texto normal. */
    fun quebrar(doc: DocRico, ini: Int, fim: Int): Pair<DocRico, Int> {
        val inicio = doc.t.lastIndexOf('\n', ini - 1) + 1
        val linha = doc.t.substring(inicio, doc.t.indexOf('\n', ini).let { if (it < 0) doc.t.length else it })
        val m = marcaDeLista(linha)
        if (m != null && ini >= inicio + m.tamanho) {
            if (ini == fim && linha.drop(m.tamanho).isBlank()) return substituir(doc, inicio, inicio + linha.length, "") to inicio
            val novo = "\n${proximaMarca(m)}"
            val d = substituir(doc, ini, fim, novo)
            return d to minOf(d.t.length, ini + novo.length)
        }
        val d = substituir(doc, ini, fim, "\n")
        return d to minOf(d.t.length, ini + 1)
    }

    /** Põe ou tira a lista nas linhas escolhidas. */
    fun alternarLista(doc: DocRico, ini: Int, fim: Int, ordenada: Boolean): Triple<DocRico, Int, Int> {
        val alvo = linhas(doc).filter { it.inicio <= fim && it.inicio + it.texto.length >= ini }
        val jaTem = alvo.all { marcaDeLista(it.texto)?.ordenada == ordenada }
        var d = doc
        var i = ini
        var f = fim
        var desvio = 0
        alvo.forEachIndexed { n, l ->
            val antes = marcaDeLista(l.texto)?.tamanho ?: 0
            val novo = if (jaTem) "" else if (ordenada) "${n + 1}. " else "- "
            val pos = l.inicio + desvio
            d = substituir(d, pos, pos + antes, novo)
            val dif = novo.length - antes
            if (n == 0) i = maxOf(pos, i + dif)
            f = maxOf(pos, f + dif)
            desvio += dif
        }
        return Triple(d, i, maxOf(i, f))
    }

    /** Lê o que o teclado mudou: o que saiu, o que entrou e onde. */
    fun digitado(antes: String, depois: String, cursor: Int): Triple<Int, Int, String> {
        val cauda = depois.substring(cursor.coerceIn(0, depois.length))
        val fimIgual = if (antes.endsWith(cauda)) cauda.length else antes.commonSuffixWith(depois).length
        val limite = minOf(antes.length, depois.length) - minOf(fimIgual, antes.length, depois.length)
        var ini = 0
        while (ini < limite && antes[ini] == depois[ini]) ini++
        val fim = maxOf(ini, antes.length - fimIgual)
        return Triple(ini, fim, depois.substring(ini, maxOf(ini, depois.length - (antes.length - fim))))
    }
}
