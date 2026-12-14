package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.nucleo.Catalogo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogoTest {
    private val lista = Catalogo.ler("marca;modelo\nBosch;PXE651FC1E\nBosch;PXE651\nTeka;IZ 6320\n;\n")

    @Test
    fun le_csv_e_ignora_lixo() {
        assertEquals(3, lista.size)
        assertTrue(Catalogo.ler("\n\n").isEmpty())
    }

    @Test
    fun sugere_e_reconhece() {
        assertEquals(2, Catalogo.sugerir(lista, "bosch 651").size)
        assertTrue(Catalogo.sugerir(lista, "  ").isEmpty())
        assertEquals("PXE651FC1E", Catalogo.reconhecer(lista, "E-Nr PXE651 FCI E/OI")?.modelo)
        val fora = Catalogo.reconhecer(lista, "SIEMENS 220-240V 50/60Hz 7400W E-Nr: EH875FFB1E FD 9912")
        assertEquals("Siemens EH875FFB1E", fora?.nome)
        assertNull(Catalogo.reconhecer(lista, "Feito na Alemanha 230V 2024"))
    }
}
