package de.arqueirover.obranobolso.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.BaseEncastres
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Base de encastres: estado da cópia local e atualização manual. */
@Composable
fun BaseDeDados() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var versao by remember { mutableIntStateOf(0) }
    var ocupado by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<Int?>(null) }
    var estado by remember { mutableStateOf<Pair<Int, Long?>>(0 to null) }
    LaunchedEffect(versao) {
        estado = withContext(Dispatchers.IO) { BaseEncastres.total(context) to BaseEncastres.atualizadaEm(context) }
    }
    val quando = estado.second
    Text(
        if (quando == null) stringResource(R.string.base_nunca)
        else stringResource(R.string.base_estado, estado.first, DateUtils.formatDateTime(context, quando, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME))
    )
    Text(stringResource(R.string.base_explicacao), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedButton(
        enabled = !ocupado,
        shape = FormaBotao,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        onClick = {
            ocupado = true
            aviso = null
            scope.launch {
                aviso = runCatching { BaseEncastres.atualizar(context, true) }
                    .fold({ R.string.base_atualizada }, { R.string.base_falha })
                versao++
                ocupado = false
            }
        },
    ) { Text(stringResource(R.string.base_atualizar)) }
    aviso?.let { Text(stringResource(it)) }
}
