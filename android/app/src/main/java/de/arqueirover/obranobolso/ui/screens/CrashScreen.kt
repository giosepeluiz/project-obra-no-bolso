package de.arqueirover.obranobolso.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R

/** Mostra a causa do último fechamento inesperado, antes de abrir o app. */
@Composable
fun TelaFalha(detalhe: String, onContinuar: () -> Unit) {
    val context = LocalContext.current
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.falha_titulo), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.falha_texto), style = MaterialTheme.typography.bodyMedium)
            SelectionContainer(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(detalhe, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, detalhe)
                    context.startActivity(Intent.createChooser(envio, null))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.falha_compartilhar)) }
            OutlinedButton(onClick = onContinuar, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.falha_continuar))
            }
        }
    }
}
