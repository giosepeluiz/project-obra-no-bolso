package de.arqueirover.obranobolso.core

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Modelo da nota desenhada, igual ao do PC (`desktop/ui/src/data/drawing.ts`).
 * O desenho viaja dentro do próprio PNG, num bloco à parte ("obTr") que os outros programas ignoram:
 * quem abre a nota continua os traços de onde ficaram, em qualquer aparelho, sem arquivo a mais no Drive.
 */
class ItemDesenho(
    val f: String,
    val c: String,
    val e: Float,
    /** x, y, pressão (0 a 1), repetidos. */
    val p: FloatArray,
    val t: String? = null,
)

class Desenho(
    val w: Float,
    val h: Float,
    val folha: String,
    /** Desenho antigo, sem traços guardados: imagem PNG (base64) que a borracha também apaga. */
    val base: String? = null,
    /** Foto de fundo (JPEG em base64), que a borracha não toca. */
    val fundo: String? = null,
    val itens: List<ItemDesenho> = emptyList(),
) {
    fun com(w: Float = this.w, h: Float = this.h, folha: String = this.folha, base: String? = this.base, fundo: String? = this.fundo, itens: List<ItemDesenho> = this.itens) =
        Desenho(w, h, folha, base, fundo, itens)

    val vazio: Boolean get() = itens.isEmpty() && base == null && fundo == null
}

object RegrasDesenho {
    val PINCEIS = listOf("lapis", "caneta", "tinteiro", "pincel", "aquarela", "canetao", "marca_texto", "giz", "spray")
    val FORMAS = listOf("linha", "seta", "retangulo", "elipse")
    val FOLHAS = listOf("branca", "quadriculada", "pautada", "pontilhada", "isometrica")
    const val ESPESSURA_MAX = 40
    private val TODAS = PINCEIS + FORMAS + "borracha" + "texto"
    private val COR = Regex("#[0-9A-Fa-f]{6}")
    private val BASE64 = Regex("[A-Za-z0-9+/=]+")

    /** Tons de escrever primeiro; depois os pastel. */
    val CORES = listOf(
        "preto" to "#15191E", "grafite" to "#4A5057", "marinho" to "#1F3A5F", "petroleo" to "#3F7A8C", "musgo" to "#5E8466", "tijolo" to "#B5594C",
        "vinho" to "#8A4153", "ameixa" to "#7E5A8C", "castanho" to "#6B4A35", "ocre" to "#C29A4B", "prata" to "#A9B0B8", "branco" to "#FFFFFF",
        "rosa" to "#E3A6B0", "coral" to "#E59A86", "pessego" to "#EDBE92", "manteiga" to "#E8D28A", "salvia" to "#A9BE93", "menta" to "#93C7AE",
        "agua" to "#8FC3C8", "ceu" to "#93B8DA", "nevoa" to "#8C9CC9", "lavanda" to "#B3A3D6", "malva" to "#C79BC0", "areia" to "#CDBBA0",
    )

    // ---------- JSON ----------

    private fun numero(v: Any?, min: Float, max: Float, padrao: Float): Float {
        val n = (v as? Number)?.toDouble() ?: return padrao
        return if (n.isNaN() || n.isInfinite()) padrao else n.toFloat().coerceIn(min, max)
    }

    private fun base64(v: Any?): String? = (v as? String)?.takeIf { it.isNotEmpty() && BASE64.matches(it) }

    fun ler(json: String): Desenho? = runCatching {
        val o = JSONObject(json)
        val lista = o.optJSONArray("itens") ?: return null
        if (o.optInt("v") != 1) return null
        val itens = (0 until min(lista.length(), 20_000)).mapNotNull { k ->
            val i = lista.optJSONObject(k) ?: return@mapNotNull null
            val pontos = i.optJSONArray("p") ?: return@mapNotNull null
            if (pontos.length() < 3) return@mapNotNull null
            ItemDesenho(
                f = i.optString("f").takeIf { it in TODAS } ?: "caneta",
                c = i.optString("c").takeIf { COR.matches(it) } ?: "#15191E",
                e = numero(i.opt("e"), 0.5f, 200f, 4f),
                p = FloatArray(pontos.length() / 3 * 3) { n ->
                    if (n % 3 == 2) numero(pontos.opt(n), 0f, 1f, 0.5f) else numero(pontos.opt(n), -20_000f, 20_000f, 0f)
                },
                t = (i.opt("t") as? String)?.take(200),
            )
        }
        Desenho(
            w = numero(o.opt("w"), 50f, 8000f, 800f),
            h = numero(o.opt("h"), 50f, 8000f, 600f),
            folha = o.optString("folha").takeIf { it in FOLHAS } ?: "branca",
            base = base64(o.opt("base")),
            fundo = base64(o.opt("fundo")),
            itens = itens,
        )
    }.getOrNull()

    /** Uma casa decimal na posição e duas na pressão chegam, e o arquivo fica pequeno. */
    fun escrever(d: Desenho): String {
        val itens = JSONArray()
        d.itens.forEach { i ->
            val pontos = JSONArray()
            i.p.forEachIndexed { k, n ->
                val casas = if (k % 3 == 2) 100.0 else 10.0
                val v = (n * casas).roundToLong() / casas
                if (v % 1.0 == 0.0) pontos.put(v.toLong()) else pontos.put(v)
            }
            itens.put(JSONObject().put("f", i.f).put("c", i.c).put("e", i.e.toDouble()).put("p", pontos).apply { i.t?.let { put("t", it) } })
        }
        val o = JSONObject().put("v", 1).put("w", d.w.toDouble()).put("h", d.h.toDouble()).put("folha", d.folha)
        d.base?.let { o.put("base", it) }
        d.fundo?.let { o.put("fundo", it) }
        return o.put("itens", itens).toString()
    }

    // ---------- O bloco dentro do PNG ----------

    private const val TIPO = 0x6f625472 // "obTr"
    private const val ASSINATURA = -0x76afb1b9 // 0x89504E47

    private class Bloco(val tipo: Int, val de: Int, val ate: Int)

    private fun blocos(png: ByteArray): List<Bloco> {
        val v = ByteBuffer.wrap(png)
        if (png.size < 8 || v.getInt(0) != ASSINATURA) return emptyList()
        val lista = mutableListOf<Bloco>()
        var i = 8
        while (i + 12 <= png.size) {
            val ate = i + 12L + (v.getInt(i).toLong() and 0xffffffffL)
            if (ate > png.size) break
            lista += Bloco(v.getInt(i + 4), i, ate.toInt())
            i = ate.toInt()
        }
        return lista
    }

    fun guardarNoPng(png: ByteArray, json: String): ByteArray {
        val lista = blocos(png)
        if (lista.isEmpty()) return png
        val dados = json.toByteArray()
        val novo = ByteBuffer.allocate(12 + dados.size).putInt(dados.size).putInt(TIPO).put(dados)
        novo.putInt(CRC32().apply { update(novo.array(), 4, 4 + dados.size) }.value.toInt())
        val saida = java.io.ByteArrayOutputStream(png.size + novo.capacity())
        saida.write(png, 0, lista[0].ate)
        saida.write(novo.array())
        lista.drop(1).filter { it.tipo != TIPO }.forEach { saida.write(png, it.de, it.ate - it.de) }
        return saida.toByteArray()
    }

    fun lerDoPng(png: ByteArray): Desenho? =
        blocos(png).firstOrNull { it.tipo == TIPO }?.let { ler(String(png, it.de + 8, it.ate - it.de - 12)) }

    // ---------- Geometria dos traços ----------

    /** Largura de cada pincel conforme a pressão [p] e a direção do traço ([ang], em radianos). */
    fun larguraDe(f: String, e: Float, p: Float, ang: Double): Float = when (f) {
        "lapis" -> e * 0.55f * (0.6f + 0.8f * p)
        "caneta" -> e * (0.85f + 0.3f * p)
        // O aparo é inclinado a 45 graus: o traço engrossa e afina com a direção.
        "tinteiro" -> e * (0.35 + 1.1 * abs(sin(ang - PI / 4))).toFloat() * (0.5f + p)
        "pincel" -> e * 2.2f * (0.2f + 1.6f * p)
        "aquarela" -> e * 4 * (0.7f + 0.6f * p)
        "canetao" -> e * 2.6f
        "marca_texto" -> e * 4
        "giz" -> e * 2.4f * (0.7f + 0.6f * p)
        "borracha" -> e * 3
        else -> e
    }

    /** x, y e largura, seguidos: sem criar um objeto por ponto, para o traço acompanhar o dedo. */
    class Traco(inicial: Int = 256) {
        var v = FloatArray(inicial * 3)
            private set
        var n = 0
            private set

        fun por(x: Float, y: Float, l: Float) {
            if ((n + 1) * 3 > v.size) v = v.copyOf(v.size * 2)
            v[n * 3] = x
            v[n * 3 + 1] = y
            v[n * 3 + 2] = l
            n++
        }

        fun cortar(ate: Int) {
            n = min(n, ate)
        }
        fun x(i: Int) = v[i * 3]
        fun y(i: Int) = v[i * 3 + 1]
        fun l(i: Int) = v[i * 3 + 2]
        fun mudarLargura(i: Int, l: Float) {
            v[i * 3 + 2] = l
        }
    }

    /** Curva suave que passa entre os pontos, com a largura em cada passo. */
    fun tracar(item: ItemDesenho, f: String = item.f): Traco {
        val c = Curva(f, item.e)
        c.seguir(item.p, item.p.size / 3, fechar = true)
        if (f == "pincel" && c.traco.n > 2) afinar(c.traco, item.e * 5)
        return c.traco
    }

    /** Desenha a curva aos poucos: os pontos já firmes não são calculados outra vez a cada movimento. */
    class Curva(private val f: String, private val e: Float) {
        val traco = Traco()
        private var feitos = 0
        private var firmes = 0
        private var l = 0f

        fun seguir(p: FloatArray, n: Int, fechar: Boolean) {
            if (n == 0) return
            traco.cortar(firmes)
            fun x(i: Int) = p[i * 3]
            fun y(i: Int) = p[i * 3 + 1]
            if (feitos == 0) {
                val ang = if (n > 1) atan2((y(1) - y(0)).toDouble(), (x(1) - x(0)).toDouble()) else 0.0
                l = larguraDe(f, e, p[2], ang)
                traco.por(x(0), y(0), l)
                if (n == 1) return
                feitos = 1
                firmes = 1
            }
            for (i in feitos until n) {
                val ultimo = i == n - 1
                val j = maxOf(0, i - 2)
                val ax = if (i == 1) x(0) else (x(i - 1) + x(j)) / 2
                val ay = if (i == 1) y(0) else (y(i - 1) + y(j)) / 2
                val bx = if (ultimo) x(i) else (x(i) + x(i - 1)) / 2
                val by = if (ultimo) y(i) else (y(i) + y(i - 1)) / 2
                val dist = hypot(bx - ax, by - ay)
                var alvo = l
                if (dist >= 0.05f) {
                    alvo = larguraDe(f, e, p[i * 3 + 2], atan2((by - ay).toDouble(), (bx - ax).toDouble()))
                    val passos = ceil(dist / 2).toInt().coerceIn(1, 24)
                    for (k in 1..passos) {
                        val u = k.toFloat() / passos
                        val v = 1 - u
                        traco.por(v * v * ax + 2 * v * u * x(i - 1) + u * u * bx, v * v * ay + 2 * v * u * y(i - 1) + u * u * by, l + (alvo - l) * u)
                    }
                }
                // O último pedaço muda quando chegar o ponto seguinte.
                if (!ultimo || fechar) {
                    l = alvo
                    feitos = i + 1
                    firmes = traco.n
                }
            }
        }
    }

    /** O pincel entra e sai fino. */
    private fun afinar(t: Traco, alcance: Float) {
        for (volta in listOf(false, true)) {
            var d = 0f
            for (k in 0 until t.n) {
                if (d >= alcance) break
                val i = if (volta) t.n - 1 - k else k
                if (k > 0) {
                    val a = if (volta) i + 1 else i - 1
                    d += hypot(t.x(i) - t.x(a), t.y(i) - t.y(a))
                }
                t.mudarLargura(i, t.l(i) * (0.25f + 0.75f * min(1f, d / alcance)))
            }
        }
    }

    /** Sorteio sempre igual: o mesmo spray sai igual no PC e no celular. */
    class Sorteio(semente: Long) {
        private var s = (semente and 0xffffffffL).toInt().let { if (it == 0) 1 else it }
        fun proximo(): Double {
            s = s * 1103515245 + 12345
            return ((s ushr 8) and 0xffff) / 65536.0
        }
    }

    /** Pontos de tinta do spray: x, y e raio. */
    fun gotas(item: ItemDesenho): Traco {
        val r = Sorteio((abs(item.p[0].toDouble()) * 10).roundToLong() * 31 + (abs(item.p[1].toDouble()) * 10).roundToLong())
        val raio = item.e * 3.0
        val pts = tracar(item, "caneta")
        val out = Traco()
        var resto = 0.0
        for (i in 0 until pts.n) {
            resto += if (i == 0) 12.0 else hypot((pts.x(i) - pts.x(i - 1)).toDouble(), (pts.y(i) - pts.y(i - 1)).toDouble()) * 1.5
            while (resto >= 1 && out.n < 30_000) {
                val a = r.proximo() * PI * 2
                val d = raio * sqrt(r.proximo()) * (0.35 + 0.65 * r.proximo())
                out.por((pts.x(i) + cos(a) * d).toFloat(), (pts.y(i) + sin(a) * d).toFloat(), (0.4 + r.proximo() * (0.5 + item.e * 0.05)).toFloat())
                resto--
            }
        }
        return out
    }

    /** Linha quase a direito fica a direito (de 45 em 45 graus, com 4 graus de folga). */
    fun endireitar(x0: Float, y0: Float, x1: Float, y1: Float): Pair<Float, Float> {
        val ang = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble()))
        val certo = (ang / 45).roundToInt() * 45.0
        if (abs(ang - certo) > 4) return x1 to y1
        val d = hypot(x1 - x0, y1 - y0)
        return (x0 + cos(Math.toRadians(certo)) * d).toFloat() to (y0 + sin(Math.toRadians(certo)) * d).toFloat()
    }
}
