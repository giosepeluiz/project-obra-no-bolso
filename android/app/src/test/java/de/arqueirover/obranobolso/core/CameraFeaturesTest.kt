package de.arqueirover.obranobolso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraRecursosTest {

    @Test
    fun samsungMultiCameraExpoeUltraWide1x2x3x5x() {
        val presets = CameraRecursos.calcularPresetsZoom(minZoom = 0.6f, maxZoom = 30.0f)
        assertEquals(listOf("0.6x", "1x", "2x", "3x", "5x"), presets.map { it.rotulo })
        assertEquals(0.6f, presets.first().zoomAlvo, 0.01f)
        assertNull(presets.first().cameraIdExterna)
    }

    @Test
    fun ultraWideFisicaSeparadaQuandoMinZoomE1x() {
        val razao = CameraRecursos.estimarRazaoUltraWide(focalUltraWide = 1.8f, focalPrincipal = 3.0f)
        assertEquals(0.6f, razao!!, 0.01f)

        val presets = CameraRecursos.calcularPresetsZoom(
            minZoom = 1.0f,
            maxZoom = 8.0f,
            ultraWideCameraId = "2",
            ultraWideRatioEstimado = razao,
        )
        assertEquals(listOf("0.6x", "1x", "2x", "3x", "5x"), presets.map { it.rotulo })
        assertEquals("2", presets.first().cameraIdExterna)
    }

    @Test
    fun aparelhoSemUltraWideESemTeleMostraApenasFaixaSuportada() {
        val simples = CameraRecursos.calcularPresetsZoom(minZoom = 1.0f, maxZoom = 4.0f)
        assertEquals(listOf("1x", "2x", "3x"), simples.map { it.rotulo })

        val fixo = CameraRecursos.calcularPresetsZoom(minZoom = 1.0f, maxZoom = 1.0f)
        assertEquals(listOf("1x"), fixo.map { it.rotulo })
    }

    @Test
    fun formatarZoomUsaPontoDecimalELimpaInteiros() {
        assertEquals("0.6x", CameraRecursos.formatarZoom(0.6001f))
        assertEquals("1x", CameraRecursos.formatarZoom(1.02f))
        assertEquals("1.5x", CameraRecursos.formatarZoom(1.48f))
        assertEquals("5x", CameraRecursos.formatarZoom(5.0f))
        assertEquals("1x", CameraRecursos.formatarZoom(Float.NaN))
    }

    @Test
    fun calcularZoomPinchRespeitaLimitesEValoresInvalidos() {
        assertEquals(1.5f, CameraRecursos.calcularZoomPinch(1.0f, 1.5f, 0.6f, 10.0f), 0.001f)
        assertEquals(0.6f, CameraRecursos.calcularZoomPinch(0.8f, 0.4f, 0.6f, 10.0f), 0.001f)
        assertEquals(10.0f, CameraRecursos.calcularZoomPinch(8.0f, 2.0f, 0.6f, 10.0f), 0.001f)
        assertEquals(1.0f, CameraRecursos.calcularZoomPinch(Float.NaN, Float.POSITIVE_INFINITY, 0.6f, 10.0f), 0.001f)
        assertEquals(0.6f, CameraRecursos.calcularZoomPinch(1.0f, -2.0f, 0.6f, 10.0f).let {
            // fator negativo cai para 1f -> retorna base 1f; com base 0.5f cai para limiteMin 0.6f
            CameraRecursos.calcularZoomPinch(0.5f, -2.0f, 0.6f, 10.0f)
        }, 0.001f)
    }

    @Test
    fun estimarRazaoUltraWideRejeitaFocaisInvalidasOuSemGrandeAngular() {
        assertNull(CameraRecursos.estimarRazaoUltraWide(0f, 4.5f))
        assertNull(CameraRecursos.estimarRazaoUltraWide(4.4f, 4.5f))
        assertNull(CameraRecursos.estimarRazaoUltraWide(Float.NaN, 4.5f))
    }

    @Test
    fun fotoSaiNaPosicaoRealDoCelularMesmoComATelaTravadaEmPe() {
        // Em pé, deitado com o topo para a direita (90°), de cabeça para baixo e para a esquerda.
        assertEquals(0, CameraRecursos.rotacaoDoAparelho(5))
        assertEquals(0, CameraRecursos.rotacaoDoAparelho(350))
        assertEquals(3, CameraRecursos.rotacaoDoAparelho(90))
        assertEquals(2, CameraRecursos.rotacaoDoAparelho(180))
        assertEquals(1, CameraRecursos.rotacaoDoAparelho(270))
        // Sensor sem leitura (celular deitado na mesa): mantém a última posição.
        assertNull(CameraRecursos.rotacaoDoAparelho(-1))
        // Valores estranhos acima de 360 também funcionam.
        assertEquals(3, CameraRecursos.rotacaoDoAparelho(450))
    }

    @Test
    fun pertoDaDiagonalNaoFicaTrocandoDePosicao() {
        // Em pé (0) e inclinado até 55°: continua em pé.
        assertEquals(0, CameraRecursos.rotacaoDoAparelho(50, atual = 0))
        // Passou bem da diagonal: troca para deitado.
        assertEquals(3, CameraRecursos.rotacaoDoAparelho(60, atual = 0))
        // Deitado (3, centro 90°) e voltando até 40°: continua deitado.
        assertEquals(3, CameraRecursos.rotacaoDoAparelho(40, atual = 3))
        assertEquals(0, CameraRecursos.rotacaoDoAparelho(30, atual = 3))
        // Atravessando o zero (350° é perto de 0°).
        assertEquals(0, CameraRecursos.rotacaoDoAparelho(310, atual = 0))
        assertEquals(1, CameraRecursos.rotacaoDoAparelho(300, atual = 0))
    }

    @Test
    fun textoFicaNoMesmoCantoDaFotoComOCelularVirado() {
        // Em pé nada muda; topo para a esquerda (rotação 1): o superior esquerdo da foto é o superior direito da tela.
        assertEquals(0, CameraRecursos.quartosNaTela(0, 0))
        assertEquals("se", CameraRecursos.cantoNaTela("se", 0))
        assertEquals("sd", CameraRecursos.cantoNaTela("se", CameraRecursos.quartosNaTela(1, 0)))
        assertEquals("id", CameraRecursos.cantoNaTela("se", CameraRecursos.quartosNaTela(2, 0)))
        assertEquals("ie", CameraRecursos.cantoNaTela("se", CameraRecursos.quartosNaTela(3, 0)))
        // Com a rotação automática a tela já virou junto: não gira duas vezes.
        assertEquals(0, CameraRecursos.quartosNaTela(1, 1))
        assertEquals(3, CameraRecursos.quartosNaTela(0, 1))
        // Canto estranho no JSON cai no padrão (inferior esquerdo).
        assertEquals("ie", CameraRecursos.cantoNaTela("xx", 0))
    }

    @Test
    fun tratamentoDoFabricanteNaoTiraRecursos() {
        val normal = CapacidadesCamera(0.6f, 8f, exposicao = true, focoAoTocar = true)
        assertEquals(true, CameraRecursos.tratamentoServe(normal, normal.copy(zoomMax = 4f)))
        assertEquals(false, CameraRecursos.tratamentoServe(normal, normal.copy(zoomMin = 1f)))
        assertEquals(false, CameraRecursos.tratamentoServe(normal, normal.copy(zoomMax = 1f)))
        assertEquals(false, CameraRecursos.tratamentoServe(normal, normal.copy(exposicao = false)))
        assertEquals(false, CameraRecursos.tratamentoServe(normal, normal.copy(focoAoTocar = false)))
        val simples = CapacidadesCamera(1f, 1f, exposicao = false, focoAoTocar = false)
        assertEquals(true, CameraRecursos.tratamentoServe(simples, simples))
    }
}
