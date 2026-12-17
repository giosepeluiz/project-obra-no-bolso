package de.arqueirover.obranobolso.core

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
        .put("text", texto)
        .put("corner", canto)
        .put("font", fonte)
        .put("bold", negrito)
        .put("size", tamanho)

    /** JSON a guardar na foto, levando para o histórico o que havia antes. */
    fun gravarSobre(anteriorJson: String): String {
        val limpa = copy(texto = texto.trim().take(LIMITE))
        val anterior = ler(anteriorJson)
        if (limpa == anterior) return anteriorJson
        val antigo = runCatching {
            val prevObj = JSONObject(anteriorJson)
            prevObj.optJSONArray("history") ?: prevObj.optJSONArray("historico")
        }.getOrNull() ?: JSONArray()
        val historico = JSONArray()
        if (anterior.texto.isNotEmpty()) historico.put(anterior.objeto())
        var i = 0
        while (i < antigo.length() && historico.length() < 3) {
            val antObj = antigo.optJSONObject(i++)
            if (antObj != null) {
                historico.put(ler(antObj.toString()).objeto())
            }
        }
        return limpa.objeto().put("history", historico).toString()
    }

    companion object {
        const val LIMITE = 200
        val ESCALAS = floatArrayOf(0.028f, 0.040f, 0.058f)

        fun ler(json: String): Legenda = runCatching {
            val o = JSONObject(json)
            val txt = if (o.has("text") && !o.isNull("text")) o.optString("text") else o.optString("texto")
            val cnt = when {
                o.has("corner") && !o.isNull("corner") -> o.optString("corner", "ie")
                o.has("canto") && !o.isNull("canto") -> o.optString("canto", "ie")
                else -> "ie"
            }
            val fnt = when {
                o.has("font") && !o.isNull("font") -> o.optString("font", "sans")
                o.has("fonte") && !o.isNull("fonte") -> o.optString("fonte", "sans")
                else -> "sans"
            }
            val bld = when {
                o.has("bold") && !o.isNull("bold") -> o.optBoolean("bold", true)
                o.has("negrito") && !o.isNull("negrito") -> o.optBoolean("negrito", true)
                else -> true
            }
            val sz = when {
                o.has("size") && !o.isNull("size") -> o.optInt("size", 1)
                o.has("tamanho") && !o.isNull("tamanho") -> o.optInt("tamanho", 1)
                else -> 1
            }
            Legenda(
                texto = txt,
                canto = cnt,
                fonte = fnt,
                negrito = bld,
                tamanho = sz,
            )
        }.getOrDefault(Legenda())
    }
}
