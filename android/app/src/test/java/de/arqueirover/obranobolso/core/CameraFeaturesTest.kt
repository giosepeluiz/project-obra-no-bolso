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
}
