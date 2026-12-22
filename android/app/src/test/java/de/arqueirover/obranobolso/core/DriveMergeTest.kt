package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.ObraEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveMergeTest {
    private val t = "2026-12-01T10:00:00Z"

    private fun obra(telefone: String, material: String, em: String = t, base: String = "{}") = ObraEntity(
        id = "o", nome = "FO 1", fo = "1", cliente = "C", telefone = telefone, contato = "", material = material, espessura = "2",
        morada = "", dataVisita = "", tecnico = "", pormenores = "", tipo = "obra", estado = "em_obra", localizacaoLink = null,
        localizacaoLat = null, localizacaoLon = null, localizacaoAviso = null, conferenciaRegua = null, conferenciaCentros = null,
        conferenciaRtForra = null, conferenciaEquipamentos = null, conferenciaAcesso = null, conferenciaSolicitar = null,
        predioModoEquipamentos = "predio", editadaAposConclusaoEm = null, concluidaEm = null, criadoEm = t, atualizadoEm = em,
        versao = 2, excluidoEm = null, cicloEm = t, baseDriveJson = base,
    )

    private fun drive(telefone: String, material: String, em: String = t) =
        JuncaoDrive.detalhesParaEnviar(obra(telefone, material, em))

    @Test
    fun cadaAparelhoMudaUmCampoEOsDoisFicam() {
        val base = drive("1", "Granito").toString()
        for (maisNovo in listOf(true, false)) {
            val m = JuncaoDrive.juntarCampos(obra("2", "Granito", base = base), drive("1", "Dekton"), maisNovo, false)
            assertEquals("2" to "Dekton", m.telefone to m.material)
        }
    }

    @Test
    fun mesmoCampoNosDoisValeOMaisRecente() {
        val base = drive("1", "Granito").toString()
        fun junta(emLocal: String, emRemoto: String) =
            JuncaoDrive.juntarCampos(obra("cel", "Granito", emLocal, base), drive("pc", "Granito", emRemoto), true, false).telefone
        assertEquals("pc", junta("2026-12-02T10:00:00Z", "2026-12-03T10:00:00Z"))
        assertEquals("cel", junta("2026-12-03T10:00:00Z", "2026-12-02T10:00:00Z"))
    }

    @Test
    fun campoApagadoDeProposito() {
        val base = drive("1", "Granito").toString()
        assertEquals("", JuncaoDrive.juntarCampos(obra("1", "Granito", base = base), drive("", "Granito"), true, false).telefone)
        // Sem base (obra vinda da 0.20), um vazio do Drive não apaga o que há aqui.
        assertEquals("1", JuncaoDrive.juntarCampos(obra("1", "Granito"), drive("", "Granito"), true, false).telefone)
    }

    @Test
    fun campoSemMudancaVaiComAVersaoQueTinha() {
        val base = drive("1", "Granito")
        val envio = JuncaoDrive.detalhesParaEnviar(obra("2", "Granito", "2026-12-05T10:00:00Z", base.toString()))
        assertEquals(t, envio.getJSONObject("material").getString("updatedAt"))
        assertEquals("2026-12-05T10:00:00Z", envio.getJSONObject("phone").getString("updatedAt"))
        assertTrue(envio.getJSONObject("phone").getLong("version") > base.getJSONObject("phone").getLong("version"))
    }

    @Test
    fun respostasItemAItem() {
        fun r(resp: String, horas: String) = """{"answers":{$resp},"history":[],"answeredAt":{$horas}}"""
        val sim = """{"has":true,"side":null,"level":null,"notes":""}"""
        val local = r(""""rasgos":$sim""", """"rasgos":"2026-12-02T10:00:00Z","carro":"2026-12-02T10:00:00Z"""")
        val remoto = r(""""carro":$sim,"grua":$sim""", """"carro":"2026-12-01T10:00:00Z","grua":"2026-12-01T10:00:00Z"""")
        for (maisNovo in listOf(true, false)) {
            assertEquals(setOf("rasgos", "grua"), ItensObra(JuncaoDrive.juntarItens(local, remoto, maisNovo)).respondidos().toSet())
        }
    }

    @Test
    fun estadoSoAndaParaAFrente() {
        assertEquals("concluida", JuncaoDrive.estado("em_obra", "concluida"))
        assertEquals("concluida", JuncaoDrive.estado("concluida", "em_obra"))
        assertTrue(JuncaoDrive.iguais(JSONObject("""{"a":1,"b":[true]}"""), JSONObject("""{"b":[true],"a":1}""")))
        assertFalse(JuncaoDrive.iguais(JSONObject("""{"a":1}"""), JSONObject("""{"a":2}""")))
    }

    @Test
    fun textoComoOGit() {
        fun j(b: String, v: String, o: String) = JuncaoDrive.juntarTexto(b, v, o)
        assertEquals("b", j("a", "a", "b"))
        assertEquals("b", j("a", "b", "a"))
        assertEquals("a\nb\nc", j("a", "a\nb", "a\nc"))
        assertEquals("a\nb\nc", j("a", "a\nb", "a\nb\nc"))
        assertEquals("a\nb\nc", j("a\nx", "a\nb", "a\nx\nc"))
        assertEquals("um\ndois", j("", "um", "dois"))
    }

    private fun placa(modelo: String, medida: String, inst: String = "", obs: String = "") = EquipamentoEntity(
        id = "e", obraId = "o", apartamentoId = null, categoriaId = "placa", rotulo = "Placa", marca = "Teka", modelo = modelo, referencia = "",
        origem = "cliente", medidaCorteCm = medida, observacao = obs, criadoEm = t, atualizadoEm = t, versao = 2, excluidoEm = null, instalacao = inst,
    )

    @Test
    fun equipamentoMudadoNosDois() {
        val base = JuncaoDrive.baseDoEquipamento(placa("A", "56 x 49"))
        // Um troca o modelo, o outro a instalação: ficam as duas coisas, seja quem for o mais novo.
        val a = placa("B", "86 x 49")
        val b = placa("A", "56 x 49", "À face", "tem gaveta")
        for ((v, o) in listOf(a to b, b to a)) {
            val m = JuncaoDrive.juntarEquipamento(base, v, o)
            assertEquals(listOf("B", "86 x 49", "À face", "tem gaveta"), listOf(m.modelo, m.medidaCorteCm, m.instalacao, m.observacao))
        }
        // Os dois trocam o modelo: nunca mistura a medida, e o outro fica escrito.
        val m = JuncaoDrive.juntarEquipamento(base, a, placa("C", "60 x 51"))
        assertEquals(listOf("B", "86 x 49", "≠ Teka C 60 x 51"), listOf(m.modelo, m.medidaCorteCm, m.observacao))
    }

    @Test
    fun oValorQuePerdeFicaNoHistorico() {
        val base = drive("1", "Granito").toString()
        val remoto = drive("pc", "Granito", "2026-12-03T10:00:00Z")
        assertEquals("pc", JuncaoDrive.juntarCampos(obra("cel", "Granito", "2026-12-02T10:00:00Z", base), remoto, true, false).telefone)
        val h = remoto.getJSONObject("phone").getJSONArray("history").getJSONObject(0)
        assertEquals("cel" to "conflict", h.getString("value") to h.getString("reason"))
    }

    @Test
    fun formularioAbertoNaoDesfazOQueChegou() {
        val aberta = obra("1", "Granito")
        val atual = aberta.copy(material = "Dekton", conferenciaJson = "{\"x\":1}", versao = 7)
        val m = JuncaoDrive.sobreAtual(aberta, aberta.copy(telefone = "2", atualizadoEm = "2026-12-04T10:00:00Z"), atual)
        assertEquals(listOf("2", "Dekton", "{\"x\":1}", 8L), listOf(m.telefone, m.material, m.conferenciaJson, m.versao))
    }
}
