package de.arqueirover.obranobolso.nucleo

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import de.arqueirover.obranobolso.BuildConfig
import java.io.File

/**
 * Guarda a causa do último fechamento inesperado, só no aparelho.
 * Nada é enviado: o usuário decide se compartilha o texto.
 */
object RegistroFalhas {
    private const val ARQUIVO = "ultima_falha.txt"
    private const val PREFS = "falhas"
    private const val VISTO = "visto_em"
    private const val LIMITE = 12_000

    /** Registra exceções Java/Kotlin não tratadas e repassa ao tratamento do sistema. */
    fun instalar(context: Context) {
        val app = context.applicationContext
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        if (anterior is Registrador) return
        Thread.setDefaultUncaughtExceptionHandler(Registrador(app, anterior))
    }

    private class Registrador(
        private val app: Context,
        private val anterior: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching { File(app.filesDir, ARQUIVO).writeText(e.stackTraceToString().take(LIMITE)) }
            anterior?.uncaughtException(t, e)
        }
    }

    /** Texto do último fechamento ainda não visto, ou `null` se não houve. */
    fun ler(context: Context): String? = runCatching {
        val detalhe = File(context.filesDir, ARQUIVO).takeIf { it.exists() }?.readText()
            ?: falhaDoSistema(context)
            ?: return null
        "Obra no Bolso ${BuildConfig.VERSION_NAME}\n" +
            "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n\n$detalhe"
    }.getOrNull()

    fun marcarVisto(context: Context) {
        File(context.filesDir, ARQUIVO).delete()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(VISTO, System.currentTimeMillis()).apply()
    }

    /** Quedas nativas e travamentos não passam pelo Java; o Android 11+ guarda o motivo. */
    private fun falhaDoSistema(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val am = context.getSystemService(ActivityManager::class.java)
        val saida = am.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return null
        val visto = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(VISTO, 0L)
        val inesperado = saida.reason in listOf(
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_SIGNALED,
            ApplicationExitInfo.REASON_LOW_MEMORY,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
        )
        if (!inesperado || saida.timestamp <= visto) return null
        // O relatório nativo é binário: aproveita só os trechos legíveis.
        val trechos = runCatching {
            saida.traceInputStream?.use { String(it.readBytes(), Charsets.ISO_8859_1) }
        }.getOrNull()
            ?.let { texto -> Regex("[\\x20-\\x7E]{4,}").findAll(texto).joinToString("\n") { it.value } }
        return "motivo=${saida.reason} status=${saida.status}\n${saida.description.orEmpty()}\n" +
            trechos.orEmpty().take(LIMITE)
    }
}
