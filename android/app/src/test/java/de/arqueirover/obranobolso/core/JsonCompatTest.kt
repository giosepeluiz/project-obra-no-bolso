package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.DocumentoEntity
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.Resposta
import de.arqueirover.obranobolso.data.VideoAcessoEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonCompatTest {
    private val chavesLegadasProibidas = listOf(
        "esquema",
        "dados",
        "estado",
        "fotos",
        "notas",
        "equipamentos",
        "conferencia",
        "localizacao",
        "criadoEm",
        "criadaEm",
        "atualizadoEm",
        "respostas",
        "tem",
        "lado",
        "nivel",
        "regua",
        "centros",
        "rtForra",
        "assinaturaCliente",
        "videosAcesso",
        "acessoNotaIds",
        "anexos",
    )

    @Test
    fun itensObra_serializaEmInglesEleLegadoPt() {
        val legadoPt = """
            {
              "respostas": {
                "doseador": { "tem": true, "lado": "esquerda", "nivel": "facil", "obs": "Perto da torneira" },
                "triturador": { "tem": true, "lado": "direita", "nivel": "dificil", "obs": "Espaco justo" }
              },
              "historico": [
                { "doseador": { "tem": true, "lado": "direita", "obs": "Antigo" } }
              ]
            }
        """.trimIndent()

        val lido = ItensObra(legadoPt)
        val rDoseador = lido.resposta("doseador")
        assertEquals(true, rDoseador.tem)
        assertEquals("left", rDoseador.lado)
        assertEquals("easy", rDoseador.nivel)
        assertEquals("Perto da torneira", rDoseador.obs)
        assertEquals("hard", lido.resposta("triturador").nivel)

        val atualizado = lido.responder(
            "filtro-agua",
            Resposta(tem = true, lado = "direita", nivel = "medio", obs = "Filtro sob cuba"),
        )
        assertFalse(atualizado.contains("\"respostas\":"))
        assertFalse(atualizado.contains("\"historico\":"))
        assertFalse(atualizado.contains("\"tem\":"))
        assertFalse(atualizado.contains("\"lado\":"))
        assertFalse(atualizado.contains("\"nivel\":"))

        val root = JSONObject(atualizado)
        val filtro = root.getJSONObject("answers").getJSONObject("filtro-agua")
        assertEquals(true, filtro.getBoolean("has"))
        assertEquals("right", filtro.getString("side"))
        assertEquals("medium", filtro.getString("level"))
        assertEquals("Filtro sob cuba", filtro.getString("notes"))
        assertTrue(root.getJSONArray("history").length() >= 1)
    }

    @Test
    fun legenda_serializaEmInglesEleLegadoPt() {
        val legado = """{"texto":"Corte 56x49","canto":"sd","fonte":"mono","negrito":false,"tamanho":2,"historico":[{"texto":"Antes"}]}"""
        val lida = Legenda.ler(legado)
        assertEquals("Corte 56x49", lida.texto)
        assertEquals("sd", lida.canto)
        assertEquals("mono", lida.fonte)
        assertEquals(false, lida.negrito)
        assertEquals(2, lida.tamanho)

        val novaJson = Legenda("Corte 56.2x49.2", "ie", "sans", true, 1).gravarSobre(legado)
        assertFalse(novaJson.contains("\"texto\":"))
        assertFalse(novaJson.contains("\"canto\":"))
        assertFalse(novaJson.contains("\"fonte\":"))
        assertFalse(novaJson.contains("\"negrito\":"))
        assertFalse(novaJson.contains("\"tamanho\":"))
        assertFalse(novaJson.contains("\"historico\":"))

        val o = JSONObject(novaJson)
        assertEquals("Corte 56.2x49.2", o.getString("text"))
        assertEquals("ie", o.getString("corner"))
        assertEquals("sans", o.getString("font"))
        assertEquals(true, o.getBoolean("bold"))
        assertEquals(1, o.getInt("size"))
        assertEquals(2, o.getJSONArray("history").length())
    }

    @Test
    fun catalogo_leJsonEmInglesELegadoPt() {
        val en = Catalogo.ler("""[{"brand":"Bosch","model":"PXE651FC1E"}]""")
        val pt = Catalogo.ler("""[{"marca":"Bosch","modelo":"PXE651FC1E"}]""")
        assertEquals(1, en.size)
        assertEquals(en, pt)

        val base = Catalogo.lerBase(
            """{"categories":{"hobs":{"Teka":[{"model":"IZ 6320","reference":"R1","cutout":"56x49","type":"superior","info":"Inducao"}]}}}""",
        )
        assertEquals(1, base.size)
        assertEquals("Teka", base[0].marca)
        assertEquals("IZ 6320", base[0].modelo)
        assertEquals("56x49", base[0].medida)
    }

    @Test
    fun montarObraJson_emiteApenasChavesEEnumsEmIngles() {
        val t = "2026-12-16T12:00:00Z"
        val obra = ObraEntity(
            id = "job-1",
            nome = "FO 100 - TESTE",
            fo = "100",
            cliente = "Cliente Teste",
            telefone = "910000000",
            contato = "Joao",
            material = "Granito",
            espessura = "2",
            morada = "Lisboa",
            dataVisita = "2026-12-20",
            tecnico = "Giosepe",
            pormenores = "Detalhe",
            tipo = "predio",
            estado = "em_obra",
            localizacaoLink = "https://coordenadas.arqueirover.de/?c=38.768120,-9.165940",
            localizacaoLat = 38.76812,
            localizacaoLon = -9.16594,
            localizacaoAviso = null,
            conferenciaRegua = null,
            conferenciaCentros = null,
            conferenciaRtForra = null,
            conferenciaEquipamentos = null,
            conferenciaAcesso = null,
            conferenciaSolicitar = null,
            predioModoEquipamentos = "apartamento",
            editadaAposConclusaoEm = null,
            concluidaEm = null,
            criadoEm = t,
            atualizadoEm = t,
            versao = 2L,
            excluidoEm = null,
            itensJson = """{"respostas":{"doseador":{"tem":true,"lado":"esquerda","nivel":"dificil","obs":"Teste"}}}""",
            conferenciaJson = """{"regua":"sim","centros":"falta","assinaturaCliente":"sig.png","itens":{"medidas":"sim"}}""",
            origem = "pc",
        )
        val fotos = listOf(
            FotoEntity(
                id = "f1",
                obraId = "job-1",
                apartamentoId = null,
                contexto = "desenho_tecnico",
                caminhoLocal = "/tmp/DESENHO_1.jxl",
                caminhoMiniatura = null,
                formato = "jxl",
                sha256 = "sha",
                md5 = "md5",
                bytes = 123L,
                bytesOriginal = 240L,
                estadoEnvio = "CONFIRMADO",
                capturadaEm = t,
                atualizadoEm = t,
                excluidoEm = null,
            ),
        )
        val videos = listOf(
            VideoAcessoEntity(
                id = "v1",
                obraId = "job-1",
                caminhoLocal = "/tmp/ACESSO_1.mp4",
                sha256 = "vsha",
                bytes = 456L,
                comprimido = true,
                audioMutado = true,
                estadoEnvio = "PREPARADO",
                criadoEm = t,
                atualizadoEm = t,
                excluidoEm = null,
            ),
        )
        val notas = listOf(
            NotaEntity(
                id = "n1",
                obraId = "job-1",
                tipo = "solicitar_cliente",
                origem = "acesso_obra",
                texto = "Confirmar portao",
                desenhoCaminhoPng = null,
                desenhoQuadriculado = false,
                historicoJson = "[]",
                criadaEm = t,
                atualizadoEm = t,
                versao = 1L,
                excluidoEm = null,
                ordem = 3,
            ),
        )
        val equips = listOf(
            EquipamentoEntity(
                id = "e1",
                obraId = "job-1",
                apartamentoId = null,
                categoriaId = "placa",
                rotulo = "Placa",
                marca = "Bosch",
                modelo = "PXE651FC1E",
                referencia = "R1",
                origem = "fornecido",
                medidaCorteCm = "56.0x49.0",
                observacao = "",
                criadoEm = t,
                atualizadoEm = t,
                versao = 1L,
                excluidoEm = null,
                instalacao = "SUPERIOR",
                notaId = "n1",
            ),
        )
        val fotosComEquip = fotos + FotoEntity(
            id = "f2",
            obraId = "job-1",
            apartamentoId = null,
            contexto = "equipamento",
            caminhoLocal = "/tmp/f2.jpg",
            caminhoMiniatura = null,
            formato = "jpg",
            sha256 = "sha2",
            md5 = "md2",
            bytes = 200L,
            bytesOriginal = null,
            estadoEnvio = "CONFIRMADO",
            capturadaEm = t,
            atualizadoEm = t,
            excluidoEm = null,
            legendaJson = "",
            equipamentoId = "e1",
        )
        val docs = listOf(
            DocumentoEntity(
                id = "d1",
                obraId = "job-1",
                caminhoLocal = "/tmp/PLANTA.pdf",
                sha256 = "dsha",
                bytes = 789L,
                criadoEm = t,
            ),
        )

        val json = SincronizadorDrive.montarObraJson(obra, "drv-folder", fotosComEquip, videos, notas, equips, docs)
        for (chave in chavesLegadasProibidas) {
            assertFalse("Chave legada '$chave' encontrada em: $json", json.contains("\"$chave\":"))
        }

        val root = JSONObject(json)
        assertEquals(1, root.getInt("schema"))
        assertEquals("building", root.getString("type"))
        assertEquals("in_progress", root.getString("status"))
        assertEquals("FO 100 - TESTE", root.getJSONObject("details").getJSONObject("name").getString("value"))
        assertEquals("technical_drawing", root.getJSONArray("photos").getJSONObject(0).getString("context"))
        assertEquals("request_client", root.getJSONArray("notes").getJSONObject(0).getString("type"))
        assertEquals("access", root.getJSONArray("notes").getJSONObject(0).getString("origin"))
        assertEquals(3, root.getJSONArray("notes").getJSONObject(0).getInt("order"))
        assertEquals("company", root.getJSONArray("appliances").getJSONObject(0).getString("origin"))
        assertEquals("n1", root.getJSONArray("appliances").getJSONObject(0).getString("noteId"))
        assertEquals("f2", root.getJSONArray("appliances").getJSONObject(0).getJSONArray("photos").getString(0))
        assertEquals("yes", root.getJSONObject("review").getString("ruler"))
        assertEquals("missing", root.getJSONObject("review").getString("centers"))
        assertEquals("left", root.getJSONObject("items").getJSONObject("answers").getJSONObject("doseador").getString("side"))
        assertEquals("hard", root.getJSONObject("items").getJSONObject("answers").getJSONObject("doseador").getString("level"))
        assertEquals("PLANTA.pdf", root.getJSONArray("attachments").getJSONObject(0).getString("file"))
    }
}
