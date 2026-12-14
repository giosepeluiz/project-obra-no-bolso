package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.nucleo.RegrasLocal
import de.arqueirover.obranobolso.ui.tema.fatorFonte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegrasLocalTest {
    @Test
    fun t033_linkCanonicoEValidacaoSinalPortugal() {
        assertEquals(
            "https://coordenadas.arqueirover.de/?c=38.768120,-9.165940",
            RegrasLocal.gerarLinkCanonico(38.76812, -9.16594)
        )
        assertEquals(
            "Estas coordenadas parecem erradas (falta o sinal de menos?)",
            RegrasLocal.validarCoordenadaPortugalOuSinal(38.693292, 9.2983144)
        )
        assertNull(RegrasLocal.validarCoordenadaPortugalOuSinal(38.693292, -9.2983144))
    }

    @Test
    fun t032_medidaEmCmSempreComPonto() {
        assertEquals("0.8", RegrasLocal.normalizarMedidaCm("0,8"))
        assertEquals("56.0 x 49.5", RegrasLocal.normalizarMedidaCm("56,0 x 49,5"))
    }

    @Test
    fun t008_nuncaApagaArquivoLocalSemConfirmado() {
        assertFalse(RegrasLocal.podeApagarArquivoLocal("CAPTURADO"))
        assertFalse(RegrasLocal.podeApagarArquivoLocal("PREPARADO"))
        assertFalse(RegrasLocal.podeApagarArquivoLocal("ENVIANDO"))
        assertFalse(RegrasLocal.podeApagarArquivoLocal("ENVIADO"))
        assertTrue(RegrasLocal.podeApagarArquivoLocal("CONFIRMADO"))
    }

    @Test
    fun t010_lixeiraExigeLimparExato() {
        assertFalse(RegrasLocal.validarConfirmacaoLimpar(""))
        assertFalse(RegrasLocal.validarConfirmacaoLimpar("limpar"))
        assertTrue(RegrasLocal.validarConfirmacaoLimpar("LIMPAR"))
    }

    @Test
    fun notaAcessoPonteiroEObrasPredioOrdenadas() {
        val nota = RegrasLocal.criarNotaAcessoPonteiro("n1", "o1", "Portão 80 cm", "2026-12-12T12:00:00Z")
        assertEquals("acesso_obra", nota.origem)

        val lista = listOf("10º DTO", "1º ESQ", "R/C ESQ", "CV DTO")
        val ordenada = lista.sortedWith(
            compareBy(
                { RegrasLocal.chaveOrdemApartamento(it).first },
                { RegrasLocal.chaveOrdemApartamento(it).second },
                { RegrasLocal.chaveOrdemApartamento(it).third },
            )
        )
        assertEquals(listOf("CV DTO", "R/C ESQ", "1º ESQ", "10º DTO"), ordenada)
    }

    @Test
    fun escalasDeFonteConferemPadroes() {
        assertEquals(0.875f, fatorFonte("pequeno"), 0.001f)
        assertEquals(1.0f, fatorFonte("medio"), 0.001f)
        assertEquals(1.15f, fatorFonte("grande"), 0.001f)
        assertEquals(1.30f, fatorFonte("muito_grande"), 0.001f)
        assertEquals("0.8.0", BuildConfig.VERSION_NAME)
    }
}
