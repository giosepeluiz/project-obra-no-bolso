package de.arqueirover.obranobolso.core

import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/** Regras da nova retificação (espelham core/src/rules/name.rs e desktop/ui/src/data/materials.ts). */
object RegrasObraNova {
    const val MAX_FO = 5
    val ESPESSURAS = listOf("0.4", "0.6", "0.8", "1.2", "2", "3")

    /** Valores guardados (iguais aos da planilha). */
    val INSTALACOES = listOf("INFERIOR", "SUPERIOR", "À FACE", "POUSADO", "EM PEDRA")

    fun limparFo(fo: String, rotulo: String = CodigoObra.PADRAO) = CodigoObra.limparCodigo(fo, rotulo)

    /** "FO 123 – CLIENTE / DONO", em maiúsculas; partes vazias ficam de fora. */
    fun nomeAutomatico(fo: String, cliente: String, dono: String, rotulo: String = CodigoObra.PADRAO): String {
        val pessoas = listOf(cliente.trim(), dono.trim()).filter { it.isNotEmpty() }.joinToString(" / ")
        return listOf(CodigoObra.comRotulo(fo, rotulo), pessoas)
            .filter { it.isNotEmpty() }
            .joinToString(" – ")
            .uppercase(Locale.ROOT)
    }

    /** Ajusta ao passo de 0.5 entre 2.5 e 16; vazio continua vazio. */
    fun ajustarFrentes(texto: String): String {
        val n = texto.trim().replace(',', '.').toDoubleOrNull() ?: return ""
        val v = ((n * 2).roundToInt() / 2.0).coerceIn(2.5, 16.0)
        return if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
    }

    fun passoFrentes(atual: String, passo: Double): String {
        val v = ajustarFrentes(atual)
        return if (v.isEmpty()) "2.5" else ajustarFrentes((v.toDouble() + passo).toString())
    }

    private fun simples(s: String) =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale.ROOT).trim()

    /** "Marca Cor" de cada material; nas pedras naturais a marca é o tipo, no singular. */
    fun materiais(catalogo: Map<String, List<String>>): List<Pair<String, String>> =
        catalogo.flatMap { (chave, cores) ->
            val marca = when (chave) {
                "Granites", "Granitos" -> "Granito"
                "Marbles", "Mármores" -> "Mármore"
                else -> chave
            }
            cores.map { marca to it }
        }

    /** Ordem: cor ou nome exato, começo da marca, começo da cor, começo de cada palavra. */
    fun sugerirMateriais(lista: List<Pair<String, String>>, consulta: String, limite: Int = 8): List<String> {
        val q = simples(consulta)
        if (q.isEmpty()) return emptyList()
        val partes = q.split(Regex("\\s+"))
        return lista.mapNotNull { (marca, cor) ->
            val m = simples(marca)
            val c = simples(cor)
            val palavras = "$m $c".split(Regex("[\\s/-]+"))
            val nota = when {
                c == q || "$m $c" == q -> 0
                m.startsWith(q) -> 1
                c.startsWith(q) -> 2
                partes.all { p -> palavras.any { it.startsWith(p) } } -> 3
                else -> return@mapNotNull null
            }
            nota to "$marca $cor"
        }.sortedWith(compareBy({ it.first }, { it.second })).take(limite).map { it.second }
    }
}

/** O que o formulário entrega ao repositório. */
data class DadosNovaObra(
    val ehPredio: Boolean = false,
    val fo: String = "",
    val orc: String = "",
    val cliente: String = "",
    val donoDaObra: String = "",
    val telefone: String = "",
    val telefoneDono: String = "",
    val material: String = "",
    val espessura: String = "",
    val frentes: String = "",
    val dataVisita: String = "",
    val tecnico: String = "",
    val morada: String = "",
    val coordenada: String = "",
    val observacoes: String = "",
    /** Nome do código escolhido em Personalizar (padrão FO). */
    val rotuloCodigo: String = CodigoObra.PADRAO,
    /** Só nos apartamentos: o nome é escrito pela pessoa, nunca o automático. */
    val nomeApartamento: String? = null,
) {
    /** Nome da obra segundo o nome do código escolhido (padrão FO). */
    fun nomeCom(rotulo: String) = RegrasObraNova.nomeAutomatico(fo, cliente, donoDaObra, rotulo)

    val nome get() = nomeApartamento?.let(RegrasPredio::limparNome) ?: nomeCom(rotuloCodigo)
}
