package de.arqueirover.obranobolso.data

import de.arqueirover.obranobolso.core.RegrasLocal

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.arqueirover.obranobolso.core.CodigoObra
import de.arqueirover.obranobolso.core.IntervaloSincronia
import androidx.datastore.preferences.core.MutablePreferences
import de.arqueirover.obranobolso.core.ChecklistConferencia
import de.arqueirover.obranobolso.core.IntervaloBase
import de.arqueirover.obranobolso.core.RegrasPredio
import de.arqueirover.obranobolso.core.SincPreferencias
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "obra_config")

data class ConfigUsuario(
    val tema: String = "sistema", // "sistema" | "claro" | "escuro"
    val fonte: String = "medio", // "pequeno" | "medio" | "grande" | "muito_grande"
    val idioma: String = "pt-BR", // "pt-BR" | "pt-PT" | "en-GB" | "es-ES"
    val usarJpegXl: Boolean = true,
    val animacoes: Boolean = true,
    val usarDadosMoveis: Boolean = true,
    val avisoDadosOculto: Boolean = false,
    val pastaRaizDrive: String = "OBRA NO BOLSO",
    val pastaRaizDriveId: String? = null,
    val contaGoogleEmail: String? = null,
    val planilhasJson: String = "[]",
    val logotipoCanto: String = "superior_direito",
    val visaoGaleria: String = "miniaturas", // "miniaturas" | "detalhes" | "lista"
    val logotipoEmpresa: String = "", // nome do ficheiro; vazio = logotipo do app
    val tecnicoAgenda: String = "", // filtro de técnico da planilha
    val atualizacaoAutomatica: Boolean = true,
    val ultimaVerificacaoAtualizacao: String = "",
    /** Nome do código da obra (padrão "FO"; vazio = só o número). */
    val rotuloCodigo: String = "FO",
    /** Minutos entre sincronizações: -1 automático (padrão), 0 só manual, 1440 uma vez por dia ao abrir. */
    val intervaloSincMin: Int = -1,
    /** Base de encastres: -1 sempre ao abrir (padrão), 0 só a pedido, 1440 por dia, 10080 por semana. */
    val intervaloBaseMin: Int = -1,
    /** Dias até a obra ir sozinha para o Arquivo: 2 (padrão), 0 = nunca. */
    val diasArquivo: Int = 2,
    /** Checklist de conferência editado (JSON igual ao do PC); vazio = lista padrão. */
    val checklistConferenciaJson: String = "",
    /** Bandeja inferior da obra ("layout;ids"); vazio = padrão. Ver [de.arqueirover.obranobolso.core.Bandeja]. */
    val bandeja: String = "",
    /** Ordem dos apartamentos na tela do prédio. Ver [de.arqueirover.obranobolso.core.RegrasPredio.ORDENS]. */
    val ordemApartamentos: String = "asc",
)

class PreferenciasStore(private val context: Context) {
    private object Chaves {
        val TEMA = stringPreferencesKey("tema")
        val FONTE = stringPreferencesKey("fonte")
        val IDIOMA = stringPreferencesKey("idioma")
        val JXL = booleanPreferencesKey("usar_jxl")
        val ANIMACOES = booleanPreferencesKey("animacoes")
        val DADOS_MOVEIS = booleanPreferencesKey("dados_moveis")
        val AVISO_DADOS = booleanPreferencesKey("aviso_dados_oculto")
        val PASTA_RAIZ = stringPreferencesKey("pasta_raiz_drive")
        val PASTA_RAIZ_ID = stringPreferencesKey("pasta_raiz_drive_id")
        val CONTA_GOOGLE = stringPreferencesKey("conta_google_email")
        val PLANILHAS = stringPreferencesKey("planilhas_json")
        val LOGO_CANTO = stringPreferencesKey("logotipo_canto")
        val VISAO_GALERIA = stringPreferencesKey("visao_galeria")
        val LOGO_EMPRESA = stringPreferencesKey("logotipo_empresa")
        val TECNICO_AGENDA = stringPreferencesKey("tecnico_agenda")
        val ATUALIZACAO_AUTO = booleanPreferencesKey("atualizacao_automatica")
        val ULTIMA_VERIF_ATUALIZACAO = stringPreferencesKey("ultima_verificacao_atualizacao")
        val ROTULO_CODIGO = stringPreferencesKey("rotulo_codigo")
        val INTERVALO_SINC = intPreferencesKey("intervalo_sinc_min")
        val INTERVALO_BASE = intPreferencesKey("intervalo_base_min")
        val DIAS_ARQUIVO = intPreferencesKey("dias_arquivo")
        val CHECKLIST_CONFERENCIA = stringPreferencesKey("checklist_conferencia")
        val BANDEJA = stringPreferencesKey("bandeja")
        val ORDEM_APARTAMENTOS = stringPreferencesKey("ordem_apartamentos")
        /** Quando cada opção sincronizada mudou (JSON chave → data), para a junção com o PC. */
        val DATAS_PREFERENCIAS = stringPreferencesKey("datas_preferencias")
    }

    /** Anota agora na opção sincronizada `chave` (dentro do mesmo `edit`). */
    private fun marcar(p: MutablePreferences, chave: String, quando: String = RegrasLocal.agoraIsoUtc()) {
        val datas = runCatching { JSONObject(p[Chaves.DATAS_PREFERENCIAS] ?: "{}") }.getOrElse { JSONObject() }
        p[Chaves.DATAS_PREFERENCIAS] = datas.put(chave, quando).toString()
    }

    suspend fun datasPreferencias(): Map<String, String> {
        val texto = context.dataStore.data.first()[Chaves.DATAS_PREFERENCIAS] ?: return emptyMap()
        val o = runCatching { JSONObject(texto) }.getOrNull() ?: return emptyMap()
        return o.keys().asSequence().associateWith { o.optString(it) }
    }

    val configFlow: Flow<ConfigUsuario> = context.dataStore.data.map { p ->
        ConfigUsuario(
            tema = p[Chaves.TEMA] ?: "sistema",
            fonte = p[Chaves.FONTE] ?: "medio",
            idioma = p[Chaves.IDIOMA] ?: "pt-BR",
            usarJpegXl = p[Chaves.JXL] ?: true,
            animacoes = p[Chaves.ANIMACOES] ?: true,
            usarDadosMoveis = p[Chaves.DADOS_MOVEIS] ?: true,
            avisoDadosOculto = p[Chaves.AVISO_DADOS] ?: false,
            pastaRaizDrive = p[Chaves.PASTA_RAIZ] ?: "OBRA NO BOLSO",
            pastaRaizDriveId = p[Chaves.PASTA_RAIZ_ID],
            contaGoogleEmail = p[Chaves.CONTA_GOOGLE],
            planilhasJson = p[Chaves.PLANILHAS] ?: "[]",
            logotipoCanto = p[Chaves.LOGO_CANTO] ?: "superior_direito",
            visaoGaleria = p[Chaves.VISAO_GALERIA] ?: "miniaturas",
            logotipoEmpresa = p[Chaves.LOGO_EMPRESA].orEmpty(),
            tecnicoAgenda = p[Chaves.TECNICO_AGENDA].orEmpty(),
            atualizacaoAutomatica = p[Chaves.ATUALIZACAO_AUTO] ?: true,
            ultimaVerificacaoAtualizacao = p[Chaves.ULTIMA_VERIF_ATUALIZACAO].orEmpty(),
            rotuloCodigo = p[Chaves.ROTULO_CODIGO] ?: "FO",
            intervaloSincMin = p[Chaves.INTERVALO_SINC] ?: -1,
            intervaloBaseMin = p[Chaves.INTERVALO_BASE] ?: -1,
            diasArquivo = p[Chaves.DIAS_ARQUIVO]?.takeIf { it in RegrasLocal.OPCOES_DIAS_ARQUIVO } ?: RegrasLocal.DIAS_NA_LISTA.toInt(),
            checklistConferenciaJson = p[Chaves.CHECKLIST_CONFERENCIA].orEmpty(),
            bandeja = p[Chaves.BANDEJA].orEmpty(),
            ordemApartamentos = p[Chaves.ORDEM_APARTAMENTOS]?.takeIf { it in RegrasPredio.ORDENS } ?: RegrasPredio.CRESCENTE,
        )
    }

    suspend fun atualizarTema(v: String) = context.dataStore.edit { it[Chaves.TEMA] = v; marcar(it, "theme") }
    suspend fun atualizarFonte(v: String) = context.dataStore.edit { it[Chaves.FONTE] = v; marcar(it, "font") }
    suspend fun atualizarIdioma(v: String) = context.dataStore.edit { it[Chaves.IDIOMA] = v; marcar(it, "language") }
    suspend fun atualizarAnimacoes(v: Boolean) = context.dataStore.edit { it[Chaves.ANIMACOES] = v; marcar(it, "animations") }
    suspend fun atualizarJpegXl(v: Boolean) = context.dataStore.edit { it[Chaves.JXL] = v }
    suspend fun atualizarDadosMoveis(v: Boolean) = context.dataStore.edit { it[Chaves.DADOS_MOVEIS] = v }
    suspend fun atualizarPastaRaiz(v: String) = context.dataStore.edit { it[Chaves.PASTA_RAIZ] = v }
    suspend fun atualizarLogotipoCanto(v: String) = context.dataStore.edit { it[Chaves.LOGO_CANTO] = v }
    suspend fun atualizarVisaoGaleria(v: String) = context.dataStore.edit { it[Chaves.VISAO_GALERIA] = v }
    suspend fun atualizarLogotipoEmpresa(v: String) = context.dataStore.edit { it[Chaves.LOGO_EMPRESA] = v }
    suspend fun ocultarAvisoDados() = context.dataStore.edit { it[Chaves.AVISO_DADOS] = true }
    suspend fun atualizarPlanilhas(v: String) = context.dataStore.edit { it[Chaves.PLANILHAS] = v }
    suspend fun atualizarTecnicoAgenda(v: String) = context.dataStore.edit { it[Chaves.TECNICO_AGENDA] = v; marcar(it, "scheduleTechnician") }
    suspend fun atualizarAtualizacaoAutomatica(v: Boolean) = context.dataStore.edit { it[Chaves.ATUALIZACAO_AUTO] = v }
    suspend fun atualizarUltimaVerificacaoAtualizacao(v: String) = context.dataStore.edit { it[Chaves.ULTIMA_VERIF_ATUALIZACAO] = v }
    /** Vazio é permitido (mostra só o número); o padrão é guardado como ausente. */
    suspend fun atualizarRotuloCodigo(v: String) = context.dataStore.edit {
        val limpo = CodigoObra.limparRotulo(v)
        if (limpo == CodigoObra.PADRAO) it.remove(Chaves.ROTULO_CODIGO) else it[Chaves.ROTULO_CODIGO] = limpo
        marcar(it, "jobCodeLabel")
    }
    suspend fun atualizarIntervaloBase(min: Int) = context.dataStore.edit {
        if (min == de.arqueirover.obranobolso.core.IntervaloBase.AO_ABRIR || !de.arqueirover.obranobolso.core.IntervaloBase.valido(min)) {
            it.remove(Chaves.INTERVALO_BASE)
        } else {
            it[Chaves.INTERVALO_BASE] = min
        }
        marcar(it, "baseRefreshMinutes")
    }
    /** O padrão (2 dias) e valores fora da lista ficam como ausentes. */
    suspend fun atualizarDiasArquivo(dias: Int) = context.dataStore.edit {
        if (dias == RegrasLocal.DIAS_NA_LISTA.toInt() || dias !in RegrasLocal.OPCOES_DIAS_ARQUIVO) it.remove(Chaves.DIAS_ARQUIVO) else it[Chaves.DIAS_ARQUIVO] = dias
        marcar(it, "archiveAfterDays")
    }
    suspend fun atualizarIntervaloSinc(min: Int) = context.dataStore.edit {
        if (min == IntervaloSincronia.AUTOMATICO || !IntervaloSincronia.valido(min)) it.remove(Chaves.INTERVALO_SINC) else it[Chaves.INTERVALO_SINC] = min
        marcar(it, "syncIntervalMinutes")
    }
    /** A crescente (padrão) e valores fora da lista ficam como ausentes. */
    suspend fun atualizarOrdemApartamentos(v: String) = context.dataStore.edit {
        if (v == RegrasPredio.CRESCENTE || v !in RegrasPredio.ORDENS) it.remove(Chaves.ORDEM_APARTAMENTOS) else it[Chaves.ORDEM_APARTAMENTOS] = v
        marcar(it, "apartmentOrder")
    }
    /** Nulo ou padrão = remove (volta ao padrão). */
    suspend fun atualizarBandeja(c: de.arqueirover.obranobolso.core.Bandeja.Config?) = context.dataStore.edit {
        if (c == null || c == de.arqueirover.obranobolso.core.Bandeja.Config()) it.remove(Chaves.BANDEJA)
        else it[Chaves.BANDEJA] = de.arqueirover.obranobolso.core.Bandeja.texto(c)
        marcar(it, "androidTray")
    }
    suspend fun atualizarChecklistConferencia(json: String?) = context.dataStore.edit {
        if (json.isNullOrBlank()) it.remove(Chaves.CHECKLIST_CONFERENCIA) else it[Chaves.CHECKLIST_CONFERENCIA] = json
        marcar(it, "reviewChecklist")
    }

    /**
     * Aplica as opções que chegaram mais novas do PC, com a data delas (não "agora").
     * Cada valor é conferido com as mesmas regras da tela; o inválido é ignorado.
     * Devolve as chaves aplicadas.
     */
    suspend fun aplicarRecebidas(recebidas: Map<String, SincPreferencias.Entrada>): List<String> {
        val aplicadas = mutableListOf<String>()
        context.dataStore.edit { p ->
            for ((chave, e) in recebidas) {
                val v = e.valor
                val nulo = v == JSONObject.NULL
                val ok = when (chave) {
                    "theme" -> (v as? String)?.takeIf { it in SincPreferencias.TEMAS }?.let { p[Chaves.TEMA] = it } != null
                    "font" -> (v as? String)?.takeIf { it in SincPreferencias.FONTES }?.let { p[Chaves.FONTE] = it } != null
                    "language" -> (v as? String)?.takeIf { it in SincPreferencias.IDIOMAS }?.let { p[Chaves.IDIOMA] = it } != null
                    "animations" -> (v as? Boolean)?.let { p[Chaves.ANIMACOES] = it } != null
                    "scheduleTechnician" -> (v as? String)?.takeIf { it.length <= 80 }?.let { p[Chaves.TECNICO_AGENDA] = it.trim() } != null
                    "jobCodeLabel" -> when {
                        nulo -> { p.remove(Chaves.ROTULO_CODIGO); true }
                        v is String -> {
                            val limpo = CodigoObra.limparRotulo(v)
                            if (limpo == CodigoObra.PADRAO) p.remove(Chaves.ROTULO_CODIGO) else p[Chaves.ROTULO_CODIGO] = limpo
                            true
                        }
                        else -> false
                    }
                    "reviewChecklist" -> when {
                        nulo -> { p.remove(Chaves.CHECKLIST_CONFERENCIA); true }
                        v is JSONArray -> {
                            val lista = ChecklistConferencia.deJson(v.toString())
                            if (lista != null && ChecklistConferencia.validar(lista) == null) {
                                p[Chaves.CHECKLIST_CONFERENCIA] = v.toString(); true
                            } else false
                        }
                        else -> false
                    }
                    "syncIntervalMinutes" -> when {
                        nulo -> { p.remove(Chaves.INTERVALO_SINC); true }
                        v is Number && IntervaloSincronia.valido(v.toInt()) && v.toInt() >= 0 -> { p[Chaves.INTERVALO_SINC] = v.toInt(); true }
                        else -> false
                    }
                    "baseRefreshMinutes" -> when {
                        nulo -> { p.remove(Chaves.INTERVALO_BASE); true }
                        v is Number && IntervaloBase.valido(v.toInt()) && v.toInt() >= 0 -> { p[Chaves.INTERVALO_BASE] = v.toInt(); true }
                        else -> false
                    }
                    "apartmentOrder" -> when {
                        nulo -> { p.remove(Chaves.ORDEM_APARTAMENTOS); true }
                        v is String && v != RegrasPredio.CRESCENTE && v in RegrasPredio.ORDENS -> { p[Chaves.ORDEM_APARTAMENTOS] = v; true }
                        else -> false
                    }
                    "androidTray" -> when {
                        nulo -> { p.remove(Chaves.BANDEJA); true }
                        v is String && de.arqueirover.obranobolso.core.Bandeja.valido(v) -> { p[Chaves.BANDEJA] = v; true }
                        else -> false
                    }
                    "archiveAfterDays" -> when {
                        nulo -> { p.remove(Chaves.DIAS_ARQUIVO); true }
                        v is Number && v.toInt() in RegrasLocal.OPCOES_DIAS_ARQUIVO -> {
                            if (v.toInt() == RegrasLocal.DIAS_NA_LISTA.toInt()) p.remove(Chaves.DIAS_ARQUIVO) else p[Chaves.DIAS_ARQUIVO] = v.toInt()
                            true
                        }
                        else -> false
                    }
                    else -> false
                }
                if (ok) {
                    marcar(p, chave, e.atualizadoEm)
                    aplicadas += chave
                }
            }
        }
        return aplicadas
    }
    suspend fun atualizarContaGoogle(email: String?, pastaRaizId: String?) = context.dataStore.edit {
        if (email.isNullOrBlank()) it.remove(Chaves.CONTA_GOOGLE) else it[Chaves.CONTA_GOOGLE] = email
        if (pastaRaizId.isNullOrBlank()) it.remove(Chaves.PASTA_RAIZ_ID) else it[Chaves.PASTA_RAIZ_ID] = pastaRaizId
    }
}
