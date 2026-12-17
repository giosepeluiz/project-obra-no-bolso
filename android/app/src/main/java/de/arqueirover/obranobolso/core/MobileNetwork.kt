package de.arqueirover.obranobolso.core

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
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /** Mantido para compatibilidade: não pergunta quando dados móveis já estão permitidos nas Configurações. */
    fun devePerguntar(moveis: Boolean, contaLigada: Boolean, temPendentes: Boolean, permitido: Boolean, silenciado: Boolean) =
        moveis && contaLigada && temPendentes && !permitido && !silenciado && !aceitoAgora

    /** Enviar: fora dos dados móveis, sempre; neles, sempre que o usuário permitir dados móveis (ou aceitar na sessão). */
    fun podeEnviar(moveis: Boolean, permitido: Boolean, @Suppress("UNUSED_PARAMETER") silenciado: Boolean) =
        !moveis || permitido || aceitoAgora
}
