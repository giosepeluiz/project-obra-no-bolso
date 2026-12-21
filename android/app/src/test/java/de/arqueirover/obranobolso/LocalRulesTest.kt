package de.arqueirover.obranobolso

import de.arqueirover.obranobolso.core.Catalogo
import de.arqueirover.obranobolso.core.ItemCatalogo
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.ui.theme.fatorFonte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegrasLocalTest {
    @Test
    fun t033_linkCanonicoEValidacaoSinalPortugal() {
        assertEquals(
            "https://coordenadas.arqueirover.de/?c=38.768120,-9.165940",
            RegrasLocal.gerarLinkCanonico(38.76812, -9.16594)
        )
        assertEquals(
            "Estas coordenadas parecem erradas (falta o sinal de menos?)",
            RegrasLocal.validarCoordenadaPortugalOuSinal(38.693292, 9.2983144)
        )
        assertNull(RegrasLocal.validarCoordenadaPortugalOuSinal(38.693292, -9.2983144))
    }

    @Test
    fun t032_medidaEmCmSempreComPonto() {
        assertEquals("0.8", RegrasLocal.normalizarMedidaCm("0,8"))
        assertEquals("56.0 x 49.5", RegrasLocal.normalizarMedidaCm("56,0 x 49,5"))
    }

    @Test
    fun t008_nuncaApagaArquivoLocalSemConfirmado() {
        assertFalse(RegrasLocal.podeApagarArquivoLocal("CAPTURADO"))
        assertFalse(RegrasLocal.podeApagarArquivoLocal("PREPARADO"))
        assertFalse(RegrasLocal.podeApagarArquivoLocal("ENVIANDO"))
        assertFalse(RegrasLocal.podeApagarArquivoLocal("ENVIADO"))
        assertTrue(RegrasLocal.podeApagarArquivoLocal("CONFIRMADO"))
    }

    @Test
    fun t010_lixeiraExigeLimparExato() {
        assertFalse(RegrasLocal.validarConfirmacaoLimpar(""))
        assertFalse(RegrasLocal.validarConfirmacaoLimpar("limpar"))
        assertTrue(RegrasLocal.validarConfirmacaoLimpar("LIMPAR"))
    }

    @Test
    fun notaAcessoPonteiroEObrasPredioOrdenadas() {
        val nota = RegrasLocal.criarNotaAcessoPonteiro("n1", "o1", "Portão 80 cm", "2026-12-12T12:00:00Z")
        assertEquals("acesso_obra", nota.origem)

        val lista = listOf("10º DTO", "1º ESQ", "R/C ESQ", "CV DTO")
        val ordenada = lista.sortedWith(
            compareBy(
                { RegrasLocal.chaveOrdemApartamento(it).first },
                { RegrasLocal.chaveOrdemApartamento(it).second },
                { RegrasLocal.chaveOrdemApartamento(it).third },
            )
        )
        assertEquals(listOf("CV DTO", "R/C ESQ", "1º ESQ", "10º DTO"), ordenada)
    }

    @Test
    fun escalasDeFonteConferemPadroes() {
        assertEquals(0.875f, fatorFonte("pequeno"), 0.001f)
        assertEquals(1.0f, fatorFonte("medio"), 0.001f)
        assertEquals(1.15f, fatorFonte("grande"), 0.001f)
        assertEquals(1.30f, fatorFonte("muito_grande"), 0.001f)
        assertEquals("0.19.0", BuildConfig.VERSION_NAME)
    }

    @Test
    fun baseEncastresFiltraENomeiaCorretamente() {
        val placa = ItemCatalogo(
            marca = "Bosch",
            modelo = "PIE611BB5E",
            referencia = "REF-1",
            categoria = "hobs",
            medida = "56.2×49.2",
            tipo = "superior",
            info = "Indução",
        )
        val cuba = ItemCatalogo(
            marca = "IKEA",
            modelo = "VATTUDALEN",
            referencia = "404.946.98",
            categoria = "sinks",
            medida = "50×40",
            tipo = "inferior",
        )
        val itens = listOf(placa, cuba)
        assertEquals("SUPERIOR", Catalogo.instalacaoDe(placa.tipo))
        assertEquals(
            "Bosch PIE611BB5E (encastre 56.2×49.2) – Ref. REF-1",
            Catalogo.nomeCompleto(placa.marca, placa.modelo, placa.medida, placa.referencia, "placa"),
        )
        assertEquals(
            "IKEA VATTUDALEN (50×40) – Ref. 404.946.98",
            Catalogo.nomeCompleto(cuba.marca, cuba.modelo, cuba.medida, cuba.referencia, "lava-loica"),
        )
        assertEquals(1, Catalogo.filtrar(itens, "40494698").size)
        assertEquals(listOf("Bosch", "IKEA"), Catalogo.marcas(itens))
        assertTrue(Catalogo.lerBase("<html>erro</html>").isEmpty())
    }

    @Test
    fun instalacoesPorCategoriaRespeitamRegras() {
        assertEquals(listOf("SUPERIOR", "INFERIOR", "À FACE", "POUSADO", "EM PEDRA"), Catalogo.instalacoesDaCategoria("lava-loica"))
        assertEquals(listOf("SUPERIOR", "INFERIOR", "À FACE", "POUSADO", "EM PEDRA"), Catalogo.instalacoesDaCategoria("tanque"))
        assertEquals(listOf("INFERIOR", "SUPERIOR", "POUSADO", "EM PEDRA"), Catalogo.instalacoesDaCategoria("lavatorio-wc"))
        assertEquals(listOf("SUPERIOR", "À FACE"), Catalogo.instalacoesDaCategoria("placa"))
        assertEquals(listOf("SUPERIOR", "À FACE"), Catalogo.instalacoesDaCategoria("tomada-bancada"))
        assertTrue(Catalogo.usaRotuloFlush("lava-loica"))
        assertTrue(Catalogo.usaRotuloFlush("tanque"))
        assertTrue(Catalogo.usaRotuloFlush("placa"))
        assertFalse(Catalogo.usaRotuloFlush("tomada-bancada"))
    }
    @Test
    fun prazoDoArquivoPadraoNuncaEArquivadaAMao() {
        val inicio = "2026-01-01T10:00:00Z"
        val em = { iso: String -> java.time.Instant.parse(iso) }
        assertEquals(2L, RegrasLocal.diasNaLista(2))
        assertNull(RegrasLocal.diasNaLista(0))
        assertEquals(2L, RegrasLocal.diasNaLista(999)) // fora da lista vira padrão
        // Padrão, 2 dias, igual ao comportamento antigo.
        assertFalse(RegrasLocal.arquivada(inicio, em("2026-01-03T09:59:59Z")))
        assertTrue(RegrasLocal.arquivada(inicio, em("2026-01-03T10:00:00Z")))
        assertTrue(RegrasLocal.vencida(inicio, em("2026-01-18T10:00:00Z")))
        // Nunca: nem Arquivo nem Lixeira, por mais tempo que passe.
        assertFalse(RegrasLocal.arquivada(inicio, em("2030-01-01T00:00:00Z"), diasNaLista = null))
        assertFalse(RegrasLocal.vencida(inicio, em("2030-01-01T00:00:00Z"), diasNaLista = null))
        // Arquivada à mão no PC vale mesmo com "nunca"; a Lixeira conta dali.
        val a = "2026-03-01T00:00:00Z"
        assertTrue(RegrasLocal.arquivada(inicio, em("2026-03-02T00:00:00Z"), null, a))
        assertEquals(14L, RegrasLocal.diasAteLixeira(inicio, em("2026-03-02T00:00:00Z"), null, a))
        assertTrue(RegrasLocal.vencida(inicio, em("2026-03-16T00:00:00Z"), null, a))
        // Datas ilegíveis nunca empurram para fora.
        assertFalse(RegrasLocal.arquivada("lixo", em("2030-01-01T00:00:00Z"), 1, "lixo"))
    }

    @Test
    fun desarquivarEArquivarValemEmTodosOsAparelhos() {
        val pcArquivou = "2026-12-01T08:00:00Z" to "2026-12-10T09:00:00.000Z"
        val androidDesarquivou = "2026-12-12T10:00:00Z" to null
        // Nos dois sentidos, o desarquivar mais recente ganha.
        assertEquals(androidDesarquivou, RegrasLocal.cicloVencedor(pcArquivou, androidDesarquivou))
        assertEquals(androidDesarquivou, RegrasLocal.cicloVencedor(androidDesarquivou, pcArquivou))
        // Arquivar de novo depois ganha do desarquivar.
        val pcArquivouDeNovo = "2026-12-12T10:00:00Z" to "2026-12-13T08:00:00Z"
        assertEquals(pcArquivouDeNovo, RegrasLocal.cicloVencedor(androidDesarquivou, pcArquivouDeNovo))
        // Data ilegível vinda de fora não desfaz nada.
        assertEquals(pcArquivouDeNovo, RegrasLocal.cicloVencedor(pcArquivouDeNovo, "amanhã" to null))
    }

    @Test
    fun fotoGiradaNoPcSubstituiADoCelularSoQuandoPode() {
        fun pode(
            arquivoLocal: String = "foto_f1.jxl",
            fileIdLocal: String = "drv-velho",
            estado: String = "CONFIRMADO",
            atualizadaLocal: String? = "2026-12-20T08:00:00Z",
            arquivoRemoto: String = "foto_f1_ab12cd34.jxl",
            fileIdRemoto: String = "drv-novo",
            atualizadaRemota: String? = "2026-12-21T10:00:00.123Z",
        ) = RegrasLocal.fotoRemotaSubstitui(arquivoLocal, fileIdLocal, estado, atualizadaLocal, arquivoRemoto, fileIdRemoto, atualizadaRemota)

        assertTrue(pode())
        // Mesmo arquivo ou mesmo id no Drive: nada a trocar.
        assertFalse(pode(arquivoRemoto = "foto_f1.jxl"))
        assertFalse(pode(fileIdRemoto = "drv-velho"))
        // Mudança de lá mais velha que a daqui: fica a daqui.
        assertFalse(pode(atualizadaRemota = "2026-12-19T08:00:00Z"))
        // Foto daqui ainda não subiu: nunca é trocada (não se perde nada).
        assertFalse(pode(estado = "PENDENTE"))
        assertFalse(pode(estado = "ENVIANDO"))
        // Dados faltando ou datas ilegíveis do Drive: não troca.
        assertFalse(pode(fileIdRemoto = ""))
        assertFalse(pode(arquivoRemoto = ""))
        assertFalse(pode(atualizadaRemota = "ontem"))
        // Data daqui ilegível e a de lá válida: vale a de lá.
        assertTrue(pode(atualizadaLocal = "???"))
    }

    @Test
    fun planilhasDaConfigNoFormatoNovoAntigoEComLixo() {
        val json = """[{"id":"abc","name":"Agenda"},"xyz",{"id":"","name":"vazia"},{"id":"q1","nome":"Antiga"},{"id":"q2"}]"""
        assertEquals(
            listOf("abc" to "Agenda", "xyz" to "xyz", "q1" to "Antiga", "q2" to "q2"),
            de.arqueirover.obranobolso.core.PlanilhasSync.idsDaConfig(json),
        )
        // Configuração vazia ou corrompida: nenhuma planilha, sem travar.
        assertTrue(de.arqueirover.obranobolso.core.PlanilhasSync.idsDaConfig("").isEmpty())
        assertTrue(de.arqueirover.obranobolso.core.PlanilhasSync.idsDaConfig("{lixo").isEmpty())
    }
}
