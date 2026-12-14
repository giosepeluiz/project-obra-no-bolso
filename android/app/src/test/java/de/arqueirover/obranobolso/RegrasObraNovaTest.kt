package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.nucleo.RegrasObraNova
import org.junit.Assert.assertEquals
import org.junit.Test

class RegrasObraNovaTest {
    @Test
    fun montaONome() {
        assertEquals("FO 123 – JOÃO SÁ / ANA", RegrasObraNova.nomeAutomatico("123", "João Sá", "Ana"))
        assertEquals("CLIENTE", RegrasObraNova.nomeAutomatico("", "cliente", ""))
        assertEquals("FO 1280 – MARTA", RegrasObraNova.nomeAutomatico("FO 1280", "Marta", ""))
        assertEquals("", RegrasObraNova.nomeAutomatico("", " ", ""))
        assertEquals("12345", RegrasObraNova.limparFo("ab12-345 67"))
    }

    @Test
    fun frentesDentroDosLimites() {
        assertEquals("2.5", RegrasObraNova.passoFrentes("", 0.5))
        assertEquals("3", RegrasObraNova.passoFrentes("2.5", 0.5))
        assertEquals("16", RegrasObraNova.ajustarFrentes("99"))
        assertEquals("2.5", RegrasObraNova.ajustarFrentes("1,2"))
        assertEquals("", RegrasObraNova.ajustarFrentes("abc"))
    }

    @Test
    fun completaMateriais() {
        val lista = RegrasObraNova.materiais(
            mapOf(
                "Compac" to listOf("Blanco Luna", "Luna"),
                "Silestone" to listOf("Miami Vena"),
                "Neolith" to listOf("Silk"),
                "Ēclos" to listOf("Ivora"),
                "Granitos" to listOf("Negro Angola"),
            ),
        )
        assertEquals("Compac Luna", RegrasObraNova.sugerirMateriais(lista, "Luna").first())
        assertEquals("Silestone Miami Vena", RegrasObraNova.sugerirMateriais(lista, "sil").first())
        assertEquals(listOf("Ēclos Ivora"), RegrasObraNova.sugerirMateriais(lista, "eclos ivo"))
        assertEquals(listOf("Granito Negro Angola"), RegrasObraNova.sugerirMateriais(lista, "angola"))
        assertEquals(emptyList<String>(), RegrasObraNova.sugerirMateriais(lista, "quintal"))
    }
}
