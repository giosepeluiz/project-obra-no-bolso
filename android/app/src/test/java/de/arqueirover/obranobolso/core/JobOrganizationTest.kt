package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.ObraEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class OrganizacaoObrasTest {
    private fun obra(
        id: String,
        nome: String,
        dataVisita: String,
        soPlanilha: Boolean = false,
        atualizadoEm: String = "2026-12-16T08:00:00Z",
    ) = ObraEntity(
        id = id,
        nome = nome,
        fo = "100",
        cliente = nome,
        telefone = "",
        contato = "",
        material = "",
        espessura = "",
        morada = "",
        dataVisita = dataVisita,
        tecnico = "Giosepe",
        pormenores = "",
        tipo = "obra",
        estado = if (soPlanilha) "preparada" else "em_obra",
        localizacaoLink = null,
        localizacaoLat = null,
        localizacaoLon = null,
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
        criadoEm = "2026-12-16T08:00:00Z",
        atualizadoEm = atualizadoEm,
        versao = 1L,
        excluidoEm = null,
        soPlanilha = soPlanilha,
    )

    private val rotulos = RotulosOrganizacaoObras(
        hoje = "Hoje",
        semData = "Sem data",
        anteriores = "Datas anteriores",
        planilha = "Apenas da planilha",
        preparada = "Preparada",
        emObra = "Em obra",
        concluida = "Concluída",
    )

    @Test
    fun `agrupa por padrao com Hoje em primeiro e futuras crescentes`() {
        val hoje = LocalDate.of(2026, 12, 16)
        val obras = listOf(
            obra("4", "Sem Data", ""),
            obra("3", "Futura 20", "20-12-2026 - DOMINGO"),
            obra("2", "Passada 10", "2026-12-10"),
            obra("1", "Hoje", "16-12-2026 - 4ª FEIRA", soPlanilha = true),
            obra("5", "Futura 18", "18/12/2026"),
        )
        val grupos = OrganizacaoObras.organizar(
            obras = obras,
            busca = "",
            filtro = FiltroListaObras.TODAS,
            agrupamento = AgrupamentoObras.DATA,
            ordem = OrdemObras.DATA_ASC,
            hoje = hoje,
            locale = Locale("pt", "BR"),
            rotulos = rotulos,
        )
        assertEquals(
            listOf("2026-12-16", "2026-12-18", "2026-12-20", "2026-12-10", "sem_data"),
            grupos.map { it.chave },
        )
    }

    @Test
    fun `filtra somente planilha e ordena por nome Z-A`() {
        val hoje = LocalDate.of(2026, 12, 16)
        val obras = listOf(
            obra("1", "Ana Silva", "2026-12-16", soPlanilha = true),
            obra("2", "Bruno Costa", "2026-12-17", soPlanilha = true),
            obra("3", "Carlos Lima", "2026-12-16", soPlanilha = false),
        )
        val grupos = OrganizacaoObras.organizar(
            obras = obras,
            busca = "",
            filtro = FiltroListaObras.PLANILHA,
            agrupamento = AgrupamentoObras.NENHUM,
            ordem = OrdemObras.NOME_DESC,
            hoje = hoje,
            locale = Locale("pt", "BR"),
            rotulos = rotulos,
        )
        assertEquals(1, grupos.size)
        assertEquals(listOf("Bruno Costa", "Ana Silva"), grupos.first().itens.map { it.nome })
    }
}
