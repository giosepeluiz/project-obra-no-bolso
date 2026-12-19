package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.core.SincPreferencias
import de.arqueirover.obranobolso.data.ConfigUsuario
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SincPreferenciasTest {
    private fun arquivo(vararg itens: Triple<String, Any, String>): JSONObject {
        val s = JSONObject()
        itens.forEach { (k, v, d) -> s.put(k, JSONObject().put("value", v).put("updatedAt", d).put("updatedBy", "pc")) }
        return JSONObject().put("schema", 1).put("settings", s)
    }

    @Test
    fun padroesViramNullEOArquivoNovoLevaTudo() {
        val v = SincPreferencias.valores(ConfigUsuario())
        assertEquals(JSONObject.NULL, v["jobCodeLabel"])
        assertEquals(JSONObject.NULL, v["archiveAfterDays"])
        assertEquals(JSONObject.NULL, v["syncIntervalMinutes"])
        val r = SincPreferencias.mesclar(SincPreferencias.entradasLocais(ConfigUsuario(), emptyMap()), null)
        assertTrue(r.aplicar.isEmpty())
        assertEquals(SincPreferencias.CHAVES.size, r.arquivo.getJSONObject("settings").length())
    }

    @Test
    fun valeAMudancaMaisRecenteOpcaoPorOpcao() {
        val cfg = ConfigUsuario(tema = "escuro", diasArquivo = 7)
        val datas = mapOf("theme" to "2026-12-19T10:00:00Z", "archiveAfterDays" to "2026-12-19T12:00:00.500Z")
        val remoto = arquivo(
            Triple("theme", "claro", "2026-12-19T11:00:00.000Z"),
            Triple("archiveAfterDays", 0, "2026-12-19T12:00:00Z"),
            Triple("jobCodeLabel", "OS", "2026-12-18T09:00:00Z"),
        )
        val r = SincPreferencias.mesclar(SincPreferencias.entradasLocais(cfg, datas), remoto)
        assertEquals(setOf("theme", "jobCodeLabel"), r.aplicar.keys)
        assertEquals("claro", r.aplicar["theme"]!!.valor)
        assertEquals(7, r.arquivo.getJSONObject("settings").getJSONObject("archiveAfterDays").get("value"))
    }

    @Test
    fun empateDataIlegivelEArquivoCorrompidoNaoMudamNada() {
        val datas = mapOf("font" to "2026-12-19T10:00:00Z")
        val remoto = arquivo(
            Triple("font", "pequeno", "2026-12-19T10:00:00Z"),
            Triple("language", "en-GB", "ontem"),
        )
        val r = SincPreferencias.mesclar(SincPreferencias.entradasLocais(ConfigUsuario(fonte = "grande"), datas), remoto)
        assertTrue(r.aplicar.isEmpty())
        assertNull(SincPreferencias.lerArquivo("{lixo".toByteArray()))
        assertNull(SincPreferencias.lerArquivo(ByteArray(SincPreferencias.MAX_BYTES + 1)))
    }
}
