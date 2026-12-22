package de.arqueirover.obranobolso.core

/**
 * Autocompletar de nomes de apartamento: aprende o padrão com os que já existem e com o que se escreve.
 * Não usa internet nem IA. As mesmas regras estão no PC, em `apartmentSuggestions.ts`.
 */
object SugestoesApartamento {
    private enum class Tipo { LADO, LETRA, NUMERO, SO_ANDAR }
    private data class Unidade(val bloco: String, val sep: String, val andar: Int, val tipo: Tipo, val lado: String, val meio: String = "")

    private const val MAX = 6

    /** Ordem em que se oferecem os lados. */
    private val LADOS = listOf("ESQ", "DTO", "FRT", "FRT-ESQ", "FRT-DTO")
    private val EXTENSO = mapOf("ESQ" to "Esquerdo", "DTO" to "Direito", "FRT" to "Frente", "FRT-ESQ" to "Frente-Esquerdo", "FRT-DTO" to "Frente-Direito")
    private val ESQ = listOf("ESQ", "ESQUERDO", "ESQUERDA")
    private val DTO = listOf("DTO", "DIREITO", "DIREITA", "DRT")
    private val FRT = listOf("FRT", "FRENTE")
    private val FORMAS = mapOf(
        "ESQ" to ESQ, "DTO" to DTO, "FRT" to FRT,
        "FRT-ESQ" to listOf("FE") + FRT.flatMap { f -> ESQ.map { f + it } },
        "FRT-DTO" to listOf("FD") + FRT.flatMap { f -> DTO.map { f + it } },
    )
    private val RE_BLOCO = Regex("""^(?:BLOCO\s*|BL\.?\s+)([A-Z0-9]{1,3})(?![A-Z0-9])(\s*[-–:]?\s*)""")
    private val RE_NUMERO = Regex("""(\d{1,2})(\d{2})""")
    private val RE_ANDAR = Regex("""(R/?C|CAVE|CV|\d{1,2})(\s*[º°ª]?\s*)(.*)""")
    private val RE_ESCREVENDO = Regex("""(R/?C?|CAVE|CAV|CA|CV|C|\d{1,4})\s*([º°ª]?)\s*(.*)""")
    private val RE_EXTENSO = Regex("ESQUERD|DIREIT|FRENTE", RegexOption.IGNORE_CASE)

    private fun junto(s: String) = s.uppercase().replace(Regex("""[\s.\-/]"""), "")
    private fun umaLetra(s: String) = s.length == 1 && s[0] in 'A'..'Z'
    private fun corte(texto: String) = texto.lastIndexOfAny(charArrayOf('\n', ',', ';')) + 1

    /** Nome completo → partes; null quando não segue nenhum padrão conhecido (ex.: "LOJA"). */
    private fun ler(nome: String): Unidade? {
        var r = nome.trim().uppercase()
        val b = RE_BLOCO.find(r)
        if (b != null) r = r.substring(b.value.length)
        val bloco = b?.groupValues?.get(1).orEmpty()
        val sep = b?.groupValues?.get(2).orEmpty().ifEmpty { " " }
        RE_NUMERO.matchEntire(r)?.destructured?.let { (a, n) -> return Unidade(bloco, sep, a.toInt(), Tipo.NUMERO, n) }
        val (piso, meio, resto) = RE_ANDAR.matchEntire(r)?.destructured ?: return null
        val andar = andarDe(piso)
        if (resto.isEmpty()) return Unidade(bloco, sep, andar, Tipo.SO_ANDAR, "")
        LADOS.firstOrNull { junto(resto) in FORMAS.getValue(it) }?.let { return Unidade(bloco, sep, andar, Tipo.LADO, it) }
        return if (umaLetra(resto)) Unidade(bloco, sep, andar, Tipo.LETRA, resto, meio) else null
    }

    private fun andarDe(piso: String) = if (piso.startsWith("R")) 0 else if (piso.startsWith("C")) -1 else piso.toInt()

    /** Sugestões para o último nome que está a ser escrito. Uma que acaba em espaço é só o começo ("BLOCO A "). */
    fun sugerir(texto: String, existentes: List<String>): List<String> {
        val pedaco = texto.substring(corte(texto)).trim().uppercase()
        val nomes = existentes + RegrasPredio.separarNomes(texto.substring(0, corte(texto)))
        val usados = nomes.map { it.uppercase() }.toSet() + pedaco
        return Padrao(nomes).escolher(pedaco).distinct().filter { it.uppercase() !in usados }.take(MAX)
    }

    /** Troca o nome que está a ser escrito pela sugestão e já deixa pronto para o próximo. */
    fun aplicar(texto: String, sugestao: String): String {
        val antes = texto.substring(0, corte(texto))
        return antes + (if (antes.endsWith(",") || antes.endsWith(";")) " " else "") + sugestao + if (sugestao.endsWith(" ")) "" else "\n"
    }

    /** O jeito de escrever deste prédio, tirado dos nomes que já tem. */
    private class Padrao(nomes: List<String>) {
        private val lidos = nomes.mapNotNull { ler(it) }
        private val ultimo = lidos.lastOrNull()
        private val tipo = ultimo?.tipo
        private val extenso = nomes.any { RE_EXTENSO.containsMatchIn(it) }
        private val maiusculas = nomes.none { n -> n.any { it.isLowerCase() && it != 'º' && it != 'ª' } }
        private val sep = lidos.lastOrNull { it.bloco.isNotEmpty() }?.sep ?: " "
        private val meio = lidos.lastOrNull { it.tipo == Tipo.LETRA }?.meio.orEmpty()

        private fun nomeBloco(b: String) = (if (maiusculas) "BLOCO " else "Bloco ") + b

        private fun escrever(bloco: String, andar: Int, t: Tipo, lado: String): String {
            val piso = if (andar == 0) "R/C" else if (andar < 0) "CAVE" else "$andar"
            val nome = when (t) {
                Tipo.NUMERO -> piso + lado
                Tipo.LETRA -> piso + (if (andar > 0) meio else " ") + lado
                else -> {
                    val porExtenso = EXTENSO[lado].orEmpty().let { if (maiusculas) it.uppercase() else it }
                    listOf(piso + (if (andar > 0) "º" else ""), if (extenso) porExtenso else lado).filter { it.isNotEmpty() }.joinToString(" ")
                }
            }
            return (if (bloco.isEmpty()) "" else nomeBloco(bloco) + sep) + nome
        }

        private fun usadosDe(t: Tipo): List<String> {
            val l = lidos.filter { it.tipo == t }.map { it.lado }.distinct()
            return if (t == Tipo.LADO) LADOS.filter { it in l } else l.sorted()
        }

        private fun proximoLado(t: Tipo): List<String> {
            val u = usadosDe(t)
            val fim = u.lastOrNull()
            return when (t) {
                Tipo.LADO -> LADOS.filter { it !in u }.take(1)
                Tipo.LETRA -> if (fim == null) listOf("A") else if (fim < "Z") listOf("${fim[0] + 1}") else emptyList()
                Tipo.NUMERO -> ((fim?.toInt() ?: 0) + 1).let { if (it <= 99) listOf("$it".padStart(2, '0')) else emptyList() }
                Tipo.SO_ANDAR -> emptyList()
            }
        }

        /** O que costuma vir a seguir: o que falta no andar, depois os andares vizinhos. */
        private fun seguintes(bloco: String): List<String> {
            if (tipo == null) return listOf("1º ESQ", "1A", "101").map { if (bloco.isEmpty()) it else "${nomeBloco(bloco)} $it" }
            val todos = lidos.filter { it.tipo == tipo }
            val aqui = todos.filter { it.bloco == bloco }
            val lados = usadosDe(tipo)
            fun noAndar(a: Int) = lados.map { escrever(bloco, a, tipo, it) }
            if (aqui.isEmpty()) return noAndar(todos.minOf { it.andar })
            val andares = aqui.map { it.andar }.distinct().sorted()
            val atual = aqui.last().andar
            return buildList {
                (listOf(atual) + (andares - atual)).forEach { addAll(noAndar(it)) }
                if (todos.map { it.andar }.distinct().size == 1) proximoLado(tipo).forEach { add(escrever(bloco, atual, tipo, it)) }
                if (andares.last() < 99) addAll(noAndar(andares.last() + 1))
                if (andares.first() - 1 >= if (tipo == Tipo.NUMERO) 1 else 0) addAll(noAndar(andares.first() - 1))
            }
        }

        private fun blocos(): List<String> {
            val tem = lidos.map { it.bloco }.filter { it.isNotEmpty() }.distinct().reversed()
            val maior = tem.maxWithOrNull(compareBy<String> { it.toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it })
            val novo = when {
                maior == null -> listOf("A", "1")
                maior.toIntOrNull() != null -> listOf("${maior.toInt() + 1}")
                umaLetra(maior) && maior < "Z" -> listOf("${maior[0] + 1}")
                else -> emptyList()
            }
            return (tem + novo).map { nomeBloco(it) + " " }
        }

        private fun comecam(r: String) = LADOS.filter { l -> FORMAS.getValue(l).any { it.startsWith(junto(r)) } }

        fun escolher(pedaco: String): List<String> {
            if (pedaco.isEmpty()) return if (ultimo == null) seguintes("") + (nomeBloco("A") + " ") else seguintes(ultimo.bloco)
            if ("BLOCO".startsWith(pedaco) || pedaco == "BL.") return blocos()
            val b = RE_BLOCO.find(pedaco)
            val resto = if (b == null) pedaco else pedaco.substring(b.value.length)
            val bloco = b?.groupValues?.get(1) ?: ultimo?.bloco.orEmpty()
            if (resto.isEmpty()) return seguintes(bloco)
            val m = RE_ESCREVENDO.matchEntire(resto)
            if (m == null) {
                // Só o lado ("esq"): os próximos que têm esse lado.
                val l = comecam(resto)
                return seguintes(bloco).filter { ler(it)?.lado.orEmpty() in l }
            }
            val (piso, ordinal, r) = m.destructured
            val digitos = piso[0].isDigit()
            if (digitos && ordinal.isEmpty() && r.isEmpty() && (tipo == Tipo.NUMERO || piso.length > 2)) {
                if (tipo != Tipo.NUMERO) return emptyList()
                val fins = usadosDe(Tipo.NUMERO) + proximoLado(Tipo.NUMERO)
                val casam = (1..99).flatMap { a -> fins.map { a to it } }.filter { (a, f) -> "$a$f".startsWith(piso) }
                // "30" é o começo de 301, não de 3001.
                return casam.filter { it.first.toString().length == casam[0].first.toString().length }.map { (a, f) -> escrever(bloco, a, Tipo.NUMERO, f) }
            }
            if (digitos && piso.length > 2) return emptyList()
            val andar = andarDe(piso)
            val lados = (if (r.isNotEmpty()) comecam(r) else (usadosDe(Tipo.LADO) + LADOS).distinct()).map { escrever(bloco, andar, Tipo.LADO, it) }
            val letras = (if (r.isNotEmpty()) listOf(r).filter(::umaLetra) else usadosDe(Tipo.LETRA) + proximoLado(Tipo.LETRA))
                .map { escrever(bloco, andar, Tipo.LETRA, it) }
            val soAndar = if (r.isNotEmpty()) emptyList() else listOf(escrever(bloco, andar, Tipo.SO_ANDAR, ""))
            return when {
                tipo == Tipo.LETRA -> letras.ifEmpty { lados }
                tipo == Tipo.LADO -> if (r.isEmpty()) lados else lados + letras
                tipo == Tipo.SO_ANDAR -> soAndar + lados + letras
                ordinal.isNotEmpty() -> lados + soAndar
                r.isNotEmpty() -> lados + letras
                else -> lados.take(3) + letras + soAndar
            }
        }
    }

    // ----- Correção dos nomes escritos à mão -----

    private val PALAVRAS = listOf("ESQUERDO", "DIREITO", "FRENTE", "ESQUERDA", "DIREITA")
    private val ABREVIADAS = mapOf(
        "ESQ" to "ESQ", "EQS" to "ESQ", "SEQ" to "ESQ", "ESC" to "ESQ", "DTO" to "DTO", "DOT" to "DTO", "TDO" to "DTO", "DTP" to "DTO", "DRT" to "DTO",
        "FRT" to "FRT", "FTR" to "FRT", "DIR" to "DIR",
    )
    private val RE_COLADO = Regex("^(bloco)(?=[a-z](?![a-z]))", RegexOption.IGNORE_CASE)
    private val RE_INICIO = Regex("""^([A-Za-zÀ-ÿ]+)\.?\s*([A-Za-z0-9]{1,3})(?![A-Za-z0-9À-ÿ])(\s*[-–:]?\s*)""")
    private val RE_PARTES = Regex(
        """^(R\s?/?\s?C(?![A-ZÀ-ÿ])|CAVE(?![A-ZÀ-ÿ])|CV(?![A-ZÀ-ÿ])|\d{1,2}(?!\d))(\s*\.?[º°ª]|O(?=[\s.\-]*[A-Z]{3}))?([\s.\-]*)(.*)$""",
        RegexOption.IGNORE_CASE,
    )
    private val RE_PALAVRA = Regex("[A-Za-zÀ-ÿ]+")
    private val RE_ACENTOS = Regex("[\\u0300-\\u036f]")

    /** Letras trocadas, a mais, a menos ou fora de ordem entre duas palavras. */
    private fun distancia(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    /** Palavra certa (ou null), em maiúsculas só se foi escrita assim. */
    private fun palavraCerta(escrita: String, certas: List<String>): String? {
        val u = java.text.Normalizer.normalize(escrita.uppercase(), java.text.Normalizer.Form.NFD).replace(RE_ACENTOS, "")
        if (u.length < 4) return null
        val limite = if (u.length < 6) 1 else 2
        val melhor = certas.firstOrNull { it.startsWith(u) }
            ?: certas.map { it to distancia(u, it) }.filter { it.second <= limite }.minByOrNull { it.second }?.first
            ?: return null
        return if (escrita == escrita.uppercase()) melhor else melhor.take(1) + melhor.drop(1).lowercase()
    }

    private fun ladoCerto(p: String): String? = ABREVIADAS[p.uppercase()] ?: palavraCerta(p, PALAVRAS)

    /**
     * Acerta um nome de apartamento: "2 esqerdo" → "2º Esquerdo", "bolco a rc dto" → "Bloco A R/C DTO".
     * Só mexe no que reconhece (bloco, andar, lado, letra); o resto ("LOJA 2") fica como foi escrito.
     */
    fun corrigir(nome: String): String {
        var r = RegrasPredio.limparNome(nome).replace(RE_COLADO, "$1 ")
        var bloco = ""
        RE_INICIO.find(r)?.let { b ->
            val (palavra, id, sep) = b.destructured
            val certa = if (palavra.equals("BL", ignoreCase = true)) "BL" else palavraCerta(palavra, listOf("BLOCO"))
            if (certa != null) {
                r = r.substring(b.value.length)
                bloco = "$certa ${id.uppercase()}" + if (r.isEmpty()) "" else sep.ifEmpty { " " }
            }
        }
        val (piso, ordinal, meio, resto) = RE_PARTES.find(r)?.destructured ?: return bloco + r
        val numero = piso[0].isDigit()
        val andar = if (numero) piso else if (piso[0].uppercaseChar() == 'R') "R/C" else piso.uppercase()
        val primeira = RE_PALAVRA.matchAt(resto, 0)?.value.orEmpty()
        if (primeira.equals("andar", ignoreCase = true) || ladoCerto(primeira) != null) {
            val lado = RE_PALAVRA.replace(resto) { ladoCerto(it.value) ?: it.value }.removeSuffix(".")
            return "$bloco$andar${if (numero) "º" else ""} $lado"
        }
        return bloco + andar + (if (ordinal.isNotEmpty() && numero) "º" else "") + (if (resto.isEmpty()) "" else meio) +
            if (umaLetra(resto.uppercase())) resto.uppercase() else resto
    }
}
