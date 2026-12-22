package de.arqueirover.obranobolso.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import de.arqueirover.obranobolso.core.RegrasPlanilha
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.ObraRepository
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.ui.common.Vazio
import kotlinx.coroutines.launch

/** Tipo gravado no documento (e no Drive, campo "kind") para projeto em obra. */
const val TIPO_PROJETO_OBRA = "project"

/**
 * Projeto em obra: o projeto impresso que está na obra e não chegou por e-mail.
 * Digitaliza em PDF (várias páginas) e guarda como documento da obra, na pasta PROJETO DE OBRA do Drive.
 * Se a planilha tiver o link da pasta da obra no Drive (coluna LINK), mostra um atalho para ela.
 */
@Composable
fun ProjetoEmObra(
    obraId: String,
    repository: ObraRepository,
    linkPastaDrive: String = "",
    acaoExterna: String? = null,
    onAcaoConsumida: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { AppDatabase.obter(context).documentoDao() }
    val todos by remember(obraId) { dao.observar(obraId) }.collectAsState(initial = emptyList())
    val projetos = todos.filter { it.tipo == TIPO_PROJETO_OBRA }
    var ocupado by remember { mutableStateOf(false) }
    var aviso by rememberSaveable { mutableStateOf("") }
    val semDigitalizador = stringResource(R.string.equip_sem_digitalizador)
    val falha = stringResource(R.string.desenho_tecnico_falha)

    val digitalizador = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { resultado ->
        val pdf = GmsDocumentScanningResult.fromActivityResultIntent(resultado.data)?.pdf?.uri ?: return@rememberLauncherForActivityResult
        ocupado = true
        scope.launch {
            runCatching { repository.guardarDocumento(obraId, pdf, tipo = TIPO_PROJETO_OBRA) }
                .onFailure { aviso = falha }
            ocupado = false
        }
    }

    fun digitalizar() {
        aviso = ""
        val atividade = context.atividadeDoProjeto() ?: return
        val opcoes = GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setGalleryImportAllowed(true)
            .setPageLimit(30)
            .build()
        GmsDocumentScanning.getClient(opcoes).getStartScanIntent(atividade)
            .addOnSuccessListener { digitalizador.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { aviso = semDigitalizador }
    }

    LaunchedEffect(acaoExterna) {
        if (acaoExterna == null) return@LaunchedEffect
        onAcaoConsumida()
        if (!ocupado) digitalizar()
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.projeto_obra_titulo),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        if (RegrasPlanilha.linkPastaDrive(linkPastaDrive) != null) CartaoPastaDrive(linkPastaDrive)
        if (ocupado) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (aviso.isNotEmpty()) Text(aviso, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (projetos.isEmpty()) {
            Vazio(Icons.Rounded.Description, stringResource(R.string.projeto_obra_vazio))
        } else {
            ListaDocumentos(obraId) { it.tipo == TIPO_PROJETO_OBRA }
        }
    }
}

/** Atalho para a pasta da obra no Google Drive (coluna LINK da planilha). Abre no app do Drive ou no navegador. */
@Composable
private fun CartaoPastaDrive(link: String) {
    val context = LocalContext.current
    val semApp = stringResource(R.string.projeto_obra_sem_navegador)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.projeto_obra_pasta_drive), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.projeto_obra_pasta_drive_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FilledTonalButton(
                onClick = {
                    val url = RegrasPlanilha.linkPastaDrive(link) ?: return@FilledTonalButton
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        .onFailure { Toast.makeText(context, semApp, Toast.LENGTH_SHORT).show() }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.projeto_obra_abrir_drive))
            }
        }
    }
}

private tailrec fun Context.atividadeDoProjeto(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.atividadeDoProjeto()
    else -> null
}
