package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.DocumentoEntity
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.VideoAcessoEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Envio da obra pelo WhatsApp e leitura da etiqueta: os mesmos casos do PC. */
class EnvioEtiquetaTest {
    private val rotulos = RotulosEnvio("FO", "Item", "corte", mapOf("desenho" to "Desenho técnico", "equipamentos" to "Equipamentos", "fotos" to "Fotos da obra", "acesso" to "Acesso à obra"))
    private val obra = ObraEntity(
        id = "o1", nome = "FO 1005 – ANA / RUI", fo = "1005", cliente = "Ana", telefone = "", contato = "", material = "", espessura = "",
        morada = "Rua A, 1", dataVisita = "", tecnico = "", pormenores = "", tipo = "obra", estado = "em_obra",
        localizacaoLink = "https://maps.google.com/?q=1,2", localizacaoLat = null, localizacaoLon = null, localizacaoAviso = null,
        conferenciaRegua = null, conferenciaCentros = null, conferenciaRtForra = null, conferenciaEquipamentos = null,
        conferenciaAcesso = null, conferenciaSolicitar = null, predioModoEquipamentos = "predio", editadaAposConclusaoEm = null,
        concluidaEm = null, criadoEm = "", atualizadoEm = "", versao = 1, excluidoEm = null, donoDaObra = "Rui",
    )

    private fun foto(id: String, contexto: String, eq: String? = null) =
        FotoEntity(id, obra.id, null, contexto, "/x/$id.jpg", null, "jpg", "", "", 1, null, "CONFIRMADO", "2026-12-22T10:00:00Z", "", null, equipamentoId = eq)
    private fun equip(id: String, rotulo: String, marca: String = "", modelo: String = "", medida: String = "") =
        EquipamentoEntity(id, obra.id, null, "placa", rotulo, marca, modelo, "", "cliente", medida, "", "", "", 1, null)
    private fun nota(id: String, texto: String, origem: String = "obra", png: String? = null) =
        NotaEntity(id, obra.id, if (png == null) "nota" else "desenho", origem, texto, png, false, "[]", "2026-12-22T10:00:00Z", "", 1, null)

    @Test
    fun separa_os_quatro_passos_e_escreve_as_mensagens() {
        val eq = listOf(equip("e1", "", "Teka", "IZC 64", "56 x 49"), equip("e2", "Pia"))
        val dados = DadosEnvio(
            obra,
            listOf(foto("a", "obra"), foto("b", "obra", "e1"), foto("c", "desenho_tecnico"), foto("d", "acesso_obra"), foto("e", "nota")),
            listOf(VideoAcessoEntity("v", obra.id, "/x/v.mp4", "", 1, true, true, "CONFIRMADO", "2026-12-22T10:00:00Z", "", null)),
            listOf(nota("n1", "⟦T⟧Portão azul", "acesso_obra"), nota("n2", "", png = "/x/n.png"), nota("n3", "só da obra")),
            eq,
            listOf(DocumentoEntity("p", obra.id, "/x/p.pdf", "", 1, "", equipamentoId = "e2"), DocumentoEntity("q", obra.id, "/x/q.pdf", "", 1, "", tipo = "project", nomeOriginal = "Projeto: cozinha.pdf")),
        )
        val (d, e, f, a) = EnvioObra.passos(dados, obra, eq, emptyList(), rotulos)
        assertEquals("FO 1005 – ANA / RUI", d.texto)
        assertEquals("EQUIPAMENTOS:\nItem 1: Teka IZC 64 (corte 56 x 49 cm)\nItem 2: Pia", e.texto)
        assertEquals("FOTOS DA OBRA", f.texto)
        assertEquals("ACESSO À OBRA:\nRua A, 1\nhttps://maps.google.com/?q=1,2\n" + TextoRico.semFormato("⟦T⟧Portão azul").trim(), a.texto)
        assertEquals(listOf(1, 2, 4, 2), listOf(d, e, f, a).map { it.arquivos.size })
        val nomes = listOf(d, e, f, a).flatMap { it.arquivos }.map { it.nome }
        assertEquals("nomes repetidos: $nomes", nomes.size, nomes.toSet().size)
        assertFalse(nomes.any { ':' in it || '/' in it })
    }

    @Test
    fun obra_vazia_predio_e_partes() {
        val vazia = obra.copy(morada = "", localizacaoLink = null)
        val nada = DadosEnvio(vazia, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(listOf(false, false, false, false), EnvioObra.passos(nada, vazia, emptyList(), emptyList(), rotulos).map { it.existe })

        val apto = obra.copy(id = "apto", nome = "1º Esq", predioId = obra.id)
        val doApto = DadosEnvio(apto, (1..61).map { foto("f$it", "obra") }, emptyList(), emptyList(), listOf(equip("x", "Placa")), emptyList())
        val doPredio = EnvioObra.passos(nada, vazia, emptyList(), listOf(doApto), rotulos)
        assertEquals("EQUIPAMENTOS:\n1º ESQ\nItem 1: Placa", doPredio[1].texto)
        assertEquals(3, doPredio[2].partes)
        assertEquals(listOf(30, 30, 1), (0..2).map { doPredio[2].parte(it).size })
        assertEquals("FO 1005 – ANA / RUI – 1º ESQ", EnvioObra.passos(doApto, apto, emptyList(), emptyList(), rotulos)[0].texto)
    }

    @Test
    fun etiqueta_so_preenche_sozinha_quando_nao_ha_duvida() {
        fun i(marca: String, modelo: String, referencia: String = "") = ItemCatalogo(marca, modelo, referencia = referencia)
        val e = Etiqueta(listOf(i("Bosch", "PXE651FC1E"), i("Teka", "IZC 64"), i("Teka", "IZC 64630 MST", "112510019"), i("Franke", "Maris"), i("Smeg", "S60"), i("Fagor", "AB1234"), i("Edesa", "AB1234")))
        assertEquals("PXE651FC1E", e.achar("BOSCH\nE-Nr. PXE651FC1E/01 FD 9812")?.modelo)
        assertEquals("PXE651FC1E", e.achar("E-Nr PXE65IFC1E")?.modelo)
        assertEquals("IZC 64630 MST", e.achar("TEKA\nMod: IZC 64630 MST 7400 W")?.modelo)
        assertEquals("IZC 64630 MST", e.achar("Code 112510019")?.modelo)
        assertEquals("Maris", e.achar("Franke\nMaris")?.modelo)
        for (nada in listOf("a serra do maris azul", "S60 220V", "XPXE651FC1E9", "PXE651\nFC1E", "AB1234", "", "220-240V 50Hz")) assertNull(nada, e.achar(nada))
        assertEquals("Edesa", e.achar("EDESA AB1234")?.marca)
    }

    @Test
    fun toque_escolhe_a_palavra_certa() {
        val p = listOf(PalavraLida("A", 0.1f, 0.1f, 0.2f, 0.05f), PalavraLida("B", 0.4f, 0.1f, 0.2f, 0.05f))
        assertEquals(1, Etiqueta.palavraEm(p, 0.5f, 0.12f, 0.03f))
        assertEquals(0, Etiqueta.palavraEm(p, 0.31f, 0.12f, 0.03f))
        assertEquals(-1, Etiqueta.palavraEm(p, 0.5f, 0.6f, 0.03f))
        assertEquals(1, Etiqueta.palavraEm(p, 0.5f, 0.6f, 1f))
    }

    @Test
    fun `ler planilhas e outra permissao, so de leitura e completa`() {
        val leitura = GoogleDriveAuth.escoposPlanilhas()
        assertTrue(leitura.all { it.endsWith(".readonly") })
        assertTrue(GoogleDriveAuth.escoposSolicitados().none { it in leitura || it.endsWith("/auth/drive") })
        assertTrue(GoogleDriveAuth.leituraAceita(leitura + "openid"))
        assertTrue(!GoogleDriveAuth.leituraAceita(leitura.take(1)))
    }
}
