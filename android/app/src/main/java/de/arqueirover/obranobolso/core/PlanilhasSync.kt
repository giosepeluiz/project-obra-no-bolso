package de.arqueirover.obranobolso.core

import android.content.Context
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.PreferenciasStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * Releitura das planilhas vinculadas (só leitura, nunca escreve nelas), usada pelo botão de
 * atualizar da tela inicial e pelas Configurações.
 */
object PlanilhasSync {

    /** Planilhas guardadas na configuração (id → nome), aceitando o formato novo e o antigo. */
    fun idsDaConfig(json: String): List<Pair<String, String>> {
        val arr = runCatching { JSONArray(json) }.getOrElse { JSONArray() }
        return List(arr.length()) { idx ->
            val el = arr.opt(idx)
            if (el is JSONObject) {
                val id = el.optString("id")
                id to el.optString("name").ifBlank { el.optString("nome") }.ifBlank { id }
            } else {
                val id = el?.toString().orEmpty()
                id to id
            }
        }.filter { it.first.isNotBlank() }
    }

    /**
     * Relê todas as planilhas com a conta Google já ligada (sem abrir tela de login).
     * Devolve `null` quando não há planilha vinculada; lança erro quando a leitura falha.
     */
    suspend fun relerTodas(context: Context): ResumoLeituraPlanilha? {
        val appCtx = context.applicationContext
        val prefs = PreferenciasStore(appCtx)
        val cfg = prefs.configFlow.first()
        val lista = idsDaConfig(cfg.planilhasJson)
        if (lista.isEmpty()) return null
        // Token silencioso: se o Google pedir consentimento de novo, tenta o acesso público.
        val token = if (cfg.contaGoogleEmail.isNullOrBlank()) {
            null
        } else {
            GoogleDriveAuth.tokenPlanilhas(appCtx, cfg.contaGoogleEmail) ?: runCatching { GoogleDriveAuth.solicitarAutorizacao(appCtx) }.getOrNull()
                ?.let { it as? GoogleDriveAuth.ResultadoAutorizacao.Sucesso }?.accessToken
        }
        val db = AppDatabase.obter(appCtx)
        val repository = ObraRepository(appCtx, db)
        var total = ResumoLeituraPlanilha("", "", 0, 0, 0)
        for ((pid, _) in lista) {
            val res = LeitorPlanilha.validarEImportarPlanilha(appCtx, db, repository, pid, token, cfg.tecnicoAgenda)
            total = ResumoLeituraPlanilha(
                spreadsheetId = res.spreadsheetId,
                titulo = res.titulo,
                abasLidas = total.abasLidas + res.abasLidas,
                obrasEncontradas = total.obrasEncontradas + res.obrasEncontradas,
                obrasImportadas = total.obrasImportadas + res.obrasImportadas,
            )
        }
        return total
    }
}
