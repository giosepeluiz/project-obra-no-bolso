package de.arqueirover.obranobolso.dados

import org.json.JSONArray
import org.json.JSONObject

/** Resposta de um item do checklist; tudo nulo ou vazio significa "ainda não respondido". */
data class Resposta(
    val tem: Boolean? = null,
    val lado: String? = null,
    val nivel: String? = null,
    val obs: String = "",
)

/** Itens de fábrica, com os mesmos ids do PC (`core/src/itens.rs`). O nome vem da tradução. */
fun itensDeFabrica(): List<ItemChecklistEntity> = listOf(
    Triple("rodatampos", "bancada", "simNao"),
    Triple("rasgos", "bancada", "lado"),
    Triple("rebaixo", "bancada", "lado"),
    Triple("doseador", "bancada", "lado"),
    Triple("triturador", "bancada", "lado"),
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
    private val respostas = dados.optJSONObject(RESPOSTAS) ?: JSONObject()

    fun resposta(id: String): Resposta {
        val r = respostas.optJSONObject(id) ?: return Resposta()
        return Resposta(
            tem = if (r.isNull("tem")) null else r.optBoolean("tem"),
            lado = if (r.isNull("lado")) null else r.optString("lado"),
            nivel = if (r.isNull("nivel")) null else r.optString("nivel"),
            obs = r.optString("obs"),
        )
    }

    fun respondido(id: String): Boolean = respostas.has(id)

    /** Novo JSON com a resposta, guardando até 3 versões anteriores. */
    fun responder(id: String, resposta: Resposta): String {
        val r = resposta.copy(lado = resposta.lado.takeIf { resposta.tem == true }, obs = resposta.obs.trim().take(500))
        if (r == resposta(id)) return dados.toString()
        val novas = JSONObject(respostas.toString())
        if (r == Resposta()) {
            novas.remove(id)
        } else {
            novas.put(
                id,
                JSONObject()
                    .put("tem", r.tem ?: JSONObject.NULL)
                    .put("lado", r.lado ?: JSONObject.NULL)
                    .put("nivel", r.nivel ?: JSONObject.NULL)
                    .put("obs", r.obs),
            )
        }
        val antigo = dados.optJSONArray(HISTORICO) ?: JSONArray()
        val historico = JSONArray().put(respostas)
        for (i in 0 until minOf(antigo.length(), 2)) historico.put(antigo.get(i))
        return JSONObject().put(RESPOSTAS, novas).put(HISTORICO, historico).toString()
    }

    private companion object {
        const val RESPOSTAS = "respostas"
        const val HISTORICO = "historico"
    }
}
