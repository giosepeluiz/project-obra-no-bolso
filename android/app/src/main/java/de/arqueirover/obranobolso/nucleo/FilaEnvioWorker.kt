package de.arqueirover.obranobolso.nucleo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.dados.AppDatabase
import de.arqueirover.obranobolso.dados.PreferenciasStore
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Worker de sincronização/envio em segundo plano (`especificacao/02-ARQUITETURA.md` §3).
 * Regra absoluta: nunca apaga arquivo local em modo local nem antes do estado CONFIRMADO.
 */
class FilaEnvioWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        setForeground(criarForegroundInfo())
        val db = AppDatabase.obter(applicationContext)
        val prefs = PreferenciasStore(applicationContext)
        val cfg = prefs.configFlow.first()

        // Modo 100% local quando nenhuma conta Google foi conectada (requisito explícito do usuário)
        if (cfg.contaGoogleEmail.isNullOrBlank()) {
            return Result.success()
        }

        // Por dados móveis, só depois de a pessoa dizer que sim.
        if (!RedeMovel.podeEnviar(RedeMovel.emDadosMoveis(applicationContext), cfg.usarDadosMoveis, cfg.avisoDadosOculto)) {
            return Result.retry()
        }

        val pendentes = db.filaEnvioDao().listarPendentes()
        for (item in pendentes) {
            if (RegrasLocal.podeApagarArquivoLocal(item.estado)) {
                val f = File(item.caminhoLocal)
                if (f.exists()) {
                    f.delete()
                }
                db.filaEnvioDao().salvar(
                    item.copy(
                        estado = "LOCAL_LIMPO",
                        atualizadoEm = RegrasLocal.agoraIsoUtc(),
                    )
                )
            }
        }
        return Result.success()
    }

    private fun criarForegroundInfo(): ForegroundInfo {
        val channelId = "obra_envio_canal"
        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            channelId,
            applicationContext.getString(R.string.app_nome),
            NotificationManager.IMPORTANCE_LOW,
        )
        mgr.createNotificationChannel(channel)

        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setContentTitle(applicationContext.getString(R.string.app_nome))
            .setContentText(applicationContext.getString(R.string.armazenamento_drive_ligado))
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(101, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(101, notif)
        }
    }
}
