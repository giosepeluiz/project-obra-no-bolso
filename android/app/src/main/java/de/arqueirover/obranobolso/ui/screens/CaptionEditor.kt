package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.Legenda

/** Texto, canto, fonte, peso e tamanho da legenda de uma foto. */
@Composable
fun LegendaEditor(inicial: Legenda, onAplicar: (Legenda) -> Unit, onFechar: () -> Unit) {
    var l by remember { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(stringResource(R.string.legenda_titulo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = l.texto,
                    onValueChange = { l = l.copy(texto = it.take(Legenda.LIMITE)) },
                    label = { Text(stringResource(R.string.legenda_texto)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Triple("se", Icons.Rounded.NorthWest, R.string.legenda_canto_se),
                        Triple("sd", Icons.Rounded.NorthEast, R.string.legenda_canto_sd),
                        Triple("ie", Icons.Rounded.SouthWest, R.string.legenda_canto_ie),
                        Triple("id", Icons.Rounded.SouthEast, R.string.legenda_canto_id),
                    ).forEach { (v, icone, nome) ->
                        FilterChip(
                            selected = l.canto == v,
                            onClick = { l = l.copy(canto = v) },
                            label = { Icon(icone, contentDescription = stringResource(nome)) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("sans" to "Sans", "serif" to "Serif", "mono" to "Mono").forEach { (v, nome) ->
                        FilterChip(selected = l.fonte == v, onClick = { l = l.copy(fonte = v) }, label = { Text(nome) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        R.string.config_fonte_pequeno to "A-",
                        R.string.config_fonte_medio to "A",
                        R.string.config_fonte_grande to "A+",
                    ).forEachIndexed { i, (_, curto) ->
                        FilterChip(selected = l.tamanho == i, onClick = { l = l.copy(tamanho = i) }, label = { Text(curto) })
                    }
                    FilterChip(
                        selected = l.negrito,
                        onClick = { l = l.copy(negrito = !l.negrito) },
                        label = { Icon(Icons.Rounded.FormatBold, contentDescription = stringResource(R.string.legenda_negrito)) },
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onAplicar(l); onFechar() }) { Text(stringResource(R.string.comum_confirmar)) }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
}
