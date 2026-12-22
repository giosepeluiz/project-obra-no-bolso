package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.Resposta
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** As mesmas situações dos testes do PC (`core/src/rules/building.rs`). */
class BuildingRulesTest {
    private val agora = "2026-12-22T10:00:00Z"

    private fun obra(id: String, nome: String, predioId: String? = null) = ObraEntity(
        id = id, nome = nome, fo = "", cliente = "", telefone = "", contato = "", material = "", espessura = "", morada = "",
        dataVisita = "", tecnico = "", pormenores = "", tipo = if (predioId == null) "predio" else "obra", estado = "em_obra",
        localizacaoLink = null, localizacaoLat = null, localizacaoLon = null, localizacaoAviso = null, conferenciaRegua = null,
        conferenciaCentros = null, conferenciaRtForra = null, conferenciaEquipamentos = null, conferenciaAcesso = null,
        conferenciaSolicitar = null, predioModoEquipamentos = "apartamento", editadaAposConclusaoEm = null, concluidaEm = null,
        criadoEm = agora, atualizadoEm = agora, versao = 1, excluidoEm = null, predioId = predioId,
    )

    private fun equip(id: String, obraId: String, modelo: String, substitui: String? = null, excluido: String? = null) = EquipamentoEntity(
        id, obraId, null, "lava-loica", "Lava-loiça", "Teka", modelo, "", "cliente", "48.0", "", agora, agora, 1, excluido, substituiId = substitui,
    )

    private val predio = obra("p", "SOL").copy(
        material = "Dekton", localizacaoLink = "https://x", localizacaoLat = 38.0,
        itensJson = """{"answers":{"rodatampos":{"has":true,"side":null,"level":null,"notes":""}}}""",
    )
    private val doPredio = listOf(equip("cuba", "p", "C1"), equip("placa", "p", "P1"))

    @Test
    fun apartamentoSemNadaProprioEIgualAoPredio() {
        val a = obra("a", "1A", "p")
        assertEquals(listOf("cuba", "placa"), RegrasPredio.equipamentosDoApartamento(a, emptyList(), doPredio).map { it.id })
        val ef = RegrasPredio.obraEfetiva(a, predio)
        assertEquals("Dekton", ef.material)
        assertEquals("1A", ef.nome)
        assertEquals("https://x", ef.localizacaoLink)
        assertEquals(true, ItensObra(ef.itensJson).resposta("rodatampos").tem)
        assertEquals("", a.material)
    }

    @Test
    fun diferenteSemEleESoAqui() {
        val a = obra("a", "1A", "p").copy(material = "Quartzo", equipamentosOcultosJson = """["placa"]""", itensJson = """{"answers":{"rodatampos":{"has":false}}}""")
        val meus = listOf(equip("x", "a", "C9", substitui = "cuba"), equip("y", "a", "T9"))
        assertEquals(listOf("x", "y"), RegrasPredio.equipamentosDoApartamento(a, meus, doPredio).map { it.id })
        assertEquals("Quartzo", RegrasPredio.obraEfetiva(a, predio).material)
        assertEquals(false, ItensObra(RegrasPredio.obraEfetiva(a, predio).itensJson).resposta("rodatampos").tem)
        // Apagado o próprio, volta o do prédio.
        assertEquals(listOf("cuba"), RegrasPredio.equipamentosDoApartamento(a, listOf(equip("x", "a", "C9", "cuba", agora)), doPredio).map { it.id })
        // Lista de ocultos estragada não derruba a tela nem esconde nada.
        assertEquals(2, RegrasPredio.equipamentosDoApartamento(a.copy(equipamentosOcultosJson = "{x"), emptyList(), doPredio).size)
    }

    @Test
    fun igualAoPredioDeixaDeSerProprio() {
        assertEquals("", RegrasPredio.valorProprio(" Dekton ", "Dekton"))
        assertEquals("Quartzo", RegrasPredio.valorProprio("Quartzo ", "Dekton"))
        val sim = Resposta(tem = true)
        assertEquals(Resposta(), RegrasPredio.respostaPropria(sim, sim))
        assertEquals(Resposta(), RegrasPredio.respostaPropria(Resposta(tem = false), Resposta()))
        assertEquals(false, RegrasPredio.respostaPropria(Resposta(tem = false), sim).tem)
        assertEquals("left", RegrasPredio.respostaPropria(sim.copy(lado = "left"), sim).lado)
        val json = ItensObra("""{"answers":{"rodatampos":{"has":false}}}""").responder("rodatampos", Resposta())
        assertFalse(ItensObra(json).respondido("rodatampos"))
    }

    @Test
    fun listasEOrdemNatural() {
        val orfao = obra("o", "3A", "sumiu")
        val todas = listOf(predio, obra("a", "10A", "p"), obra("b", "2A", "p"), orfao, obra("c", "9A", "p").copy(excluidoEm = agora))
        assertEquals(listOf("p", "o"), RegrasPredio.obrasSoltas(todas).map { it.id })
        assertEquals(listOf("2A", "10A"), RegrasPredio.apartamentosDe(todas, "p").map { it.nome })
        assertEquals(
            listOf("R/C DTO", "2º ESQ", "2º DTO", "10º ESQ"),
            listOf("2º DTO", "10º ESQ", "R/C DTO", "2º ESQ").sortedWith(RegrasPredio.ORDEM),
        )
    }

    @Test
    fun ordemCrescenteEscritaDeQualquerJeito() {
        listOf(
            listOf("CAVE 2", "-1 ESQ", "R/C ESQ", "rc dto", "1 ESQ", "1º FRT-ESQ", "1º Frente", "1º DTO", "Apto 2 Esquerdo", "2.º Dto", "3ESQ", "10 ESQ", "11º DTO"),
            listOf("1A", "1 B", "2º A", "2B", "10A", "10-B"),
            listOf("101", "102", "Apto 201", "1001"),
            listOf("1º ESQ", "BLOCO 2 1A", "BLOCO 10 1A", "BLOCO A 2º DTO", "Bl. A - 10 ESQ", "BLOCO B 1º ESQ", "BLOCO B-2 ESQ"),
            listOf("1º ESQ", "9º DTO", "LOJA 1", "LOJA 2", "LOJA 10", "PORTARIA"),
        ).forEach { certa ->
            assertEquals(certa, certa.reversed().sortedWith(RegrasPredio.ORDEM))
            val (pares, impares) = certa.withIndex().partition { it.index % 2 == 0 }
            assertEquals(certa, (impares + pares).map { it.value }.sortedWith(RegrasPredio.ORDEM))
        }
    }

    @Test
    fun outrasOrdensDosApartamentos() {
        val l = listOf(
            obra("c", "2º ESQ", "p").copy(estado = "concluida"), obra("a", "1º ESQ", "p"), obra("d", "2º DTO", "p"), obra("b", "1º DTO", "p"),
        )
        val medidos = mapOf("a" to "2026-12-22T15:00:00Z", "c" to "2026-12-22T09:00:00.500Z", "d" to "lixo")
        fun ids(ordem: String) = RegrasPredio.ordenar(l, ordem, medidos).joinToString("") { it.id }
        assertEquals("abcd", ids("asc"))
        assertEquals("dcba", ids("desc"))
        assertEquals("cabd", ids("measured"))
        assertEquals("abdc", ids("pending"))
        assertEquals("abcd", ids("<x>"))
        // Sem foto, vídeo nem desenho, vale a conclusão.
        assertEquals("cabd", RegrasPredio.ordenar(l.map { if (it.id == "c") it.copy(concluidaEm = "2026-12-20T09:00:00Z") else it }, "measured").joinToString("") { it.id })
    }

    @Test
    fun nomesErradosRecusamOPedidoInteiro() {
        fun motivo(pedidos: List<String>, existentes: List<String> = emptyList()) =
            assertThrows(ErroPredio::class.java) { RegrasPredio.validarNomes(pedidos, existentes) }.motivo
        assertEquals(ErroPredio.Motivo.SEM_NOME, motivo(listOf(" ", "")))
        assertEquals(ErroPredio.Motivo.REPETIDO, motivo(listOf("2A", " 1a "), listOf("1A")))
        assertEquals(ErroPredio.Motivo.REPETIDO, motivo(listOf("2A", "2a")))
        assertEquals(ErroPredio.Motivo.NOME_LONGO, motivo(listOf("x".repeat(61))))
        assertEquals(ErroPredio.Motivo.DEMAIS, motivo((1..201).map { "$it" }))
        assertEquals(listOf("1º ESQ"), RegrasPredio.validarNomes(listOf("  1º   ESQ "), emptyList()))
        assertEquals(listOf("1º ESQ", "1º DTO", "2A"), RegrasPredio.separarNomes(" 1º  ESQ, 1º DTO;\n\n2A ,"))
        assertEquals(listOf("R/C ESQ", "R/C DTO", "1º ESQ", "1º DTO"), RegrasPredio.gerarNomes(0, 1, "esq dto"))
        assertTrue(RegrasPredio.gerarNomes(5, 1, "A").isEmpty() && RegrasPredio.gerarNomes(1, 999, "A").isEmpty() && RegrasPredio.gerarNomes(null, 1, "").isEmpty())
    }

    @Test
    fun jsonDoDriveLevaOVinculoEAsExclusoes() {
        val a = obra("a", "1A", "p").copy(equipamentosOcultosJson = """["placa"]""")
        val json = JSONObject(SincronizadorDrive.montarObraJson(a, "pasta", emptyList(), emptyList(), emptyList(), listOf(equip("x", "a", "C9", "cuba"), equip("z", "a", "C8", "cuba", agora)), emptyList()))
        assertEquals("p", json.getString("buildingId"))
        assertEquals("placa", json.getJSONArray("hiddenAppliances").getString(0))
        // A data da medição vai no ficheiro só quando existe.
        assertFalse(json.has("measuredAt"))
        val medida = a.copy(medidaEm = "2026-12-22T09:00:00Z")
        assertEquals("2026-12-22T09:00:00Z", JSONObject(SincronizadorDrive.montarObraJson(medida, "pasta", emptyList(), emptyList(), emptyList(), emptyList(), emptyList())).getString("measuredAt"))
        assertEquals("cuba", json.getJSONArray("appliances").getJSONObject(0).getString("replacesApplianceId"))
        assertFalse(json.getJSONArray("appliances").getJSONObject(0).has("deletedAt"))
        assertEquals(agora, json.getJSONArray("appliances").getJSONObject(1).getString("deletedAt"))
        assertFalse(JSONObject(SincronizadorDrive.montarObraJson(predio, "pasta", emptyList(), emptyList(), emptyList(), emptyList(), emptyList())).has("buildingId"))
    }
}
