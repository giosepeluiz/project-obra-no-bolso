package de.arqueirover.obranobolso.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LeitorPlanilhaTest {
    @Test
    fun `filtra agenda por data futura tecnico e estados permitidos`() {
        val hoje = LocalDate.of(2026, 12, 16)
        assertEquals(hoje, LeitorPlanilha.interpretarDataDiaBloco("16-12-2026 - 4ª FEIRA", 2026))
        assertEquals(LocalDate.of(2027, 1, 2), LeitorPlanilha.interpretarDataDiaBloco("02-01-2027 - SÁBADO", 2026))

        val abas = listOf(
            "MODELO",
            "SEMANA 49 • 07.12 A 12.12",
            "SEMANA 50 • 14.12 A 19.12",
            "SEMANA 53 • 28.12 A 02.01",
        )
        assertEquals(
            listOf("SEMANA 50 • 14.12 A 19.12", "SEMANA 53 • 28.12 A 02.01"),
            LeitorPlanilha.selecionarAbasAtuaisEFuturas(abas, "RECTIFICAÇÃO DE MEDIDAS 2026", hoje),
        )

        assertTrue(LeitorPlanilha.estadoAgendaPermitido("Agendado com o Cliente"))
        assertTrue(LeitorPlanilha.estadoAgendaPermitido("Por Agendar com o Cliente"))
        assertFalse(LeitorPlanilha.estadoAgendaPermitido("Concluído"))
        assertFalse(LeitorPlanilha.estadoAgendaPermitido(""))

        assertTrue(LeitorPlanilha.tecnicoCorresponde("GIOSEPE", "giosepe"))
        assertTrue(LeitorPlanilha.tecnicoCorresponde("GIOSEPE / ALADINO", "Giosepe"))
        assertFalse(LeitorPlanilha.tecnicoCorresponde("ALADINO", "GIOSEPE"))
        assertFalse(LeitorPlanilha.tecnicoCorresponde("GIOSEPE", ""))

        fun linha(dia: String, tec: String, est: String, cli: String) = LinhaObraPlanilha(
            aba = "SEMANA 50",
            linhaNumero = 5,
            diaBloco = dia,
            fo = "100",
            cliente = cli,
            orc = "",
            material = "",
            espessura = "",
            pormenores = "",
            placaCliente = false,
            lavaLoicaCliente = false,
            instalacao = "",
            medidaCorte = "",
            tomada = "",
            tecnico = tec,
            estado = est,
            telefone = "",
            contato = "",
            morada = "",
            apartamentoNegrito = null,
            linkMorada = null,
            notas = emptyList(),
        )

        val todas = listOf(
            linha("15-12-2026 - 3ª FEIRA", "GIOSEPE", "Agendado com o Cliente", "ONTEM"),
            linha("16-12-2026 - 4ª FEIRA", "GIOSEPE", "Agendado com o Cliente", "HOJE OK"),
            linha("18-12-2026 - 6ª FEIRA", "GIOSEPE", "Por Agendar com o Cliente", "FUTURO OK"),
            linha("18-12-2026 - 6ª FEIRA", "ALADINO", "Agendado com o Cliente", "OUTRO TEC"),
            linha("18-12-2026 - 6ª FEIRA", "GIOSEPE", "Concluído", "OUTRO ESTADO"),
        )
        assertTrue(LeitorPlanilha.filtrarLinhasAgenda(todas, hoje, "", 2026).isEmpty())
        assertEquals(
            listOf("HOJE OK", "FUTURO OK"),
            LeitorPlanilha.filtrarLinhasAgenda(todas, hoje, "giosepe", 2026).map { it.cliente },
        )
    }

    @Test
    fun `valida colunas obrigatorias da planilha`() {
        val invalida = listOf(
            AbaPlanilha("Aba1", listOf(listOf(CelulaPlanilha("FO"), CelulaPlanilha("CLIENTE")))),
        )
        assertTrue(LeitorPlanilha.validarFormato(invalida).isNotEmpty())

        val cabecalho = listOf(
            "FO", "CLIENTE", "ORC / FP", "MATERIAL", "ESP", "PORMENORES",
            "PLACA", "LAVA-LOIÇAS", "INSTALAÇÃO", "MEDIDA DE CORTE", "TECNICO", "ESTADO", "MORADA",
        ).map { CelulaPlanilha(it) }
        val valida = listOf(AbaPlanilha("SEMANA 50", listOf(cabecalho)))
        assertTrue(LeitorPlanilha.validarFormato(valida).isEmpty())
    }

    @Test
    fun `resolve app id numerico a partir de config ou client id`() {
        assertEquals(
            "123456789",
            GoogleDrivePicker.resolverAppIdNumerico("123456789", "999-abc.apps.googleusercontent.com"),
        )
        assertEquals(
            "987654321",
            GoogleDrivePicker.resolverAppIdNumerico("obra-no-bolso-slug21", "987654321-xyz.apps.googleusercontent.com"),
        )
        assertEquals(
            "",
            GoogleDrivePicker.resolverAppIdNumerico("invalido", "tambem-invalido"),
        )
    }

    @Test
    fun `parseia xlsx publico com hiperlink negrito e alerta vermelho`() {
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            fun add(nome: String, conteudo: String) {
                zos.putNextEntry(java.util.zip.ZipEntry(nome))
                zos.write(conteudo.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            add(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="SEMANA 50 • 14.12 A 19.12" sheetId="1" r:id="rId1"/></sheets>
</workbook>""",
            )
            add(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
            )
            add(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<styleSheet>
  <fonts count="2">
    <font><sz val="11"/></font>
    <font><b/><color rgb="FFFF0000"/></font>
  </fonts>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0"/>
    <xf numFmtId="0" fontId="1"/>
  </cellXfs>
</styleSheet>""",
            )
            add(
                "xl/sharedStrings.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<sst>
  <si><t>DIA:</t></si>
  <si><t>18-12-2026 - 6ª FEIRA</t></si>
  <si><t>FO</t></si><si><t>CLIENTE</t></si><si><t>ORC / FP</t></si>
  <si><t>MATERIAL</t></si><si><t>ESP</t></si><si><t>PORMENORES</t></si>
  <si><t>PLACA</t></si><si><t>LAVA-LOICAS</t></si><si><t>INSTALACAO</t></si>
  <si><t>MEDIDA DE CORTE</t></si><si><t>TECNICO</t></si><si><t>ESTADO</t></si>
  <si><t>MORADA</t></si><si><t>NOTA 1</t></si>
  <si><t>FO 900</t></si><si><t>CARLOS MENDES (10H30)</t></si><si><t>ORC 77</t></si>
  <si><t>Silestone</t></si><si><t>2 cm</t></si><si><t>Ilha</t></si>
  <si><t>OBRA</t></si><si><t>Inferior</t></si><si><t>60x40</t></si>
  <si><t>GIOSEPE</t></si><si><t>Agendado com o Cliente</t></si>
  <si><r><t>Rua Nova 5, </t></r><r><rPr><b/></rPr><t>Apt 4B</t></r></si>
  <si><t>Confirmar esquadro</t></si>
</sst>""",
            )
            add(
                "xl/worksheets/_rels/sheet1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
<Relationships><Relationship Id="rLink1" Target="https://coordenadas.arqueirover.de/?c=38.768120,-9.165940"/></Relationships>""",
            )
            add(
                "xl/worksheets/sheet1.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<worksheet xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheetData>
    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
    <row r="2">
      <c r="A2" t="s"><v>2</v></c><c r="B2" t="s"><v>3</v></c><c r="C2" t="s"><v>4</v></c>
      <c r="D2" t="s"><v>5</v></c><c r="E2" t="s"><v>6</v></c><c r="F2" t="s"><v>7</v></c>
      <c r="G2" t="s"><v>8</v></c><c r="H2" t="s"><v>9</v></c><c r="I2" t="s"><v>10</v></c>
      <c r="J2" t="s"><v>11</v></c><c r="K2" t="s"><v>12</v></c><c r="L2" t="s"><v>13</v></c>
      <c r="M2" t="s"><v>14</v></c><c r="N2" t="s"><v>15</v></c>
    </row>
    <row r="3">
      <c r="A3" t="s"><v>16</v></c><c r="B3" t="s"><v>17</v></c><c r="C3" t="s"><v>18</v></c>
      <c r="D3" t="s"><v>19</v></c><c r="E3" t="s"><v>20</v></c><c r="F3" t="s"><v>21</v></c>
      <c r="G3" t="s"><v>22</v></c><c r="H3" t="s"><v>22</v></c><c r="I3" t="s"><v>23</v></c>
      <c r="J3" t="s"><v>24</v></c><c r="K3" t="s"><v>25</v></c><c r="L3" t="s"><v>26</v></c>
      <c r="M3" t="s"><v>27</v></c><c r="N3" t="s" s="1"><v>28</v></c>
    </row>
  </sheetData>
  <hyperlinks><hyperlink ref="M3" r:id="rLink1"/></hyperlinks>
</worksheet>""",
            )
        }
        val hoje = LocalDate.of(2026, 12, 16)
        val (meta, abas) = LeitorXlsxPublico.parsearXlsx(
            baos.toByteArray(),
            "RECTIFICAÇÃO DE MEDIDAS 2026",
            "id-1",
            hoje,
        )
        assertEquals("RECTIFICAÇÃO DE MEDIDAS 2026", meta.titulo)
        assertTrue(LeitorPlanilha.validarFormato(abas).isEmpty())
        val linhas = LeitorPlanilha.extrairObrasDaAba(abas.first())
        val filtradas = LeitorPlanilha.filtrarLinhasAgenda(linhas, hoje, "giosepe", 2026)
        assertEquals(1, filtradas.size)
        assertEquals("CARLOS MENDES", filtradas[0].cliente)
        assertEquals("Apt 4B", filtradas[0].apartamentoNegrito)
        assertEquals("https://coordenadas.arqueirover.de/?c=38.768120,-9.165940", filtradas[0].linkMorada)
        assertEquals(2, filtradas[0].notas.size)
        assertEquals("alerta", filtradas[0].notas[0].tipo)
        assertEquals("Confirmar esquadro", filtradas[0].notas[0].texto)
        assertEquals("nota", filtradas[0].notas[1].tipo)
        assertEquals("Ilha", filtradas[0].notas[1].texto)
    }

    @Test
    fun `limpa observacoes entre parenteses e texto parcial vermelho do cliente`() {
        val celula = CelulaPlanilha(
            texto = "JOAO SILVA (TARDE) (9H/9H30) LIGAR ANTES",
            textoSemVermelho = "JOAO SILVA (TARDE) (9H/9H30) ",
        )
        assertEquals("JOAO SILVA", LeitorPlanilha.limparNomeCliente(celula, celula.texto))

        val todaVermelha = CelulaPlanilha(
            texto = "MARIA COSTA (TARDE)",
            ehAlertaVermelho = true,
            textoSemVermelho = null,
        )
        assertEquals("MARIA COSTA", LeitorPlanilha.limparNomeCliente(todaVermelha, todaVermelha.texto))
    }

    @Test
    fun `gera ID deterministico de planilha estavel e normalizado`() {
        val id1 = LeitorPlanilha.idDeterministicoPlanilha("planilha-123", "1736", "Fragmento Rústico", "17/12/2026")
        val id2 = LeitorPlanilha.idDeterministicoPlanilha(" planilha-123 ", " 1736 ", "  FRAGMENTO   RUSTICO ", "18/12/2026")
        val idOutro = LeitorPlanilha.idDeterministicoPlanilha("planilha-123", "1745", "Fragmento Rústico", "17/12/2026")
        val semFo1 = LeitorPlanilha.idDeterministicoPlanilha("planilha-123", "", "João Silva", "17-12-2026")
        val semFo2 = LeitorPlanilha.idDeterministicoPlanilha("planilha-123", "", "JOAO SILVA", "17-12-2026")
        val semFoOutraData = LeitorPlanilha.idDeterministicoPlanilha("planilha-123", "", "JOAO SILVA", "18-12-2026")

        assertTrue(id1.startsWith("sheet-"))
        assertEquals(30, id1.length)
        assertEquals(id1, id2)
        assertTrue(id1 != idOutro)
        assertEquals(semFo1, semFo2)
        assertTrue(semFo1 != semFoOutraData)
    }

    @Test
    fun `otimiza deteccao de equipamentos tomada instalacao morada e observacoes como nota`() {
        val headers = listOf(
            "FO", "CLIENTE", "ORC / FP", "MATERIAL", "ESP", "OBS", "LINK", "PLACA",
            "LAVA LOICA", "INSTALACAO", "MEDIDAS", "TOMADAS", "TECNICO", "ESTADO",
            "TELEFONE", "MORADA", "LOCALIZACAO",
        ).map { CelulaPlanilha(texto = it) }
        val row = listOf(
            CelulaPlanilha("1800"),
            CelulaPlanilha("Cliente Otimizado"),
            CelulaPlanilha("26C/99"),
            CelulaPlanilha("Silestone"),
            CelulaPlanilha("2"),
            CelulaPlanilha("Acesso pela garagem"),
            CelulaPlanilha("Pasta"),
            CelulaPlanilha("Bosch PIE611 Nossa Empresa"),
            CelulaPlanilha("Franke Maris 50x40"),
            CelulaPlanilha("Por baixo"),
            CelulaPlanilha("56x49"),
            CelulaPlanilha("2 tomadas Pretas"),
            CelulaPlanilha("Giosepe"),
            CelulaPlanilha("Agendado com o Cliente"),
            CelulaPlanilha("912345678"),
            CelulaPlanilha("Rua Nova 10"),
            CelulaPlanilha("https://maps.google.com/maps?q=38.768120,-9.165940"),
        )
        val obras = LeitorPlanilha.extrairObrasDaAba(AbaPlanilha("SEMANA 50", listOf(headers, row)))
        assertEquals(1, obras.size)
        val o = obras[0]
        assertEquals("INFERIOR", o.instalacao)
        assertEquals("Rua Nova 10", o.morada)
        assertEquals("https://maps.google.com/maps?q=38.768120,-9.165940", o.linkMorada)
        assertEquals(1, o.notas.size)
        assertEquals("Acesso pela garagem", o.notas[0].texto)

        val placa = LeitorPlanilha.interpretarEquipamentoPlanilha(o.placaTexto, o.instalacao, o.medidaCorte)
        assertTrue(placa.presente && placa.fornecidoEmpresa)
        assertEquals("Bosch PIE611 Nossa Empresa", placa.modelo)
        assertEquals("56×49", placa.medidaCorte)

        val lava = LeitorPlanilha.interpretarEquipamentoPlanilha(o.lavaLoicaTexto, o.instalacao, o.medidaCorte)
        assertTrue(lava.presente && !lava.fornecidoEmpresa)
        assertEquals("50×40", lava.medidaCorte)
        assertEquals("INFERIOR", lava.instalacao)

        assertFalse(LeitorPlanilha.interpretarEquipamentoPlanilha("NÃO", "", "").presente)
        val tomada = LeitorPlanilha.interpretarEquipamentoPlanilha(o.tomada, "", "")
        assertTrue(tomada.presente)
        assertEquals("2 tomadas Pretas", tomada.modelo)
    }

    @Test
    fun obraEDoClienteSemDadoNaoCriamEquipamento() {
        for (texto in listOf("OBRA", "obra", "DO CLIENTE", "Do cliente", "NO CLIENTE", "NA OBRA", "OBRA, DO CLIENTE",
            "Cliente - obra", "NOSSA", "Fornecido pela empresa", "SIM", "X", "POUSADO", "OBRA pousado")) {
            val r = LeitorPlanilha.interpretarEquipamentoPlanilha(texto, "", "")
            assertTrue("$texto: continua mencionado", r.presente)
            assertFalse("$texto: sem modelo nem medida não vira equipamento", r.temInformacao)
            assertEquals("$texto: sem modelo", "", r.modelo)
        }
        for (texto in listOf("", "-", "NÃO", "sem")) {
            val r = LeitorPlanilha.interpretarEquipamentoPlanilha(texto, "", "")
            assertFalse(texto, r.presente || r.temInformacao)
        }
        val modelo = LeitorPlanilha.interpretarEquipamentoPlanilha("Franke ANX 120", "", "")
        assertTrue(modelo.temInformacao)
        assertEquals("Franke ANX 120", modelo.modelo)
        val medidaCelula = LeitorPlanilha.interpretarEquipamentoPlanilha("OBRA 56x49", "", "")
        assertTrue(medidaCelula.temInformacao)
        assertEquals("56×49", medidaCelula.medidaCorte)
        assertTrue(LeitorPlanilha.interpretarEquipamentoPlanilha("DO CLIENTE", "", "80x45").temInformacao)
        assertFalse(LeitorPlanilha.interpretarEquipamentoPlanilha("OBRA", "Por baixo", "").temInformacao)
    }
}
