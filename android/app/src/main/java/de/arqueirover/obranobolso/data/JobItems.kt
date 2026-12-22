package de.arqueirover.obranobolso.data

import org.json.JSONArray
import org.json.JSONObject

/** Resposta de um item do checklist; tudo nulo ou vazio significa "ainda não respondido". */
data class Resposta(
    val tem: Boolean? = null,
    val lado: String? = null,
    val nivel: String? = null,
    val obs: String = "",
)

/** Itens de fábrica, com os mesmos ids do PC (`core/src/items.rs`). O nome vem da tradução. */
fun itensDeFabrica(): List<ItemChecklistEntity> = listOf(
    Triple("rodatampos", "bancada", "simNao"),
    Triple("rasgos", "bancada", "lado"),
    Triple("rebaixo", "bancada", "lado"),
    Triple("doseador", "bancada", "lado"),
    Triple("triturador", "bancada", "lado"),
    Triple("filtro-agua", "bancada", "lado"),
    Triple("tomada-bancada", "bancada", "simNao"),
    Triple("estacionamento", "logistica", "nivel"),
    Triple("mais-pessoas", "logistica", "simNao"),
    Triple("carro", "logistica", "simNao"),
    Triple("grua", "logistica", "simNao"),
    Triple("elevador", "logistica", "simNao"),
    Triple("dificuldade-escadas", "logistica", "nivel"),
    // Aposentado: a pergunta era ao contrário, por isso as respostas antigas ficam nele.
    Triple("escadas", "logistica", "simNao"),
).mapIndexed { i, (id, grupo, tipo) -> ItemChecklistEntity(id, "", grupo, tipo, true, i, APOSENTADO_EM.takeIf { id == "escadas" }) }

const val APOSENTADO_EM = "2026-12-14T00:00:00Z"

/** Respostas do checklist, no mesmo formato JSON do PC. */
class ItensObra(json: String) {
    private val dados = runCatching { JSONObject(json) }.getOrDefault(JSONObject())
    private val respostas = dados.optJSONObject(ANSWERS) ?: dados.optJSONObject(RESPOSTAS_LEGADO) ?: JSONObject()

    fun resposta(id: String): Resposta {
        val r = respostas.optJSONObject(id) ?: return Resposta()
        return lerRespostaObj(r)
    }

    private fun lerRespostaObj(r: JSONObject): Resposta {
        val hasVal = when {
            r.has("has") -> if (r.isNull("has")) null else r.optBoolean("has")
            r.has("tem") -> if (r.isNull("tem")) null else r.optBoolean("tem")
            else -> null
        }
        val rawSide = when {
            r.has("side") && !r.isNull("side") -> r.optString("side")
            r.has("lado") && !r.isNull("lado") -> r.optString("lado")
            else -> null
        }
        val sideNorm = when (rawSide) {
            "left", "esquerda" -> "left"
            "right", "direita" -> "right"
            else -> rawSide
        }
        val rawLevel = when {
            r.has("level") && !r.isNull("level") -> r.optString("level")
            r.has("nivel") && !r.isNull("nivel") -> r.optString("nivel")
            else -> null
        }
        val levelNorm = when (rawLevel) {
            "easy", "facil" -> "easy"
            "medium", "medio" -> "medium"
            "hard", "dificil" -> "hard"
            else -> rawLevel
        }
        val notesVal = if (r.has("notes") && !r.isNull("notes")) r.optString("notes") else r.optString("obs")
        return Resposta(
            tem = hasVal,
            lado = sideNorm,
            nivel = levelNorm,
            obs = notesVal,
        )
    }

    private fun respostaParaJson(r: Resposta): JSONObject = JSONObject()
        .put("has", r.tem ?: JSONObject.NULL)
        .put("side", r.lado ?: JSONObject.NULL)
        .put("level", r.nivel ?: JSONObject.NULL)
        .put("notes", r.obs)

    private fun normalizarMapaParaIngles(mapa: JSONObject): JSONObject {
        val out = JSONObject()
        for (k in mapa.keys()) {
            val raw = mapa.optJSONObject(k) ?: continue
            val norm = lerRespostaObj(raw)
            out.put(k, respostaParaJson(norm))
        }
        return out
    }

    fun respondido(id: String): Boolean = respostas.has(id)

    fun respondidos(): List<String> = respostas.keys().asSequence().toList()

    /** Estas respostas por cima das de `base` (apartamento por cima do prédio). Só para mostrar. */
    fun sobre(base: ItensObra): String {
        val todas = normalizarMapaParaIngles(base.respostas)
        for (k in respostas.keys()) respostas.optJSONObject(k)?.let { todas.put(k, it) }
        return JSONObject().put(ANSWERS, todas).toString()
    }

    /** Novo JSON com a resposta, guardando até 3 versões anteriores em esquema inglês. */
    fun responder(id: String, resposta: Resposta): String {
        val sideOut = when (resposta.lado.takeIf { resposta.tem == true }) {
            "left", "esquerda" -> "left"
            "right", "direita" -> "right"
            else -> null
        }
        val levelOut = when (resposta.nivel) {
            "easy", "facil" -> "easy"
            "medium", "medio" -> "medium"
            "hard", "dificil" -> "hard"
            else -> resposta.nivel
        }
        val r = resposta.copy(lado = sideOut, nivel = levelOut, obs = resposta.obs.trim().take(500))
        if (r == resposta(id)) return dados.toString()
        val horas = JSONObject((dados.optJSONObject(HORAS) ?: JSONObject()).toString())
            .put(id, de.arqueirover.obranobolso.core.RegrasLocal.agoraIsoUtc())
        val novas = normalizarMapaParaIngles(respostas)
        if (r == Resposta()) {
            novas.remove(id)
        } else {
            novas.put(id, respostaParaJson(r))
        }
        val antigo = dados.optJSONArray(HISTORY) ?: dados.optJSONArray(HISTORICO_LEGADO) ?: JSONArray()
        val historico = JSONArray().put(normalizarMapaParaIngles(respostas))
        for (i in 0 until minOf(antigo.length(), 2)) {
            val antObj = antigo.optJSONObject(i)
            if (antObj != null) historico.put(normalizarMapaParaIngles(antObj))
        }
        return JSONObject().put(ANSWERS, novas).put(HISTORY, historico).put(HORAS, horas).toString()
    }

    private companion object {
        const val ANSWERS = "answers"
        const val HISTORY = "history"
        const val HORAS = de.arqueirover.obranobolso.core.JuncaoDrive.HORAS
        const val RESPOSTAS_LEGADO = "respostas"
        const val HISTORICO_LEGADO = "historico"
    }
}
