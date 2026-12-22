package de.arqueirover.obranobolso.core

import android.accounts.Account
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Autorização Google no Android. A sincronização usa só `drive.file` (o que o app criou); a leitura das
 * planilhas é outra permissão, só de leitura e opcional, com um token próprio que nunca serve para gravar.
 */
object GoogleDriveAuth {
    private val ESCOPOS_MINIMOS = listOf(
        "openid",
        "email",
        "profile",
        "https://www.googleapis.com/auth/drive.file",
    )
    private val ESCOPOS_PLANILHAS = listOf(
        "https://www.googleapis.com/auth/drive.metadata.readonly",
        "https://www.googleapis.com/auth/spreadsheets.readonly",
    )

    sealed interface ResultadoAutorizacao {
        data class Sucesso(val accessToken: String) : ResultadoAutorizacao
        data class PrecisaConsentimento(val pendingIntent: PendingIntent) : ResultadoAutorizacao
    }

    data class ResultadoConexaoDrive(val email: String, val pastaRaizId: String)
    data class PlanilhaDriveAndroid(val id: String, val nome: String)

    fun escoposSolicitados(): List<String> = ESCOPOS_MINIMOS
    fun escoposPlanilhas(): List<String> = ESCOPOS_PLANILHAS

    /** A pessoa pode desmarcar permissões na tela do Google: só vale com as duas. */
    internal fun leituraAceita(concedidos: Collection<String>): Boolean = concedidos.containsAll(escoposPlanilhas())

    suspend fun solicitarAutorizacao(context: Context): ResultadoAutorizacao = autorizar(context, ESCOPOS_MINIMOS, null)

    /** Pede a leitura das planilhas da conta [email], a mesma da sincronização. */
    suspend fun solicitarPlanilhas(context: Context, email: String): ResultadoAutorizacao =
        autorizar(context, ESCOPOS_PLANILHAS, email)

    /** Token de leitura das planilhas, sem abrir tela nenhuma; `null` se a pessoa não o permitiu. */
    suspend fun tokenPlanilhas(context: Context, email: String?): String? {
        if (email.isNullOrBlank()) return null
        return try {
            (solicitarPlanilhas(context, email) as? ResultadoAutorizacao.Sucesso)?.accessToken
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun autorizar(context: Context, escopos: List<String>, email: String?): ResultadoAutorizacao =
        suspendCancellableCoroutine { cont ->
            val req = AuthorizationRequest.builder()
                .setRequestedScopes(escopos.map(::Scope))
                // Sem isto o Google juntaria as duas permissões no mesmo token.
                .setOptOutIncludingGrantedScopes(true)
                .apply { if (email != null) setAccount(Account(email, "com.google")) }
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

    /** Como [extrairTokenRetorno], mas `null` quando faltou aceitar alguma das permissões de leitura. */
    fun extrairTokenPlanilhas(context: Context, intent: Intent?): String? {
        if (intent == null) return null
        val res = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent)
        return res.accessToken?.takeIf { leituraAceita(res.grantedScopes) }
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

    /** Planilhas Google que o token deixa ver, da mais recente à mais antiga. O Google já filtra os outros arquivos. */
    suspend fun listarPlanilhas(accessToken: String): List<PlanilhaDriveAndroid> =
        withContext(Dispatchers.IO) {
            val q = URLEncoder.encode("mimeType='application/vnd.google-apps.spreadsheet' and trashed=false", "UTF-8")
            val base = "https://www.googleapis.com/drive/v3/files?q=$q&fields=nextPageToken,files(id,name)" +
                "&orderBy=modifiedTime+desc&pageSize=200&supportsAllDrives=true&includeItemsFromAllDrives=true"
            val lista = mutableListOf<PlanilhaDriveAndroid>()
            var pagina = ""
            for (n in 0 until MAX_PAGINAS) {
                val url = if (pagina.isEmpty()) base else "$base&pageToken=${URLEncoder.encode(pagina, "UTF-8")}"
                val json = requisicaoJson(url, "GET", accessToken, null)
                val arr = json.optJSONArray("files")
                for (i in 0 until (arr?.length() ?: 0)) {
                    val obj = arr?.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val nome = obj.optString("name")
                    if (id.isNotEmpty() && nome.isNotEmpty()) lista += PlanilhaDriveAndroid(id, nome)
                }
                pagina = json.optString("nextPageToken")
                if (pagina.isEmpty()) break
            }
            lista.distinctBy { it.id }
        }

    private const val MAX_PAGINAS = 10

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
