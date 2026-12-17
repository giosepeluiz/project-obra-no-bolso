package de.arqueirover.obranobolso.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.ui.common.CampoAutomatico

/** Melhor fonte de localização ligada no aparelho, sem serviços de terceiros no app. */
private fun fonte(gerente: LocationManager): String? {
    val preferidas = buildList {
        if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }
    return preferidas.firstOrNull { runCatching { gerente.isProviderEnabled(it) }.getOrDefault(false) }
}

private fun temPermissao(context: Context) = listOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
).any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

class CapturaGps(val buscando: Boolean, val falha: Boolean, val capturar: () -> Unit)

/** Uma leitura da posição, pedindo a permissão quando preciso. */
@Composable
fun rememberCapturaGps(onGps: (Double, Double) -> Unit): CapturaGps {
    val context = LocalContext.current
    val entregar by rememberUpdatedState(onGps)
    var buscando by remember { mutableStateOf(false) }
    var falha by remember { mutableStateOf(false) }

    fun ler() {
        val gerente = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provedor = fonte(gerente)
        if (provedor == null) {
            falha = true
            return
        }
        buscando = true
        falha = false
        try {
            LocationManagerCompat.getCurrentLocation(gerente, provedor, CancellationSignal(), ContextCompat.getMainExecutor(context)) { l: Location? ->
                buscando = false
                if (l == null) falha = true else entregar(l.latitude, l.longitude)
            }
        } catch (_: SecurityException) {
            buscando = false
            falha = true
        }
    }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.any { ok -> ok }) ler() else falha = true
    }

    return CapturaGps(buscando, falha) {
        if (temPermissao(context)) {
            ler()
        } else {
            pedir.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}

/** Localização da obra: captura pelo GPS ou link colado (grava sozinho). */
@Composable
fun CartaoLocalizacao(obra: ObraEntity, onGps: (Double, Double) -> Unit, onLink: (String) -> Unit, onLimpar: () -> Unit) {
    val context = LocalContext.current
    val gps = rememberCapturaGps(onGps)
    val link = obra.localizacaoLink?.takeIf { it.isNotBlank() }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.localizacao_titulo), style = MaterialTheme.typography.titleMedium)
            if (link != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        enabled = !gps.buscando,
                        shape = FormaBotao,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                        onClick = gps.capturar,
                    ) {
                        if (gps.buscando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.MyLocation, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.localizacao_capturar_novamente))
                    }
                    FilledTonalIconButton(
                        onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } },
                        shape = FormaBotao,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = stringResource(R.string.localizacao_abrir_mapa))
                    }
                    FilledTonalIconButton(
                        onClick = onLimpar,
                        shape = FormaBotao,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.comum_excluir))
                    }
                }
            } else {
                CampoAutomatico(stringResource(R.string.localizacao_colar_link), "", 2000, { if (it.isNotEmpty()) onLink(it) })
                Button(
                    enabled = !gps.buscando,
                    shape = FormaBotao,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    onClick = gps.capturar,
                ) {
                    if (gps.buscando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.MyLocation, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.localizacao_capturar_agora))
                }
            }
            if (gps.falha) Text(stringResource(R.string.localizacao_falhou), color = MaterialTheme.colorScheme.error)
            obra.localizacaoAviso?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
