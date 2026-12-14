package de.arqueirover.obranobolso.dados

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "obra_config")

data class ConfigUsuario(
    val tema: String = "sistema", // "sistema" | "claro" | "escuro"
    val fonte: String = "medio", // "pequeno" | "medio" | "grande" | "muito_grande"
    val idioma: String = "pt-BR", // "pt-BR" | "pt-PT" | "en-GB" | "es-ES"
    val usarJpegXl: Boolean = true,
    val usarDadosMoveis: Boolean = true,
    val avisoDadosOculto: Boolean = false,
    val pastaRaizDrive: String = "OBRA NO BOLSO",
    val contaGoogleEmail: String? = null,
    val planilhasJson: String = "[]",
    val logotipoCanto: String = "superior_direito",
    val visaoGaleria: String = "miniaturas", // "miniaturas" | "detalhes" | "lista"
    val logotipoEmpresa: String = "", // nome do ficheiro; vazio = logotipo do app
)

class PreferenciasStore(private val context: Context) {
    private object Chaves {
        val TEMA = stringPreferencesKey("tema")
        val FONTE = stringPreferencesKey("fonte")
        val IDIOMA = stringPreferencesKey("idioma")
        val JXL = booleanPreferencesKey("usar_jxl")
        val DADOS_MOVEIS = booleanPreferencesKey("dados_moveis")
        val AVISO_DADOS = booleanPreferencesKey("aviso_dados_oculto")
        val PASTA_RAIZ = stringPreferencesKey("pasta_raiz_drive")
        val CONTA_GOOGLE = stringPreferencesKey("conta_google_email")
        val PLANILHAS = stringPreferencesKey("planilhas_json")
        val LOGO_CANTO = stringPreferencesKey("logotipo_canto")
        val VISAO_GALERIA = stringPreferencesKey("visao_galeria")
        val LOGO_EMPRESA = stringPreferencesKey("logotipo_empresa")
    }

    val configFlow: Flow<ConfigUsuario> = context.dataStore.data.map { p ->
        ConfigUsuario(
            tema = p[Chaves.TEMA] ?: "sistema",
            fonte = p[Chaves.FONTE] ?: "medio",
            idioma = p[Chaves.IDIOMA] ?: "pt-BR",
            usarJpegXl = p[Chaves.JXL] ?: true,
            usarDadosMoveis = p[Chaves.DADOS_MOVEIS] ?: true,
            avisoDadosOculto = p[Chaves.AVISO_DADOS] ?: false,
            pastaRaizDrive = p[Chaves.PASTA_RAIZ] ?: "OBRA NO BOLSO",
            contaGoogleEmail = p[Chaves.CONTA_GOOGLE],
            planilhasJson = p[Chaves.PLANILHAS] ?: "[]",
            logotipoCanto = p[Chaves.LOGO_CANTO] ?: "superior_direito",
            visaoGaleria = p[Chaves.VISAO_GALERIA] ?: "miniaturas",
            logotipoEmpresa = p[Chaves.LOGO_EMPRESA].orEmpty(),
        )
    }

    suspend fun atualizarTema(v: String) = context.dataStore.edit { it[Chaves.TEMA] = v }
    suspend fun atualizarFonte(v: String) = context.dataStore.edit { it[Chaves.FONTE] = v }
    suspend fun atualizarIdioma(v: String) = context.dataStore.edit { it[Chaves.IDIOMA] = v }
    suspend fun atualizarJpegXl(v: Boolean) = context.dataStore.edit { it[Chaves.JXL] = v }
    suspend fun atualizarDadosMoveis(v: Boolean) = context.dataStore.edit { it[Chaves.DADOS_MOVEIS] = v }
    suspend fun atualizarPastaRaiz(v: String) = context.dataStore.edit { it[Chaves.PASTA_RAIZ] = v }
    suspend fun atualizarLogotipoCanto(v: String) = context.dataStore.edit { it[Chaves.LOGO_CANTO] = v }
    suspend fun atualizarVisaoGaleria(v: String) = context.dataStore.edit { it[Chaves.VISAO_GALERIA] = v }
    suspend fun atualizarLogotipoEmpresa(v: String) = context.dataStore.edit { it[Chaves.LOGO_EMPRESA] = v }
    suspend fun ocultarAvisoDados() = context.dataStore.edit { it[Chaves.AVISO_DADOS] = true }
    suspend fun atualizarPlanilhas(v: String) = context.dataStore.edit { it[Chaves.PLANILHAS] = v }
}
