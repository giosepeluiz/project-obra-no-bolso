package de.arqueirover.obranobolso.nucleo

import org.json.JSONArray

data class ItemCatalogo(val marca: String, val modelo: String) {
    val nome: String get() = "$marca $modelo".trim()
}

/**
 * Catálogo de equipamentos: leitura da lista fornecida, sugestões e reconhecimento do modelo
 * num texto lido de foto. Espelha `core/src/catalogo.rs`.
 */
object Catalogo {
    const val MAX_BYTES = 5 * 1024 * 1024
    private const val MAX_ITENS = 50_000
    private const val MAX_CAMPO = 120
    private val MARCAS = listOf(
        "Bosch", "Siemens", "Neff", "Balay", "Teka", "Franke", "Blanco", "Smeg", "AEG", "Electrolux",
        "Whirlpool", "Miele", "Samsung", "Elica", "Faber", "Grohe",
    )
    private val UNIDADES = Regex("\\d+(V|HZ|W|KW|A|MM|CM|KG)")
    private val ROTULOS = setOf("ENR", "MOD", "MODEL", "MODELO", "REF", "TYPE")

    /** Aceita JSON (`[{"marca","modelo"}]`) ou CSV `marca;modelo`. Lista vazia = arquivo inválido. */
    fun ler(texto: String): List<ItemCatalogo> {
        val limpo = texto.removePrefix("\uFEFF").trim()
        val itens = if (limpo.startsWith("[")) {
            runCatching {
                val json = JSONArray(limpo)
                (0 until json.length()).map {
                    val o = json.getJSONObject(it)
                    ItemCatalogo(o.optString("marca"), o.optString("modelo"))
                }
            }.getOrDefault(emptyList())
        } else {
            limpo.lineSequence().mapNotNull(::linhaCsv).toList()
        }
        return itens
            .map { ItemCatalogo(it.marca.trim().take(MAX_CAMPO), it.modelo.trim().take(MAX_CAMPO)) }
            .filter { it.modelo.isNotEmpty() }
            .take(MAX_ITENS)
    }

    private fun linhaCsv(linha: String): ItemCatalogo? {
        val partes = linha.split(if (';' in linha) ';' else ',').map { it.trim().trim('"') }
        val (marca, modelo) = if (partes.size > 1) partes[0] to partes[1] else "" to partes[0]
        if (modelo.isEmpty() || modelo.equals("modelo", ignoreCase = true)) return null
        return ItemCatalogo(marca, modelo)
    }

    private fun letrasENumeros(s: String) = s.filter { it.isLetterOrDigit() }.uppercase()

    /** O OCR troca O por 0 e I ou L por 1; na comparação com o catálogo contam como iguais. */
    private fun semConfusoes(s: String) = letrasENumeros(s).replace('O', '0').replace('I', '1').replace('L', '1')

    fun sugerir(lista: List<ItemCatalogo>, consulta: String, limite: Int = 6): List<ItemCatalogo> {
        val palavras = consulta.split(Regex("\\s+")).map(::letrasENumeros).filter { it.isNotEmpty() }
        if (palavras.isEmpty()) return emptyList()
        return lista.asSequence()
            .filter { item -> letrasENumeros(item.nome).let { nome -> palavras.all { it in nome } } }
            .take(limite)
            .toList()
    }

    private fun pareceModelo(palavra: String): Boolean {
        val limpo = letrasENumeros(palavra)
        return limpo.length in 5..20 && limpo.any { it.isDigit() } && limpo.any { it.isLetter() } &&
            !UNIDADES.matches(limpo)
    }

    /** Primeiro pelo catálogo; depois pela marca e por um código. Sem código, não adivinha. */
    fun reconhecer(lista: List<ItemCatalogo>, texto: String): ItemCatalogo? {
        val tudo = semConfusoes(texto)
        lista.filter { val m = semConfusoes(it.modelo); m.length >= 4 && m in tudo }
            .maxByOrNull { semConfusoes(it.modelo).length }
            ?.let { return it }

        val palavras = texto.split(Regex("\\s+"))
            .map { p -> p.trim { !it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
        val rotulado = palavras.zipWithNext()
            .firstOrNull { (rotulo, valor) -> letrasENumeros(rotulo) in ROTULOS && pareceModelo(valor) }
            ?.second
        val modelo = rotulado ?: palavras.firstOrNull(::pareceModelo) ?: return null
        val marca = (lista.asSequence().map { it.marca }.filter { it.isNotEmpty() } + MARCAS.asSequence())
            .firstOrNull { m -> palavras.any { it.equals(m, ignoreCase = true) } }
            .orEmpty()
        return ItemCatalogo(marca, modelo)
    }
}
