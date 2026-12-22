package de.arqueirover.obranobolso.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Desenho e texto formatado: os mesmos casos do PC (`notes.test.tsx`). */
class NotasTest {
    private val png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
    private val desenho = Desenho(
        400f, 300f, "pautada",
        itens = listOf(
            ItemDesenho("pincel", "#B5594C", 6f, floatArrayOf(10f, 10f, 0.5f, 50f, 40f, 0.8f, 90f, 20f, 0.2f)),
            ItemDesenho("texto", "#15191E", 4f, floatArrayOf(20f, 60f, 0.5f), "Ação ≠ 45°"),
        ),
    )

    @Test
    fun desenhoViajaDentroDoPngSemEstragarAImagem() {
        val cheio = RegrasDesenho.guardarNoPng(png, RegrasDesenho.escrever(desenho))
        val lido = RegrasDesenho.lerDoPng(cheio)!!
        assertEquals("Ação ≠ 45°", lido.itens[1].t)
        assertEquals("pautada", lido.folha)
        assertArrayEquals(desenho.itens[0].p, lido.itens[0].p, 0.001f)
        val outro = RegrasDesenho.guardarNoPng(cheio, RegrasDesenho.escrever(desenho.com(itens = emptyList())))
        assertTrue(RegrasDesenho.lerDoPng(outro)!!.vazio)
        assertTrue(outro.size < cheio.size)
    }

    @Test
    fun pngAntigoCortadoOuComLixoNaoDerruba() {
        assertNull(RegrasDesenho.lerDoPng(png))
        val cheio = RegrasDesenho.guardarNoPng(png, RegrasDesenho.escrever(desenho))
        assertNull(RegrasDesenho.lerDoPng(cheio.copyOf(90)))
        assertNull(RegrasDesenho.ler("{lixo"))
        assertNull(RegrasDesenho.ler("""{"v":2,"itens":[]}"""))
        assertArrayEquals(byteArrayOf(1, 2), RegrasDesenho.guardarNoPng(byteArrayOf(1, 2), "{}"))
        val d = RegrasDesenho.ler("""{"v":1,"w":1e99,"h":-5,"folha":"x","base":"<script>","itens":[{"f":"bomba","c":"red","e":9999,"p":[1,2,9,4]},{"p":"x"},null]}""")!!
        assertEquals(8000f, d.w); assertEquals(50f, d.h); assertEquals("branca", d.folha); assertNull(d.base)
        assertEquals(1, d.itens.size)
        assertEquals("caneta", d.itens[0].f); assertEquals("#15191E", d.itens[0].c); assertEquals(200f, d.itens[0].e)
        assertArrayEquals(floatArrayOf(1f, 2f, 1f), d.itens[0].p, 0f)
    }

    @Test
    fun curvaAosPoucosDaOMesmoQueDeUmaVez() {
        val p = FloatArray(90) { k -> val i = k / 3; when (k % 3) { 0 -> i * 9f; 1 -> 40 + 20 * kotlin.math.sin(i / 3f); else -> 0.3f + i / 60f } }
        for (f in listOf("tinteiro", "caneta", "giz")) {
            val inteira = RegrasDesenho.tracar(ItemDesenho(f, "#000000", 5f, p))
            val aos = RegrasDesenho.Curva(f, 5f)
            for (n in 1..30) aos.seguir(p, n, fechar = false)
            assertEquals(inteira.n, aos.traco.n)
            assertArrayEquals(inteira.v.copyOf(inteira.n * 3), aos.traco.v.copyOf(inteira.n * 3), if (f == "tinteiro") 0.8f else 0.01f)
        }
        val spray = ItemDesenho("spray", "#000000", 6f, floatArrayOf(5f, 5f, 0.5f, 60f, 5f, 0.5f))
        assertArrayEquals(RegrasDesenho.gotas(spray).v, RegrasDesenho.gotas(spray).v, 0f)
    }

    @Test
    fun linhaQuaseADireitoFicaADireito() {
        assertEquals(0f, RegrasDesenho.endireitar(0f, 0f, 100f, 5f).second, 0.01f)
        assertEquals(30f, RegrasDesenho.endireitar(0f, 0f, 100f, 30f).second, 0.01f)
    }

    @Test
    fun textoFormatadoVaiEVolta() {
        val bruto = "⟦T⟧Bancada\nPedra ⟦n;c:#B5594C|frágil⟧ 😀\n- escada"
        assertEquals(bruto, TextoRico.escrever(TextoRico.ler(bruto)))
        assertEquals("Bancada\n\nPedra frágil 😀\n- escada", TextoRico.semFormato(bruto))
        // Lixo e marcas inválidas viram texto simples.
        assertEquals("abc", TextoRico.semFormato("⟦x;c:red|abc"))
        assertEquals("sem nada", TextoRico.semFormato("sem nada"))
        assertEquals("a|b", TextoRico.ler("a|b").t)
    }

    @Test
    fun enterContinuaESaiDaLista() {
        fun enter(s: String) = TextoRico.ler(s).let { TextoRico.quebrar(it, it.t.length, it.t.length).first.t }
        assertEquals("- a\n- ", enter("- a"))
        assertEquals("9) a\n10) ", enter("9) a"))
        assertEquals("a. x\nb. ", enter("a. x"))
        assertEquals("- a\n", enter("- a\n- "))
        val titulo = TextoRico.ler("⟦T⟧Nome")
        assertEquals(listOf("T", ""), TextoRico.quebrar(titulo, 4, 4).first.l)
        val (d, i, f) = TextoRico.alternarLista(TextoRico.ler("um\ndois"), 0, 7, true)
        assertEquals("1. um\n2. dois", d.t)
        assertEquals("um\ndois", TextoRico.alternarLista(d, i, f, true).first.t)
    }

    @Test
    fun percebeOQueOTecladoMudou() {
        assertEquals(Triple(1, 1, "a"), TextoRico.digitado("aa", "aaa", 2))
        assertEquals(Triple(2, 3, ""), TextoRico.digitado("abc", "ab", 2))
        assertEquals(Triple(0, 3, "Olá"), TextoRico.digitado("oal", "Olá", 3))
        assertEquals(Triple(3, 3, "x"), TextoRico.digitado("abc", "abcx", 4))
        assertEquals(Triple(0, 3, ""), TextoRico.digitado("abc", "", 0))
        assertEquals(5000, TextoRico.substituir(TextoRico.ler("a".repeat(4999)), 4999, 4999, "bbbb").t.length)
    }
}
