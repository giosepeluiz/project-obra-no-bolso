package de.arqueirover.obranobolso.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.ConfigUsuario
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.core.RedeMovel
import kotlinx.coroutines.launch

/** Antes do primeiro envio por dados móveis, pergunta se é mesmo para usar. */
@Composable
fun AvisoDadosMoveis(config: ConfigUsuario, prefs: PreferenciasStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mostrar by remember { mutableStateOf(false) }
    var naoMostrar by remember { mutableStateOf(false) }

    LaunchedEffect(config.contaGoogleEmail, config.usarDadosMoveis, config.avisoDadosOculto) {
        val pendentes = !config.contaGoogleEmail.isNullOrBlank() &&
            AppDatabase.obter(context).filaEnvioDao().listarPendentes().isNotEmpty()
        mostrar = RedeMovel.devePerguntar(
            RedeMovel.emDadosMoveis(context),
            !config.contaGoogleEmail.isNullOrBlank(),
            pendentes,
            config.usarDadosMoveis,
            config.avisoDadosOculto,
        )
    }
    if (!mostrar) return

    fun responder(usar: Boolean) {
        mostrar = false
        RedeMovel.aceitoAgora = usar
        scope.launch {
            if (naoMostrar) {
                prefs.atualizarDadosMoveis(usar)
                prefs.ocultarAvisoDados()
            }
        }
    }

    AlertDialog(
        // Tocar fora não responde nada: nada é enviado por dados móveis.
        onDismissRequest = { mostrar = false },
        title = { Text(stringResource(R.string.dados_titulo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.dados_pergunta))
                Button(onClick = { responder(true) }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
                    Text(stringResource(R.string.dados_sim))
                }
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(naoMostrar, role = Role.Switch) { naoMostrar = it }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        de.arqueirover.obranobolso.ui.common.InterruptorElastico(naoMostrar, null)
                        Text(stringResource(R.string.dados_nao_mostrar))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { responder(false) }) { Text(stringResource(R.string.dados_esperar_wifi)) } },
    )
}
