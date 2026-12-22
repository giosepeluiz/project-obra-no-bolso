package de.arqueirover.obranobolso.core

import org.json.JSONArray
import org.json.JSONObject

data class ItemCatalogo(
    val marca: String,
    val modelo: String,
    val referencia: String = "",
    /** Categoria da base: hobs, sinks… */
    val categoria: String = "",
    /** Medida de corte em cm; nos inferiores sem cota oficial, a interna. */
    val medida: String = "",
    val tipo: String = "",
    val info: String = "",
) {
    val nome: String get() = "$marca $modelo".trim()
}

/**
 * Catálogo de equipamentos: leitura da lista fornecida, sugestões e reconhecimento do modelo
 * num texto lido de foto. Espelha `core/src/catalog.rs`.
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
        if (limpo.startsWith("{")) return lerBase(limpo)
        val itens = if (limpo.startsWith("[")) {
            runCatching {
                val json = JSONArray(limpo)
                (0 until json.length()).map { itemDeObjeto(json.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        } else {
            limpo.lineSequence().mapNotNull(::linhaCsv).toList()
        }
        return itens
            .map { it.higienizado() }
            .filter { it.modelo.isNotEmpty() }
            .take(MAX_ITENS)
    }

    private fun JSONObject.primeiro(vararg chaves: String): String =
        chaves.firstNotNullOfOrNull { k -> if (isNull(k)) null else optString(k).takeIf { it.isNotEmpty() } }.orEmpty()

    /** Um objeto da lista, com as chaves em português, inglês ou espanhol (iguais às do arquivo de exemplo). */
    private fun itemDeObjeto(o: JSONObject) = ItemCatalogo(
        marca = o.primeiro("brand", "marca", "Brand", "Marca"),
        modelo = o.primeiro("model", "modelo", "Model", "Modelo"),
        referencia = o.primeiro("reference", "referencia", "Reference", "Referência", "Referencia"),
        categoria = o.primeiro("category", "categoria", "Category", "Categoria", "Categoría"),
        medida = o.primeiro("cutout", "medida", "medidaCorte", "cutoutSize", "Cutout (cm)", "Medida de corte (cm)", "Corte (cm)"),
        tipo = o.primeiro("type", "tipo", "instalacao", "installation", "Installation", "Instalação", "Instalación"),
        info = o.primeiro("info", "notes", "observacao", "observacoes", "Notes", "Notas", "Observações"),
    )

    /** Sem caracteres de controle e nos limites de tamanho. */
    private fun ItemCatalogo.higienizado(): ItemCatalogo {
        fun String.l(max: Int = MAX_CAMPO) = filterNot { it.isISOControl() }.trim().take(max)
        return ItemCatalogo(marca.l(), modelo.l(), referencia.l(), categoria.l(), medida.l(), tipo.l(), info.l(1000))
    }

    private fun semAcentosMinusculo(s: String) =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
            .lowercase(java.util.Locale.ROOT).filter { it.isLetterOrDigit() }

    /**
     * Converte as linhas de uma tabela (primeira aba do Excel) em itens. A primeira linha precisa ter os
     * cabeçalhos do arquivo de exemplo, em qualquer um dos 4 idiomas; só "Modelo" é obrigatório.
     */
    fun itensDeTabela(linhas: List<List<String>>): List<ItemCatalogo> {
        val cab = linhas.firstOrNull() ?: return emptyList()
        val col = IntArray(7) { -1 }
        cab.forEachIndexed { i, titulo ->
            val alvo = when (semAcentosMinusculo(titulo)) {
                "category", "categoria" -> 0
                "brand", "marca" -> 1
                "model", "modelo" -> 2
                "reference", "referencia", "ref" -> 3
                "cutout", "cutoutcm", "medida", "medidadecorte", "medidadecortecm", "corte", "cortecm" -> 4
                "type", "tipo", "installation", "instalacao", "instalacion" -> 5
                "info", "notes", "notas", "observacoes", "observacao", "observaciones" -> 6
                else -> return@forEachIndexed
            }
            if (col[alvo] < 0) col[alvo] = i
        }
        if (col[2] < 0) return emptyList()
        fun List<String>.pega(k: Int) = if (col[k] >= 0) getOrNull(col[k]).orEmpty() else ""
        return linhas.drop(1)
            .filter { it.pega(2).isNotBlank() }
            .map { ItemCatalogo(it.pega(1), it.pega(2), it.pega(3), it.pega(0), it.pega(4), it.pega(5), it.pega(6)).higienizado() }
            .filter { it.modelo.isNotEmpty() }
            .take(MAX_ITENS)
    }

    /** Chave de identidade na hora de somar listas: categoria, marca e modelo sem acentos nem espaços. */
    fun chave(item: ItemCatalogo) =
        listOf(item.categoria, item.marca, item.modelo).joinToString("|") { semAcentosMinusculo(it) }

    /** Soma a lista nova à antiga; o que vier repetido (mesma categoria, marca e modelo) fica com o valor novo. */
    fun somar(antiga: List<ItemCatalogo>, nova: List<ItemCatalogo>): List<ItemCatalogo> {
        val mapa = LinkedHashMap<String, ItemCatalogo>()
        antiga.forEach { mapa[chave(it)] = it }
        nova.forEach { mapa[chave(it)] = it }
        return mapa.values.take(MAX_ITENS)
    }

    /** Guarda a lista como JSON em inglês (o mesmo formato que a importação do PC lê). */
    fun paraJson(lista: List<ItemCatalogo>): String {
        val arr = JSONArray()
        lista.forEach {
            arr.put(
                JSONObject().put("category", it.categoria).put("brand", it.marca).put("model", it.modelo)
                    .put("reference", it.referencia).put("cutout", it.medida).put("type", it.tipo).put("info", it.info),
            )
        }
        return arr.toString()
    }

    /**
     * Erro devolvido pela API de encastres (`{"error":"unauthorized"}`, com HTTP 200); nulo se não for erro.
     */
    fun erroDaApi(texto: String): String? = runCatching {
        val o = JSONObject(texto.removePrefix("\uFEFF"))
        if (!o.has("error") || o.has("categories")) return null
        val e = o.optString("error").filterNot { it.isISOControl() }.take(80)
        if (e == "unauthorized") "A base de encastres recusou o acesso (chave inválida)." else "A base de encastres respondeu com erro: $e"
    }.getOrNull()

    /** JSON `categories → categoria → marca → [modelos]`. Lista vazia = base inválida. */
    fun lerBase(texto: String): List<ItemCatalogo> = runCatching {
        if (texto.length > MAX_BYTES) return emptyList()
        val categorias = JSONObject(texto.removePrefix("\uFEFF")).getJSONObject("categories")
        val itens = mutableListOf<ItemCatalogo>()
        fun JSONObject.texto(chave: String, max: Int = MAX_CAMPO) =
            if (isNull(chave)) "" else optString(chave).filterNot { it.isISOControl() }.trim().take(max)
        for (categoria in categorias.keys()) {
            val marcas = categorias.getJSONObject(categoria)
            for (marca in marcas.keys()) {
                val modelos = marcas.getJSONArray(marca)
                for (i in 0 until modelos.length()) {
                    val o = modelos.getJSONObject(i)
                    val tipo = o.texto("type")
                    val interna = if (tipo == "inferior") o.texto("internal_dimensions") else ""
                    itens += ItemCatalogo(
                        marca.trim().take(MAX_CAMPO), o.texto("model"), o.texto("reference"), categoria.take(MAX_CAMPO),
                        o.texto("cutout").ifEmpty { interna }, tipo, o.texto("info", 1000),
                    )
                }
            }
        }
        itens.filter { it.modelo.isNotEmpty() }.take(MAX_ITENS)
    }.getOrDefault(emptyList())

    /** Categoria da base → categoria de fábrica da app. */
    val CATEGORIA_APP = mapOf(
        "hobs" to "placa", "sinks" to "lava-loica", "laundry_sinks" to "tanque",
        "washbasins" to "lavatorio-wc", "fireplaces" to "lareira", "sockets" to "tomada-bancada",
        "faucets" to "torneira",
    )
    private val CUBAS = setOf("lava-loica", "tanque", "lavatorio-wc")
    private val INSTALACAO = mapOf("superior" to "SUPERIOR", "inferior" to "INFERIOR", "pousado" to "POUSADO", "à face" to "À FACE")

    fun instalacaoDe(tipo: String) = INSTALACAO[tipo].orEmpty()

    /** Opções de instalação válidas para cada categoria de equipamento. */
    fun instalacoesDaCategoria(categoriaId: String): List<String> = when (categoriaId) {
        "lava-loica", "tanque" -> listOf("SUPERIOR", "INFERIOR", "À FACE", "POUSADO", "EM PEDRA")
        "lavatorio-wc" -> listOf("INFERIOR", "SUPERIOR", "POUSADO", "EM PEDRA")
        "placa", "tomada-bancada" -> listOf("SUPERIOR", "À FACE")
        else -> listOf("INFERIOR", "SUPERIOR", "À FACE", "POUSADO", "EM PEDRA")
    }

    /** Indica se "À FACE" deve ser exibido como "Flush (à face)" para a categoria. */
    fun usaRotuloFlush(categoriaId: String): Boolean =
        categoriaId == "lava-loica" || categoriaId == "tanque" || categoriaId == "placa"

    /** Marca MODELO (encastre) – Ref. REFERÊNCIA; nas cubas a medida vai sozinha. */
    fun nomeCompleto(marca: String, modelo: String, medida: String, referencia: String, categoriaId: String): String {
        val base = "$marca $modelo".trim()
        if (base.isEmpty()) return ""
        // Texto vindo da planilha já pode trazer a medida ou a referência: não repete.
        fun jaTem(parte: String) = letrasENumeros(parte).let { it.isNotEmpty() && it in letrasENumeros(base) }
        val corte = if (medida.isBlank() || jaTem(medida)) "" else " (${if (categoriaId in CUBAS) "" else "encastre "}${medida.trim()})"
        return base + corte + if (referencia.isBlank() || jaTem(referencia)) "" else " – Ref. ${referencia.trim()}"
    }

    private fun linhaCsv(linha: String): ItemCatalogo? {
        val partes = linha.split(if (';' in linha) ';' else ',').map { it.trim().trim('"') }
        val (marca, modelo) = if (partes.size > 1) partes[0] to partes[1] else "" to partes[0]
        if (modelo.isEmpty() || modelo.equals("modelo", ignoreCase = true)) return null
        return ItemCatalogo(marca, modelo)
    }

    internal fun letrasENumeros(s: String) = s.filter { it.isLetterOrDigit() }.uppercase()

    /** O OCR troca O por 0 e I ou L por 1; na comparação com o catálogo contam como iguais. */
    internal fun semConfusoes(s: String) = letrasENumeros(s).replace('O', '0').replace('I', '1').replace('L', '1')

    fun sugerir(lista: List<ItemCatalogo>, consulta: String, limite: Int = 6): List<ItemCatalogo> {
        val palavras = consulta.split(Regex("\\s+")).map(::letrasENumeros).filter { it.isNotEmpty() }
        if (palavras.isEmpty()) return emptyList()
        return lista.asSequence()
            .filter { item -> letrasENumeros("${item.nome} ${item.referencia}").let { nome -> palavras.all { it in nome } } }
            .take(limite)
            .toList()
    }

    fun marcas(lista: List<ItemCatalogo>): List<String> = lista.map { it.marca }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }

    fun comecaPor(texto: String, inicio: String) = letrasENumeros(texto).startsWith(letrasENumeros(inicio))

    /** Palavras na marca, no modelo ou na referência; marca desconhecida não esconde os modelos. */
    fun filtrar(lista: List<ItemCatalogo>, consulta: String, marca: String = ""): List<ItemCatalogo> {
        val daMarca = if (marca.isBlank()) lista else lista.filter { comecaPor(it.marca, marca) }.ifEmpty { lista }
        val palavras = consulta.split(Regex("\\s+")).map(::letrasENumeros).filter { it.isNotEmpty() }
        return daMarca.filter { item -> letrasENumeros("${item.nome} ${item.referencia}").let { alvo -> palavras.all { it in alvo } } }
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

/** Uma palavra da etiqueta e onde está na imagem (0 a 1). */
data class PalavraLida(val texto: String, val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * Equipamento da lista que está escrito na etiqueta, para preencher sem perguntar. É mais exigente que
 * [Catalogo.reconhecer]: o modelo ou a referência tem de aparecer inteiro numa linha, e um código curto ou
 * só de letras (ou de números) só vale com a marca também escrita. Havendo dois possíveis, não escolhe.
 * Espelha `na_lista` em `core/src/catalog.rs`.
 */
class Etiqueta(lista: List<ItemCatalogo>) {
    private class Codigo(texto: String, minimo: Int, soNumeros: Boolean) {
        val chave = Catalogo.semConfusoes(texto)
        val forte = Catalogo.letrasENumeros(texto).let { p ->
            chave.length >= minimo && p.any { it in '0'..'9' } && (soNumeros || p.any { it.isLetter() })
        }

        fun valor(escritos: Set<String>, comMarca: Boolean) = if (chave.length >= 3 && (forte || comMarca) && chave in escritos) chave.length else 0
    }

    private class Entrada(val item: ItemCatalogo) {
        val marca = Catalogo.semConfusoes(item.marca)
        val modelo = Codigo(item.modelo, 5, false)
        val referencia = Codigo(item.referencia, 7, true)
        val nome = Catalogo.semConfusoes(item.nome)
    }

    // As chaves calculam-se uma vez só: a procura corre a cada quadro da câmera.
    private val entradas = lista.map(::Entrada)

    fun achar(texto: String): ItemCatalogo? {
        val escritos = HashSet<String>()
        for (linha in texto.lines()) {
            val partes = linha.split(SEPARADOR).filter { it.isNotEmpty() }.map(Catalogo::semConfusoes)
            for (i in partes.indices) {
                var junto = ""
                for (p in partes.subList(i, minOf(partes.size, i + MAX_PALAVRAS))) {
                    junto += p
                    escritos += junto
                }
            }
        }
        var melhor: Entrada? = null
        var nota = 0
        var empate = false
        for (e in entradas) {
            val comMarca = e.marca.isNotEmpty() && e.marca in escritos
            val tamanho = maxOf(e.modelo.valor(escritos, comMarca), e.referencia.valor(escritos, comMarca))
            if (tamanho == 0) continue
            // Com a marca escrita vale sempre mais do que sem ela.
            val n = tamanho + if (comMarca) 100_000 else 0
            if (n > nota) {
                melhor = e
                nota = n
                empate = false
            } else if (n == nota && e.nome != melhor?.nome) {
                empate = true
            }
        }
        return melhor?.item.takeIf { !empate }
    }

    companion object {
        private const val MAX_PALAVRAS = 6
        private val SEPARADOR = Regex("[^\\p{L}\\p{N}]+")

        /** A palavra sob o ponto, ou a mais próxima até [folga]; -1 se não houver. */
        fun palavraEm(palavras: List<PalavraLida>, x: Float, y: Float, folga: Float): Int {
            var melhor = -1
            var menor = folga * folga
            palavras.forEachIndexed { i, p ->
                val dx = maxOf(p.x - x, 0f, x - p.x - p.w)
                val dy = maxOf(p.y - y, 0f, y - p.y - p.h)
                val d = dx * dx + dy * dy * 4
                if (d < menor) {
                    menor = d
                    melhor = i
                }
            }
            return melhor
        }
    }
}
