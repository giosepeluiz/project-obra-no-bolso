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

/** O que uma câmera oferece; serve para comparar com e sem o tratamento de imagem do fabricante. */
data class CapacidadesCamera(val zoomMin: Float, val zoomMax: Float, val exposicao: Boolean, val focoAoTocar: Boolean)

/** Regras puras para cálculos de zoom, lentes e gestos da câmera. */
object CameraRecursos {

    /**
     * Rotação da foto (valores de `Surface.ROTATION_*`: 0, 1 = 90°, 2 = 180°, 3 = 270°) a partir do
     * sensor de orientação, em graus (0 = em pé, 90 = deitado com o topo para a direita).
     * Assim a foto sai na posição em que o celular estava, mesmo com a rotação automática da tela
     * desligada. Perto da fronteira entre duas posições mantém a [atual] (folga de 10°), para não
     * ficar trocando quando o celular está quase na diagonal. `null` quando o sensor não sabe
     * (celular deitado na mesa, por exemplo): aí vale a última posição conhecida.
     */
    fun rotacaoDoAparelho(graus: Int, atual: Int = -1): Int? {
        if (graus < 0) return null
        val g = graus % 360
        if (atual in 0..3) {
            val centro = (4 - atual) % 4 * 90
            val distancia = abs(g - centro).let { minOf(it, 360 - it) }
            if (distancia <= 55) return atual
        }
        return when (g) {
            in 45..134 -> 3
            in 135..224 -> 2
            in 225..314 -> 1
            else -> 0
        }
    }

    /** Cantos da foto no sentido do relógio, a partir do superior esquerdo. */
    private val CANTOS = listOf("se", "sd", "id", "ie")

    /** Quartos de volta (sentido do relógio) para o que está na tela ficar em pé com o celular virado. */
    fun quartosNaTela(rotacaoCelular: Int, rotacaoTela: Int): Int = Math.floorMod(rotacaoCelular - rotacaoTela, 4)

    /** Canto da TELA onde fica o [canto] da FOTO: deitando o celular, o superior esquerdo muda de lugar. */
    fun cantoNaTela(canto: String, quartos: Int): String =
        CANTOS[Math.floorMod(CANTOS.indexOf(canto).let { if (it < 0) 3 else it } + quartos, 4)]

    /** Uma foto que demora mais do que isto desliga o tratamento do fabricante nesta sessão. */
    const val FOTO_LENTA_MS = 2_500L

    /**
     * O tratamento de imagem do fabricante (HDR e afins) só é usado se não tirar nada de quem fotografa:
     * lente ultra-angular, zoom até 2x, exposição e foco ao tocar.
     */
    fun tratamentoServe(normal: CapacidadesCamera, tratada: CapacidadesCamera): Boolean =
        tratada.zoomMin <= normal.zoomMin + 0.05f &&
            tratada.zoomMax >= minOf(normal.zoomMax, 2f) - 0.05f &&
            (tratada.exposicao || !normal.exposicao) &&
            (tratada.focoAoTocar || !normal.focoAoTocar)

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
