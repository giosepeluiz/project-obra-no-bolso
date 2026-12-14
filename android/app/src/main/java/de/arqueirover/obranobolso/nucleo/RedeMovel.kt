package de.arqueirover.obranobolso.nucleo

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Regras do envio por dados móveis. */
object RedeMovel {
    /** Resposta "sim" que vale só enquanto o app estiver aberto. */
    @Volatile
    var aceitoAgora = false

    fun emDadosMoveis(context: Context): Boolean {
        val rede = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = rede.getNetworkCapabilities(rede.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    /** Perguntar: só com Drive ligado, envios à espera, dados móveis permitidos e aviso ainda ativo. */
    fun devePerguntar(moveis: Boolean, contaLigada: Boolean, temPendentes: Boolean, permitido: Boolean, silenciado: Boolean) =
        moveis && contaLigada && temPendentes && permitido && !silenciado && !aceitoAgora

    /** Enviar: fora dos dados móveis, sempre; neles, só se permitido e já respondido. */
    fun podeEnviar(moveis: Boolean, permitido: Boolean, silenciado: Boolean) =
        !moveis || (permitido && (silenciado || aceitoAgora))
}
