package de.arqueirover.obranobolso.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Personalização 0.14.0: código da obra, checklist, intervalo de sincronia e base própria de equipamentos. */
class PersonalizacaoTest {
    private val exemplos = File("src/main/assets/exemplos")

    @Test
    fun codigoPadraoContinuaFoSoNumero() {
        assertEquals("1280", RegrasObraNova.limparFo("FO 12a80xyz"))
        assertEquals("FO 1280 – MARIA SILVA", RegrasObraNova.nomeAutomatico("1280", "Maria Silva", ""))
        assertEquals("FO 1280 – MARIA / JOÃO", RegrasObraNova.nomeAutomatico("FO 1280", "Maria", "João"))
    }

    @Test
    fun codigoPersonalizadoAceitaLetrasERespeitaLimites() {
        assertEquals("OS A-77", CodigoObra.comRotulo("A-77", "OS"))
        assertEquals("OS 5", CodigoObra.comRotulo("os 5", "OS"))
        assertEquals("A-77", CodigoObra.comRotulo("A-77", ""))
        assertEquals("", CodigoObra.comRotulo("", "OS"))
        assertEquals("A-77/b_2", CodigoObra.limparCodigo("A-77/b_2 <> ;", "OS"))
        assertEquals(12, CodigoObra.limparCodigo("1234567890123456", "OS").length)
        assertEquals(16, CodigoObra.limparRotulo("X".repeat(40)).length)
        assertEquals("OS", CodigoObra.limparRotulo("  OS\u0007 "))
        assertEquals("OS 12 – MARIA", RegrasObraNova.nomeAutomatico("12", "Maria", "", "OS"))
        assertEquals("12 – MARIA", RegrasObraNova.nomeAutomatico("12", "Maria", "", ""))
    }

    @Test
    fun intervaloSoAceitaOsValoresDaLista() {
        assertTrue(IntervaloSincronia.valido(1440))
        assertTrue(IntervaloSincronia.valido(0))
        assertTrue(IntervaloSincronia.valido(IntervaloSincronia.AUTOMATICO))
        assertFalse(IntervaloSincronia.valido(7))
        assertFalse(IntervaloSincronia.valido(-5))
    }

    @Test
    fun checklistPadraoTemDozeItensEIdasEVoltaPeloJson() {
        val padrao = ChecklistConferencia.padrao()
        assertEquals(12, padrao.size)
        assertEquals(listOf("countertop", "finishes", "logistics"), ChecklistConferencia.visiveisPorGrupo(null).map { it.first })
        val editada = padrao.toMutableList().also {
            it[11] = it[11].copy(oculto = true)
            it += ItemConferenciaCfg(ChecklistConferencia.idNovo(), "Cozinha extra", "Água e luz ligadas")
        }
        assertNull(ChecklistConferencia.validar(editada))
        val json = ChecklistConferencia.paraJson(editada, "2027-01-01T00:00:00Z")
        val volta = ChecklistConferencia.deJson(json)!!
        assertEquals(13, volta.size)
        assertTrue(volta[11].oculto)
        assertEquals("Água e luz ligadas", volta[12].rotulo)
        assertFalse(volta[12].deFabrica)
        val grupos = ChecklistConferencia.visiveisPorGrupo(volta)
        assertEquals(listOf("countertop", "finishes", "logistics", "Cozinha extra"), grupos.map { it.first })
        assertEquals(2, grupos[2].second.size) // "estacionamento" oculto
    }

    @Test
    fun checklistRecusaIdRepetidoItemSemTextoETextoLongo() {
        val base = ChecklistConferencia.padrao()
        assertNotNull(ChecklistConferencia.validar(base + base[0]))
        assertNotNull(ChecklistConferencia.validar(base + ItemConferenciaCfg("x1", "g", "   ")))
        assertNotNull(ChecklistConferencia.validar(base + ItemConferenciaCfg("x2", "g", "a".repeat(121))))
        assertNull(ChecklistConferencia.deJson("isto não é json"))
        assertNull(ChecklistConferencia.deJson("[]"))
        assertNull(ChecklistConferencia.deJson(""))
    }

    @Test
    fun exemplosDeEquipamentosEntramPeloJsonEPeloExcelNosQuatroIdiomas() {
        for (idioma in listOf("pt-BR", "pt-PT", "en-GB", "es-ES")) {
            val json = Catalogo.ler(File(exemplos, "equipamentos_$idioma.json").readText())
            val excel = Catalogo.itensDeTabela(TabelaXlsx.primeiraAba(File(exemplos, "equipamentos_$idioma.xlsx").readBytes()))
            assertEquals("json $idioma", 3, json.size)
            assertEquals("xlsx $idioma", 3, excel.size)
            assertEquals(json.map { it.modelo }, excel.map { it.modelo })
            assertEquals("hobs", json[0].categoria)
            assertEquals("PIE631FB1E", json[0].modelo)
            assertEquals("56x49", excel[0].medida)
        }
    }

    @Test
    fun somarNaoSubstituiEOQueRepeteFicaComOValorNovo() {
        val antiga = listOf(ItemCatalogo("Bosch", "A1", categoria = "hobs", medida = "56x49"), ItemCatalogo("Teka", "B2", categoria = "hobs"))
        val nova = listOf(ItemCatalogo("bosch", "a1", categoria = "Hobs", medida = "60x52"), ItemCatalogo("Franke", "C3", categoria = "sinks"))
        val soma = Catalogo.somar(antiga, nova)
        assertEquals(3, soma.size)
        assertEquals("60x52", soma.first { it.modelo.equals("a1", true) }.medida)
        assertTrue(soma.any { it.modelo == "B2" })
    }

    @Test
    fun arquivosRuinsSaoRecusadosSemDerrubarOApp() {
        assertTrue(Catalogo.ler("{isto está quebrado").isEmpty())
        assertTrue(Catalogo.ler("[1,2,3]").isEmpty())
        assertTrue(Catalogo.itensDeTabela(listOf(listOf("Marca", "Cor"), listOf("Bosch", "Preto"))).isEmpty())
        assertTrue(Catalogo.itensDeTabela(emptyList()).isEmpty())
        val erro = runCatching { TabelaXlsx.primeiraAba("MZ isto não é um zip".toByteArray()) }.exceptionOrNull()
        assertTrue(erro is IllegalArgumentException)
        val zipSemLivro = java.io.ByteArrayOutputStream().also { b ->
            java.util.zip.ZipOutputStream(b).use { z -> z.putNextEntry(java.util.zip.ZipEntry("xl/outra.xml")); z.write(byteArrayOf(1)); z.closeEntry() }
        }.toByteArray()
        assertTrue(runCatching { TabelaXlsx.primeiraAba(zipSemLivro) }.exceptionOrNull() is IllegalArgumentException)
        // Caracteres de controle e campos enormes são limpos.
        val limpo = Catalogo.ler("[{\"model\":\"AB\\u0007C\",\"brand\":\"${"M".repeat(500)}\"}]").single()
        assertEquals("ABC", limpo.modelo)
        assertEquals(120, limpo.marca.length)
    }

    @Test
    fun planilhaModeloTemSemanasEModelo() {
        val linhas = TabelaXlsx.primeiraAba(File(exemplos, "retificacoes_modelo.xlsx").readBytes())
        assertTrue(linhas.isNotEmpty())
        val texto = linhas.flatten().joinToString(" ").lowercase()
        assertFalse("msi" in texto)
    }
}
