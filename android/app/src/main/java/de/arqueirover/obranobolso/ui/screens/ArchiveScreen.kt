package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.ui.common.Vazio

/** Obras arquivadas: ficam 15 dias antes de irem para a Lixeira. */
@Composable
fun ArquivoScreen(obras: List<ObraEntity>, diasNaLista: Long?, onDesarquivar: (ObraEntity) -> Unit) {
    var pedido by remember { mutableStateOf<ObraEntity?>(null) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.arquivo_titulo), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.arquivo_explicacao), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (obras.isEmpty()) {
            Vazio(Icons.Rounded.Archive, stringResource(R.string.arquivo_vazio), Modifier.weight(1f))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(obras, key = { it.id }) { obra ->
                    Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(obra.nome, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.arquivo_vai_para_lixeira, RegrasLocal.diasAteLixeira(obra.cicloEm, diasNaLista = diasNaLista, arquivadaEm = obra.arquivadaEm).toInt()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(onClick = { pedido = obra }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                Icon(Icons.Rounded.Unarchive, contentDescription = stringResource(R.string.arquivo_desarquivar))
                            }
                        }
                    }
                }
            }
        }
    }
    pedido?.let { obra ->
        Confirmacao(stringResource(R.string.arquivo_confirmar, obra.nome), onConfirmar = { onDesarquivar(obra) }, onFechar = { pedido = null })
    }
}
