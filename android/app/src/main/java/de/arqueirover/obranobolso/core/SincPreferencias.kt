package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.ConfigUsuario
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Preferências sincronizadas com o PC pelo arquivo `_CONFIG/preferences.json` do Drive.
 * Mesma regra do núcleo (`core/src/preferences.rs`): cada opção leva a data em que mudou
 * e, opção por opção, vale a mudança mais recente. `value: null` = padrão do app.
 */
object SincPreferencias {
    const val ARQUIVO = "preferences.json"
    const val NUNCA_MUDADA = "1970-01-01T00:00:00Z"
    const val MAX_BYTES = 256 * 1024

    val CHAVES = listOf(
        "theme", "font", "language", "animations", "scheduleTechnician",
        "jobCodeLabel", "reviewChecklist", "syncIntervalMinutes", "baseRefreshMinutes", "archiveAfterDays", "apartmentOrder",
        // Só do Android (o PC guarda sem mexer): a bandeja inferior personalizada.
        "androidTray",
    )
    val TEMAS = setOf("sistema", "claro", "escuro")
    val FONTES = setOf("pequeno", "medio", "grande", "muito_grande")
    val IDIOMAS = setOf("pt-BR", "pt-PT", "en-GB", "es-ES")

    /** Uma opção: valor (`JSONObject.NULL` = padrão), quando mudou e em que aparelho. */
    data class Entrada(val valor: Any, val atualizadoEm: String, val atualizadoPor: String = "")

    data class Resultado(val aplicar: Map<String, Entrada>, val arquivo: JSONObject)

    private fun instante(iso: String): Long = runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(Long.MIN_VALUE)

    /** Valor de cada opção no formato do arquivo, a partir das preferências deste aparelho. */
    fun valores(c: ConfigUsuario): Map<String, Any> = mapOf(
        "theme" to c.tema,
        "font" to c.fonte,
        "language" to c.idioma,
        "animations" to c.animacoes,
        "scheduleTechnician" to c.tecnicoAgenda,
        "jobCodeLabel" to (if (c.rotuloCodigo == CodigoObra.PADRAO) JSONObject.NULL else c.rotuloCodigo),
        "reviewChecklist" to (c.checklistConferenciaJson.takeIf { it.isNotBlank() }
            ?.let { runCatching { JSONArray(it) }.getOrNull() } ?: JSONObject.NULL),
        "syncIntervalMinutes" to (if (c.intervaloSincMin == IntervaloSincronia.AUTOMATICO) JSONObject.NULL else c.intervaloSincMin),
        "baseRefreshMinutes" to (if (c.intervaloBaseMin == IntervaloBase.AO_ABRIR) JSONObject.NULL else c.intervaloBaseMin),
        "archiveAfterDays" to (if (c.diasArquivo == RegrasLocal.DIAS_NA_LISTA.toInt()) JSONObject.NULL else c.diasArquivo),
        "apartmentOrder" to (if (c.ordemApartamentos == RegrasPredio.CRESCENTE) JSONObject.NULL else c.ordemApartamentos),
        "androidTray" to (c.bandeja.takeIf { it.isNotBlank() } ?: JSONObject.NULL),
    )

    fun entradasLocais(c: ConfigUsuario, datas: Map<String, String>): Map<String, Entrada> =
        valores(c).mapValues { (k, v) -> Entrada(v, datas[k] ?: NUNCA_MUDADA, "android") }

    /** Lê o arquivo do Drive; grande demais ou ilegível = nenhum arquivo. */
    fun lerArquivo(bytes: ByteArray?): JSONObject? {
        if (bytes == null || bytes.size > MAX_BYTES) return null
        return runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull()
    }

    private fun iguais(a: Any?, b: Any?): Boolean = when {
        a is JSONArray && b is JSONArray -> a.toString() == b.toString()
        a is JSONObject && b is JSONObject -> a.toString() == b.toString()
        a is Number && b is Number -> a.toLong() == b.toLong()
        else -> a == b
    }

    fun mesclar(local: Map<String, Entrada>, remoto: JSONObject?): Resultado {
        val arquivo = JSONObject(remoto?.toString() ?: "{}")
        arquivo.put("schema", maxOf(1, arquivo.optInt("schema", 1)))
        val settings = arquivo.optJSONObject("settings") ?: JSONObject().also { arquivo.put("settings", it) }
        val aplicar = mutableMapOf<String, Entrada>()
        for (chave in CHAVES) {
            val l = local[chave]
            val r = remoto?.optJSONObject("settings")?.optJSONObject(chave)?.let {
                Entrada(it.opt("value") ?: JSONObject.NULL, it.optString("updatedAt"), it.optString("updatedBy"))
            }
            when {
                l != null && r != null && instante(r.atualizadoEm) > instante(l.atualizadoEm) -> {
                    if (!iguais(r.valor, l.valor)) aplicar[chave] = r
                }
                l == null && r != null -> aplicar[chave] = r
                l != null -> settings.put(
                    chave,
                    JSONObject().put("value", l.valor).put("updatedAt", l.atualizadoEm).put("updatedBy", l.atualizadoPor),
                )
            }
        }
        return Resultado(aplicar, arquivo)
    }
}
