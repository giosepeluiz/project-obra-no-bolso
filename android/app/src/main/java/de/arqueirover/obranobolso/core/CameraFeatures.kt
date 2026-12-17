package de.arqueirover.obranobolso.core

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Representa uma lente ou fator de zoom rápido na barra da câmera.
 * Quando [cameraIdExterna] não é nulo, seleciona uma câmera física separada
 * (aparelhos em que a ultra-angular não é exposta via minZoomRatio).
 */
data class PresetLente(
    val rotulo: String,
    val zoomAlvo: Float,
    val cameraIdExterna: String? = null,
)

/** Regras puras para cálculos de zoom, lentes e gestos da câmera. */
object CameraRecursos {

    /** Formata o fator de zoom com ponto decimal em qualquer idioma (ex.: `0.6x`, `1x`, `2x`). */
    fun formatarZoom(ratio: Float): String {
        if (!ratio.isFinite() || ratio <= 0f) return "1x"
        val arredondado = (ratio * 10f).roundToInt() / 10f
        val inteiro = arredondado.roundToInt()
        return if (abs(arredondado - inteiro) < 0.05f) {
            "${inteiro}x"
        } else {
            String.format(Locale.US, "%.1fx", arredondado)
        }
    }

    /** Aplica o fator de escala do gesto de pinça dentro dos limites [minZoom, maxZoom]. */
    fun calcularZoomPinch(
        atual: Float,
        fatorEscala: Float,
        minZoom: Float,
        maxZoom: Float,
    ): Float {
        val limiteMin = if (minZoom.isFinite() && minZoom > 0f) minZoom else 1f
        val limiteMax = if (maxZoom.isFinite() && maxZoom >= limiteMin) maxZoom else limiteMin
        val base = if (atual.isFinite() && atual > 0f) atual else 1f
        val fator = if (fatorEscala.isFinite() && fatorEscala > 0f) fatorEscala else 1f
        return (base * fator).coerceIn(limiteMin, limiteMax)
    }

    /**
     * Estima o fator ultra-angular (ex.: `0.6f`) comparando a distância focal da lente
     * ultra-angular com a da lente principal, dentro da faixa `[0.4f, 0.9f]`.
     */
    fun estimarRazaoUltraWide(focalUltraWide: Float, focalPrincipal: Float): Float? {
        if (!focalUltraWide.isFinite() || !focalPrincipal.isFinite()) return null
        if (focalUltraWide <= 0f || focalPrincipal <= 0f) return null
        if (focalUltraWide >= focalPrincipal * 0.85f) return null
        val bruta = (focalUltraWide / focalPrincipal).coerceIn(0.4f, 0.9f)
        return (bruta * 10f).roundToInt() / 10f
    }

    /**
     * Monta os botões de lente/zoom disponíveis para a câmera atual, respeitando os
     * limites reais reportados pelo hardware (máximo de 5 opções para manter a barra limpa).
     */
    fun calcularPresetsZoom(
        minZoom: Float,
        maxZoom: Float,
        ultraWideCameraId: String? = null,
        ultraWideRatioEstimado: Float? = null,
    ): List<PresetLente> {
        val limiteMin = if (minZoom.isFinite() && minZoom > 0f) minZoom else 1f
        val limiteMax = if (maxZoom.isFinite() && maxZoom >= limiteMin) maxZoom else limiteMin

        val lista = mutableListOf<PresetLente>()
        if (limiteMin < 0.95f) {
            lista += PresetLente(formatarZoom(limiteMin), limiteMin)
        } else if (!ultraWideCameraId.isNullOrBlank()) {
            val razao = (ultraWideRatioEstimado ?: 0.6f).coerceIn(0.4f, 0.9f)
            lista += PresetLente(formatarZoom(razao), 1.0f, cameraIdExterna = ultraWideCameraId)
        }

        if (limiteMin <= 1.05f && limiteMax >= 0.95f) {
            lista += PresetLente("1x", 1.0f.coerceIn(limiteMin, limiteMax))
        }
        if (limiteMax >= 2.0f) lista += PresetLente("2x", 2.0f)
        if (limiteMax >= 3.0f) lista += PresetLente("3x", 3.0f)
        if (limiteMax >= 5.0f) lista += PresetLente("5x", 5.0f)

        if (lista.isEmpty()) {
            lista += PresetLente(formatarZoom(limiteMin), limiteMin)
        }
        return lista.take(5)
    }
}
