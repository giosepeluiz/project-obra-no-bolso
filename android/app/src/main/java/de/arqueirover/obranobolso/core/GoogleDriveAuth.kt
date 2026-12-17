package de.arqueirover.obranobolso.core

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Autenticação OAuth no Android estritamente com escopo não sensível `drive.file`. */
object GoogleDriveAuth {
    private val ESCOPOS_MINIMOS = listOf(
        Scope("openid"),
        Scope("email"),
        Scope("profile"),
        Scope("https://www.googleapis.com/auth/drive.file"),
    )

    sealed interface ResultadoAutorizacao {
        data class Sucesso(val accessToken: String) : ResultadoAutorizacao
        data class PrecisaConsentimento(val pendingIntent: PendingIntent) : ResultadoAutorizacao
    }

    data class ResultadoConexaoDrive(val email: String, val pastaRaizId: String)
    data class PlanilhaDriveAndroid(val id: String, val nome: String)

    fun escoposSolicitados(): List<String> = ESCOPOS_MINIMOS.map { it.scopeUri }

    suspend fun solicitarAutorizacao(context: Context): ResultadoAutorizacao =
        suspendCancellableCoroutine { cont ->
            val req = AuthorizationRequest.builder()
                .setRequestedScopes(ESCOPOS_MINIMOS)
                .build()
            Identity.getAuthorizationClient(context)
                .authorize(req)
                .addOnSuccessListener { res: AuthorizationResult ->
                    val pi = res.pendingIntent
                    val token = res.accessToken
                    when {
                        res.hasResolution() && pi != null ->
                            cont.resume(ResultadoAutorizacao.PrecisaConsentimento(pi))
                        !token.isNullOrBlank() ->
                            cont.resume(ResultadoAutorizacao.Sucesso(token))
                        else ->
                            cont.resumeWithException(IllegalStateException("Token Google ausente."))
                    }
                }
                .addOnFailureListener { cont.resumeWithException(it) }
        }

    fun extrairTokenRetorno(context: Context, intent: Intent?): String? {
        if (intent == null) return null
        val res = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent)
        return res.accessToken
    }

    suspend fun conectarEAssociarPasta(accessToken: String, nomeRaiz: String): ResultadoConexaoDrive =
        withContext(Dispatchers.IO) {
            val userInfo = requisicaoJson(
                "https://www.googleapis.com/oauth2/v3/userinfo",
                "GET",
                accessToken,
                null,
            )
            val email = userInfo.optString("email").ifBlank {
                error("Não foi possível obter o e-mail da conta Google.")
            }
            val raizLimpa = nomeRaiz.trim().ifEmpty { "OBRA NO BOLSO" }
            val pastaId = garantirPastaRaiz(accessToken, raizLimpa)
            ResultadoConexaoDrive(email = email, pastaRaizId = pastaId)
        }

    suspend fun listarPlanilhas(accessToken: String): List<PlanilhaDriveAndroid> =
        withContext(Dispatchers.IO) {
            val q = URLEncoder.encode(
                "mimeType='application/vnd.google-apps.spreadsheet' and trashed=false",
                "UTF-8",
            )
            val url = "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name)&orderBy=modifiedTime+desc&pageSize=50"
            val json = requisicaoJson(url, "GET", accessToken, null)
            val arr = json.optJSONArray("files") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val nome = obj.optString("name")
                    if (id.isNotEmpty() && nome.isNotEmpty()) add(PlanilhaDriveAndroid(id, nome))
                }
            }
        }

    private fun garantirPastaRaiz(accessToken: String, nome: String): String {
        val escapado = nome.replace("'", "\\'")
        val q = URLEncoder.encode(
            "name='$escapado' and mimeType='application/vnd.google-apps.folder' and 'root' in parents and trashed=false",
            "UTF-8",
        )
        val busca = requisicaoJson(
            "https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name)",
            "GET",
            accessToken,
            null,
        )
        val existente = busca.optJSONArray("files")?.optJSONObject(0)?.optString("id").orEmpty()
        if (existente.isNotEmpty()) return existente

        val corpo = JSONObject()
            .put("name", nome)
            .put("mimeType", "application/vnd.google-apps.folder")
            .toString()
        val criada = requisicaoJson("https://www.googleapis.com/drive/v3/files", "POST", accessToken, corpo)
        return criada.optString("id").ifBlank { error("Falha ao criar pasta raiz no Drive.") }
    }

    private fun requisicaoJson(urlStr: String, metodo: String, token: String, corpoJson: String?): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = metodo
            connectTimeout = 25_000
            readTimeout = 45_000
            setRequestProperty("Authorization", "Bearer $token")
            if (corpoJson != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }
        try {
            if (corpoJson != null) {
                conn.outputStream.use { it.write(corpoJson.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val texto = stream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
            if (code !in 200..299) error("HTTP $code ao comunicar com o Google.")
            return JSONObject(texto)
        } finally {
            conn.disconnect()
        }
    }
}
