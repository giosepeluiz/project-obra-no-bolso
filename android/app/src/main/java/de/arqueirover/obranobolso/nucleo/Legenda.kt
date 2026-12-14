package de.arqueirover.obranobolso.nucleo

import org.json.JSONArray
import org.json.JSONObject

/**
 * Texto escrito sobre uma foto. Fica guardado ao lado da foto (não é gravado na imagem),
 * por isso pode ser corrigido depois; as 3 versões anteriores são mantidas.
 */
data class Legenda(
    val texto: String = "",
    val canto: String = "ie", // s|i (superior/inferior) + e|d (esquerda/direita)
    val fonte: String = "sans", // sans | serif | mono
    val negrito: Boolean = true,
    val tamanho: Int = 1, // 0 pequeno, 1 médio, 2 grande
) {
    private fun objeto() = JSONObject()
        .put("texto", texto)
        .put("canto", canto)
        .put("fonte", fonte)
        .put("negrito", negrito)
        .put("tamanho", tamanho)

    /** JSON a guardar na foto, levando para o histórico o que havia antes. */
    fun gravarSobre(anteriorJson: String): String {
        val limpa = copy(texto = texto.trim().take(LIMITE))
        val anterior = ler(anteriorJson)
        if (limpa == anterior) return anteriorJson
        val antigo = runCatching { JSONObject(anteriorJson).optJSONArray("historico") }.getOrNull() ?: JSONArray()
        val historico = JSONArray()
        if (anterior.texto.isNotEmpty()) historico.put(anterior.objeto())
        var i = 0
        while (i < antigo.length() && historico.length() < 3) historico.put(antigo.get(i++))
        return limpa.objeto().put("historico", historico).toString()
    }

    companion object {
        const val LIMITE = 200
        val ESCALAS = floatArrayOf(0.028f, 0.040f, 0.058f)

        fun ler(json: String): Legenda = runCatching {
            val o = JSONObject(json)
            Legenda(
                texto = o.optString("texto"),
                canto = o.optString("canto", "ie"),
                fonte = o.optString("fonte", "sans"),
                negrito = o.optBoolean("negrito", true),
                tamanho = o.optInt("tamanho", 1),
            )
        }.getOrDefault(Legenda())
    }
}
