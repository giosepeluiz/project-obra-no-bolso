package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.ObraEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

enum class FiltroListaObras {
    TODAS, HOJE, FUTURAS, PLANILHA, PREPARADA, EM_OBRA, CONCLUIDA, PREDIO
}

enum class AgrupamentoObras {
    DATA, ESTADO, NENHUM
}

enum class OrdemObras {
    DATA_ASC, DATA_DESC, NOME_ASC, NOME_DESC, RECENTE
}

data class GrupoObrasAndroid(
    val chave: String,
    val titulo: String,
    val itens: List<ObraEntity>,
)

data class RotulosOrganizacaoObras(
    val hoje: String,
    val semData: String,
    val anteriores: String,
    val planilha: String,
    val preparada: String,
    val emObra: String,
    val concluida: String,
)

/**
 * Filtra, ordena e agrupa obras na tela principal do Android
 * (padrão: agrupado por data crescente com o dia atual primeiro e datas futuras em seguida).
 */
object OrganizacaoObras {
    fun extrairDataVisita(bruto: String, anoPadrao: Int): LocalDate? =
        LeitorPlanilha.interpretarDataDiaBloco(bruto, anoPadrao)

    private fun formatarDataCabecalho(
        data: LocalDate,
        hoje: LocalDate,
        locale: Locale,
        rotuloHoje: String,
    ): String {
        val curto = runCatching {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(data)
        }.getOrDefault(data.toString())
        return if (data == hoje) "$rotuloHoje · $curto" else curto
    }

    private fun compararPorDataAsc(a: ObraEntity, b: ObraEntity, hoje: LocalDate): Int {
        val da = extrairDataVisita(a.dataVisita, hoje.year)
        val db = extrairDataVisita(b.dataVisita, hoje.year)
        fun rank(d: LocalDate?) = when {
            d == null -> 3
            d == hoje -> 0
            d.isAfter(hoje) -> 1
            else -> 2
        }
        val ra = rank(da)
        val rb = rank(db)
        if (ra != rb) return ra.compareTo(rb)
        if (da != null && db != null && da != db) {
            return if (ra == 2) db.compareTo(da) else da.compareTo(db)
        }
        return a.nome.compareTo(b.nome, ignoreCase = true)
    }

    fun organizar(
        obras: List<ObraEntity>,
        busca: String,
        filtro: FiltroListaObras,
        agrupamento: AgrupamentoObras,
        ordem: OrdemObras,
        hoje: LocalDate = LocalDate.now(),
        locale: Locale = Locale.getDefault(),
        rotulos: RotulosOrganizacaoObras,
        /** Texto a mais para a busca (o prédio é achado pelos seus apartamentos). */
        textoExtra: (ObraEntity) -> String = { "" },
    ): List<GrupoObrasAndroid> {
        val q = busca.trim().lowercase(locale)
        val filtradas = obras.filter { o ->
            val data = extrairDataVisita(o.dataVisita, hoje.year)
            val passaFiltro = when (filtro) {
                FiltroListaObras.TODAS -> true
                FiltroListaObras.HOJE -> data == hoje
                FiltroListaObras.FUTURAS -> data != null && !data.isBefore(hoje)
                FiltroListaObras.PLANILHA -> o.soPlanilha
                FiltroListaObras.PREPARADA -> o.estado == "preparada"
                FiltroListaObras.EM_OBRA -> o.estado == "em_obra"
                FiltroListaObras.CONCLUIDA -> o.estado == "concluida"
                FiltroListaObras.PREDIO -> o.tipo == "predio"
            }
            if (!passaFiltro) return@filter false
            if (q.isEmpty()) return@filter true
            listOf(o.nome, o.fo, o.cliente, o.morada, o.tecnico, textoExtra(o)).any {
                it.lowercase(locale).contains(q)
            }
        }

        val comparador = Comparator<ObraEntity> { a, b ->
            when (ordem) {
                OrdemObras.DATA_ASC -> compararPorDataAsc(a, b, hoje)
                OrdemObras.DATA_DESC -> {
                    val da = extrairDataVisita(a.dataVisita, hoje.year)?.toString().orEmpty()
                    val db = extrairDataVisita(b.dataVisita, hoje.year)?.toString().orEmpty()
                    if (da != db) db.compareTo(da) else a.nome.compareTo(b.nome, ignoreCase = true)
                }
                OrdemObras.NOME_ASC -> a.nome.compareTo(b.nome, ignoreCase = true)
                OrdemObras.NOME_DESC -> b.nome.compareTo(a.nome, ignoreCase = true)
                OrdemObras.RECENTE -> b.atualizadoEm.compareTo(a.atualizadoEm)
            }
        }

        val ordenadas = filtradas.sortedWith(comparador)
        if (ordenadas.isEmpty()) return emptyList()

        if (agrupamento == AgrupamentoObras.NENHUM) {
            return listOf(GrupoObrasAndroid("todas", "", ordenadas))
        }

        if (agrupamento == AgrupamentoObras.ESTADO) {
            val mapa = LinkedHashMap<String, MutableList<ObraEntity>>()
            for (o in ordenadas) {
                val k = if (o.soPlanilha) "planilha" else o.estado
                mapa.getOrPut(k) { mutableListOf() }.add(o)
            }
            val titulos = mapOf(
                "planilha" to rotulos.planilha,
                "preparada" to rotulos.preparada,
                "em_obra" to rotulos.emObra,
                "concluida" to rotulos.concluida,
            )
            return listOf("planilha", "preparada", "em_obra", "concluida")
                .mapNotNull { k -> mapa[k]?.let { GrupoObrasAndroid(k, titulos[k] ?: k, it) } }
        }

        // Agrupamento padrão por data: Hoje em 1º -> datas futuras crescentes -> anteriores -> sem data
        val hojeItens = mutableListOf<ObraEntity>()
        val futuras = sortedMapOf<LocalDate, MutableList<ObraEntity>>()
        val anteriores = sortedMapOf<LocalDate, MutableList<ObraEntity>>(compareByDescending { it })
        val semData = mutableListOf<ObraEntity>()

        for (o in ordenadas) {
            val d = extrairDataVisita(o.dataVisita, hoje.year)
            when {
                d == null -> semData.add(o)
                d == hoje -> hojeItens.add(o)
                d.isAfter(hoje) -> futuras.getOrPut(d) { mutableListOf() }.add(o)
                else -> anteriores.getOrPut(d) { mutableListOf() }.add(o)
            }
        }

        val saida = mutableListOf<GrupoObrasAndroid>()
        if (hojeItens.isNotEmpty()) {
            saida.add(
                GrupoObrasAndroid(
                    chave = hoje.toString(),
                    titulo = formatarDataCabecalho(hoje, hoje, locale, rotulos.hoje),
                    itens = hojeItens,
                ),
            )
        }
        val futurasKeys = if (ordem == OrdemObras.DATA_DESC) futuras.keys.sortedDescending() else futuras.keys.toList()
        for (d in futurasKeys) {
            saida.add(
                GrupoObrasAndroid(
                    chave = d.toString(),
                    titulo = formatarDataCabecalho(d, hoje, locale, rotulos.hoje),
                    itens = futuras.getValue(d),
                ),
            )
        }
        val antKeys = if (ordem == OrdemObras.DATA_ASC) anteriores.keys.toList() else anteriores.keys.sorted()
        for (d in antKeys) {
            val fmt = runCatching {
                DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(d)
            }.getOrDefault(d.toString())
            saida.add(
                GrupoObrasAndroid(
                    chave = d.toString(),
                    titulo = "${rotulos.anteriores} · $fmt",
                    itens = anteriores.getValue(d),
                ),
            )
        }
        if (semData.isNotEmpty()) {
            saida.add(GrupoObrasAndroid("sem_data", rotulos.semData, semData))
        }
        return saida
    }
}
