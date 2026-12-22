package de.arqueirover.obranobolso.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import de.arqueirover.obranobolso.core.ItemDesenho
import de.arqueirover.obranobolso.core.RegrasDesenho
import de.arqueirover.obranobolso.core.RegrasDesenho.Traco
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pintura da nota desenhada, igual à do PC (`components/drawingPaint.ts`).
 * A borracha só apaga o que foi desenhado, nunca a foto de fundo nem as linhas da folha.
 */
object PinturaDesenho {
    fun tamanhoTexto(e: Float) = 12 + e * 2

    /** Letra manuscrita do próprio Android. */
    private val LETRA: Typeface by lazy { Typeface.create("casual", Typeface.NORMAL) }

    private val graos = HashMap<String, Bitmap>()

    /** Grão do lápis (fino) e do giz (com falhas), na cor pedida. */
    @Synchronized
    private fun grao(cor: Int, giz: Boolean): Bitmap = graos.getOrPut("$cor$giz") {
        if (graos.size > 60) graos.clear()
        val lado = 96
        val r = RegrasDesenho.Sorteio(if (giz) 7919 else 104729)
        val pontos = IntArray(lado * lado) {
            val s = r.proximo()
            val a = if (giz) (if (s < 0.38) 0.08 else 0.55 + 0.45 * r.proximo()) else if (s < 0.16) 0.25 else 0.6 + 0.4 * r.proximo()
            Color.argb((a * 255).toInt(), Color.red(cor), Color.green(cor), Color.blue(cor))
        }
        Bitmap.createBitmap(pontos, lado, lado, Bitmap.Config.ARGB_8888)
    }

    /** Tinta do pincel: cor ou grão. A transparência fica à parte, para não somar onde o traço se dobra. */
    private fun tinta(f: String, cor: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cor
        if (f == "lapis" || f == "giz") {
            val zoom = if (f == "giz") 0.9f else 0.5f
            shader = BitmapShader(grao(cor, f == "giz"), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                .apply { setLocalMatrix(Matrix().apply { setScale(zoom, zoom) }) }
        }
        if (f == "borracha") xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    private fun opacidade(f: String) = when (f) {
        "lapis" -> 0.9f
        "giz" -> 0.95f
        "marca_texto" -> 0.38f
        "aquarela" -> 0.15f
        "spray" -> 0.75f
        else -> 1f
    }

    /** Aquarela em três camadas, da mais larga à mais estreita: a tinta junta-se no meio. */
    private fun camadas(f: String) = if (f == "aquarela") floatArrayOf(1f, 0.8f, 0.55f) else floatArrayOf(1f)

    /** Tudo num caminho só: preenchido de uma vez, um traço transparente não escurece onde se dobra. */
    private fun contorno(t: Traco, fator: Float): Path {
        val c = Path()
        fun bola(i: Int) = c.addCircle(t.x(i), t.y(i), max(0.15f, t.l(i) * fator / 2), Path.Direction.CW)
        bola(0)
        for (i in 1 until t.n) {
            val dx = t.x(i) - t.x(i - 1)
            val dy = t.y(i) - t.y(i - 1)
            val d = hypot(dx, dy)
            if (d < 0.01f) continue
            val nx = -dy / d / 2 * fator
            val ny = dx / d / 2 * fator
            val la = t.l(i - 1)
            val lb = t.l(i)
            // Mesmo sentido das bolas, senão os dois anulavam-se onde se cruzam.
            c.moveTo(t.x(i - 1) - nx * la, t.y(i - 1) - ny * la)
            c.lineTo(t.x(i) - nx * lb, t.y(i) - ny * lb)
            c.lineTo(t.x(i) + nx * lb, t.y(i) + ny * lb)
            c.lineTo(t.x(i - 1) + nx * la, t.y(i - 1) + ny * la)
            c.close()
            bola(i)
        }
        return c
    }

    private val EXTREMOS = RectF(-20_000f, -20_000f, 40_000f, 40_000f)

    private inline fun comOpacidade(tela: Canvas, a: Float, pintar: () -> Unit) {
        if (a >= 1f) return pintar()
        val n = tela.saveLayerAlpha(EXTREMOS, (a * 255).toInt())
        pintar()
        tela.restoreToCount(n)
    }

    /** [largura] é a da folha, para o texto não passar da margem. */
    fun item(tela: Canvas, i: ItemDesenho, largura: Float) {
        val cor = Color.parseColor(i.c)
        when (i.f) {
            "texto" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cor; textSize = tamanhoTexto(i.e); typeface = LETRA }
                val t = i.t.orEmpty()
                val medida = p.measureText(t)
                if (medida > largura - 8) p.textScaleX = (largura - 8) / medida
                val x = max(4f, min(i.p[0], largura - 4 - p.measureText(t)))
                tela.drawText(t, x, i.p[1] - (p.ascent() + p.descent()) / 2, p)
            }
            "linha", "seta", "retangulo", "elipse" -> forma(tela, i, cor)
            "spray" -> {
                val g = RegrasDesenho.gotas(i)
                val c = Path()
                for (k in 0 until g.n) c.addCircle(g.x(k), g.y(k), g.l(k), Path.Direction.CW)
                tela.drawPath(c, tinta(i.f, cor).apply { alpha = (0.75f * 255).toInt() })
            }
            else -> {
                val t = RegrasDesenho.tracar(i)
                val p = tinta(i.f, cor)
                if (i.f != "borracha") p.alpha = (opacidade(i.f) * 255).toInt()
                for (fator in camadas(i.f)) tela.drawPath(contorno(t, fator), p)
            }
        }
    }

    private fun forma(tela: Canvas, i: ItemDesenho, cor: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cor
            style = Paint.Style.STROKE
            strokeWidth = i.e
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val (x0, y0) = i.p
        val n = i.p.size
        val x1 = if (n >= 6) i.p[n - 3] else x0
        val y1 = if (n >= 6) i.p[n - 2] else y0
        when (i.f) {
            "retangulo" -> tela.drawRect(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1), p)
            "elipse" -> tela.drawOval(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1), p)
            else -> {
                tela.drawLine(x0, y0, x1, y1, p)
                if (i.f == "seta") {
                    val a = atan2(y1 - y0, x1 - x0)
                    val ponta = min(8 + i.e * 2.5f, hypot(x1 - x0, y1 - y0))
                    for (lado in floatArrayOf(-0.45f, 0.45f)) tela.drawLine(x1, y1, x1 - cos(a + lado) * ponta, y1 - sin(a + lado) * ponta, p)
                }
            }
        }
    }

    /**
     * O traço que ainda está na mão: linhas seguidas em vez do caminho fechado, para acompanhar o dedo.
     * Ao levantar, é pintado de vez por [item].
     */
    fun vivo(tela: Canvas, f: String, cor: Int, t: Traco) {
        val p = tinta(f, cor).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        for (fator in camadas(f)) comOpacidade(tela, if (f == "borracha") 1f else opacidade(f)) {
            if (t.n == 1) {
                p.strokeWidth = max(0.3f, t.l(0) * fator)
                tela.drawPoint(t.x(0), t.y(0), p)
            }
            for (i in 1 until t.n) {
                p.strokeWidth = max(0.3f, (t.l(i) + t.l(i - 1)) / 2 * fator)
                tela.drawLine(t.x(i - 1), t.y(i - 1), t.x(i), t.y(i), p)
            }
        }
    }

    fun folha(tela: Canvas, folha: String, w: Float, h: Float) {
        tela.save()
        tela.clipRect(0f, 0f, w, h)
        tela.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(41, 31, 58, 95); strokeWidth = 0.8f }
        fun passos(de: Float, passo: Float, ate: Float, fazer: (Float) -> Unit) {
            var v = de
            while (v < ate) { fazer(v); v += passo }
        }
        when (folha) {
            "quadriculada" -> {
                passos(20f, 20f, w) { tela.drawLine(it, 0f, it, h, p) }
                passos(20f, 20f, h) { tela.drawLine(0f, it, w, it, p) }
            }
            "pautada" -> {
                passos(72f, 28f, h) { tela.drawLine(0f, it, w, it, p) }
                tela.drawLine(44f, 0f, 44f, h, Paint(p).apply { color = Color.argb(89, 181, 89, 76) })
            }
            "isometrica" -> {
                val t = tan(PI / 6).toFloat()
                passos(20f, 20f, w) { tela.drawLine(it, 0f, it, h, p) }
                passos(-w * t, 40 * t, h + w * t) {
                    tela.drawLine(0f, it, w, it + w * t, p)
                    tela.drawLine(0f, it, w, it - w * t, p)
                }
            }
            "pontilhada" -> {
                p.color = Color.argb(82, 31, 58, 95)
                passos(20f, 20f, h) { y -> passos(20f, 20f, w) { x -> tela.drawRect(x - 0.8f, y - 0.8f, x + 0.8f, y + 0.8f, p) } }
            }
        }
        tela.restore()
    }

    private val SUAVE = Paint(Paint.FILTER_BITMAP_FLAG)

    /** A foto inteira, no meio da folha. */
    fun fundo(tela: Canvas, foto: Bitmap, w: Float, h: Float) {
        val z = min(w / foto.width, h / foto.height)
        val x = (w - foto.width * z) / 2
        val y = (h - foto.height * z) / 2
        tela.drawBitmap(foto, null, RectF(x, y, x + foto.width * z, y + foto.height * z), SUAVE)
    }

    fun imagem(tela: Canvas, bmp: Bitmap, w: Float, h: Float) = tela.drawBitmap(bmp, null, RectF(0f, 0f, w, h), SUAVE)
}

/** Tudo o que já foi desenhado, na resolução final: o traço novo pinta-se por cima, sem refazer o resto. */
class CamadaDesenho(val w: Float, val h: Float) {
    private val escala = min(3f, 2600f / max(w, h))
    val bmp: Bitmap = Bitmap.createBitmap(max(1, (w * escala).toInt()), max(1, (h * escala).toInt()), Bitmap.Config.ARGB_8888)
    private val tela = Canvas(bmp).apply { scale(bmp.width / w, bmp.height / h) }
    /** Itens já pintados, por identidade: é assim que se sabe se basta acrescentar. */
    @Volatile
    var pintados: List<ItemDesenho> = emptyList()
        private set
    private var base: Bitmap? = null

    /** Acrescenta o que falta; devolve falso se for preciso refazer (desfazer, limpar). */
    fun acompanhar(itens: List<ItemDesenho>, baseNova: Bitmap?): Boolean {
        val feitos = pintados
        if (baseNova !== base || feitos.size > itens.size || feitos.indices.any { feitos[it] !== itens[it] }) return false
        for (k in feitos.size until itens.size) PinturaDesenho.item(tela, itens[k], w)
        pintados = itens
        return true
    }

    fun comecar(baseNova: Bitmap?): CamadaDesenho = apply {
        base = baseNova
        baseNova?.let { PinturaDesenho.imagem(tela, it, w, h) }
    }

    /** A imagem final, com folha, foto e traços. */
    fun imagemFinal(folha: String, fundo: Bitmap?): Bitmap {
        val pronta = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(pronta)
        c.scale(bmp.width / w, bmp.height / h)
        PinturaDesenho.folha(c, folha, w, h)
        fundo?.let { PinturaDesenho.fundo(c, it, w, h) }
        PinturaDesenho.imagem(c, bmp, w, h)
        return pronta
    }
}
