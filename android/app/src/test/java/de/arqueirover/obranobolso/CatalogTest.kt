package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.core.Catalogo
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
    fun api_de_encastres_erros_e_torneiras() {
        assertEquals("A base de encastres recusou o acesso (chave inválida).", Catalogo.erroDaApi("""{"error":"unauthorized"}"""))
        assertNull(Catalogo.erroDaApi("""{"categories":{}}"""))
        assertNull(Catalogo.erroDaApi("lixo"))
        val itens = Catalogo.lerBase("""{"categories":{"faucets":{"Alkanatur":[{"model":"Grifo","reference":"ACC_005","cutout":"Ø2.5","type":"superior","info":null}]}},"not_found":[]}""")
        assertEquals("faucets", itens.single().categoria)
        assertEquals("torneira", Catalogo.CATEGORIA_APP["faucets"])
        val u = de.arqueirover.obranobolso.core.BaseEncastres.enderecoBase("https://script.google.com/macros/s/ABC/exec", "#a&b#")
        assertEquals("https://script.google.com/macros/s/ABC/exec?key=%23a%26b%23", u.toString())
        assertTrue(runCatching { de.arqueirover.obranobolso.core.BaseEncastres.enderecoBase("https://evil.com/macros/s/ABC/exec", "k") }.isFailure)
        // Sem a API configurada não há reserva: o JSON antigo foi abandonado.
        assertTrue(runCatching { de.arqueirover.obranobolso.core.BaseEncastres.enderecoBase("", "") }.isFailure)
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
