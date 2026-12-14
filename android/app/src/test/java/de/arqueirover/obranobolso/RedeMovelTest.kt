package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.nucleo.RedeMovel
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedeMovelTest {
    @After
    fun limpar() {
        RedeMovel.aceitoAgora = false
    }

    @Test
    fun perguntaSoQuandoFazSentido() {
        assertTrue(RedeMovel.devePerguntar(true, true, true, true, false))
        assertFalse(RedeMovel.devePerguntar(false, true, true, true, false))
        assertFalse(RedeMovel.devePerguntar(true, false, true, true, false))
        assertFalse(RedeMovel.devePerguntar(true, true, false, true, false))
        assertFalse(RedeMovel.devePerguntar(true, true, true, false, false))
        assertFalse(RedeMovel.devePerguntar(true, true, true, true, true))
    }

    @Test
    fun semRespostaNaoEnviaPorDadosMoveis() {
        assertTrue(RedeMovel.podeEnviar(false, false, false))
        assertFalse(RedeMovel.podeEnviar(true, true, false))
        assertTrue(RedeMovel.podeEnviar(true, true, true))
        assertFalse(RedeMovel.podeEnviar(true, false, true))
        RedeMovel.aceitoAgora = true
        assertTrue(RedeMovel.podeEnviar(true, true, false))
    }
}
