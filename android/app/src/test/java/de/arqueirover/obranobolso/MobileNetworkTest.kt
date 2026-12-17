package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.core.RedeMovel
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
        assertTrue(RedeMovel.devePerguntar(true, true, true, false, false))
        assertFalse(RedeMovel.devePerguntar(false, true, true, false, false))
        assertFalse(RedeMovel.devePerguntar(true, false, true, false, false))
        assertFalse(RedeMovel.devePerguntar(true, true, false, false, false))
        assertFalse(RedeMovel.devePerguntar(true, true, true, true, false))
        assertFalse(RedeMovel.devePerguntar(true, true, true, false, true))
    }

    @Test
    fun enviaEmDadosMoveisQuandoPermitidoSemBloqueioSilencioso() {
        // Fora dos dados móveis (Wi-Fi / Ethernet): sempre envia
        assertTrue(RedeMovel.podeEnviar(false, false, false))
        assertTrue(RedeMovel.podeEnviar(false, true, false))

        // Nos dados móveis com permissão ligada: envia imediatamente (com ou sem silenciar aviso)
        assertTrue(RedeMovel.podeEnviar(true, true, false))
        assertTrue(RedeMovel.podeEnviar(true, true, true))

        // Nos dados móveis com permissão desligada: bloqueado até ligar ou aceitar na sessão
        assertFalse(RedeMovel.podeEnviar(true, false, true))
        RedeMovel.aceitoAgora = true
        assertTrue(RedeMovel.podeEnviar(true, false, false))
    }
}
