package de.arqueirover.obranobolso.ui.screens

import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.atividade
import de.arqueirover.obranobolso.ui.common.MenuSuspenso
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import de.arqueirover.obranobolso.ui.common.ToastBus
import de.arqueirover.obranobolso.core.BaseEncastres
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import de.arqueirover.obranobolso.data.DocumentoEntity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.core.Catalogo
import de.arqueirover.obranobolso.core.Compartilhar
import de.arqueirover.obranobolso.core.ItemCatalogo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Clipe ao lado de Adicionar: várias fotos seguidas (em tela cheia) ou documento digitalizado em PDF. */
@Composable
fun BotaoAnexar(
    onAbrirCamera: () -> Unit,
    onDocumento: suspend (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var aberto by remember { mutableStateOf(false) }
    val semDigitalizador = stringResource(R.string.equip_sem_digitalizador)
    fun avisar(texto: String) = ToastBus.aviso(texto)

    // Digitalizador do Google: recorte, rotação e filtros (cor, cinzento, preto e branco).
    val digitalizador = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { resultado ->
        val pdf = GmsDocumentScanningResult.fromActivityResultIntent(resultado.data)?.pdf?.uri ?: return@rememberLauncherForActivityResult
        scope.launch { runCatching { onDocumento(pdf) }.onFailure { avisar(it.message.orEmpty()) } }
    }
    fun digitalizar() {
        val atividade = context.atividade() ?: return
        val opcoes = GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setGalleryImportAllowed(true)
            .setPageLimit(20)
            .build()
        GmsDocumentScanning.getClient(opcoes).getStartScanIntent(atividade)
            .addOnSuccessListener { digitalizador.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { avisar(semDigitalizador) }
    }

    Box {
        OutlinedIconButton(
            onClick = { aberto = true },
            shape = FormaBotao,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(Icones.Clipe, contentDescription = stringResource(R.string.anexo_anexar))
        }
        MenuSuspenso(expanded = aberto, onDismissRequest = { aberto = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.anexo_tirar_fotos)) },
                leadingIcon = { Icon(Icones.Camera, contentDescription = null) },
                onClick = {
                    aberto = false
                    onAbrirCamera()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.anexo_digitalizar)) },
                leadingIcon = { Icon(Icones.Digitalizar, contentDescription = null) },
                onClick = { aberto = false; digitalizar() },
            )
        }
    }
}

/** Nome editável do equipamento, com sugestões ao vivo da base, leitura OCR da etiqueta e catálogo completo. */
@Composable
fun CampoEquipamento(
    nome: String,
    onNomeLido: (String) -> Unit,
    onReconhecido: (ItemCatalogo) -> Unit,
    onFoto: suspend (File) -> Unit,
    onProcurar: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lista by remember { mutableStateOf<List<ItemCatalogo>>(emptyList()) }
    var aviso by remember { mutableStateOf("") }
    var lendo by rememberSaveable { mutableStateOf(false) }
    var mostrarSugestoes by remember { mutableStateOf(false) }

    val msgReconhecido = stringResource(R.string.etiqueta_reconhecido)

    LaunchedEffect(Unit) {
        lista = withContext(Dispatchers.IO) { BaseEncastres.ler(context) }
    }

    val sugestoes = remember(nome, lista) {
        val termo = nome.trim()
        if (termo.length < 2) emptyList() else Catalogo.filtrar(lista, termo).take(6)
    }

    fun guardar(foto: File?) {
        foto ?: return
        scope.launch { runCatching { onFoto(foto) }.onFailure { aviso = it.message.orEmpty() } }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = nome,
                onValueChange = { novo ->
                    onNomeLido(novo.take(200))
                    mostrarSugestoes = novo.trim().length >= 2
                },
                singleLine = true,
                label = { Text(stringResource(R.string.equip_nome)) },
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(onClick = { lendo = true }, shape = FormaBotao, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
                Icon(Icones.LerTexto, contentDescription = stringResource(R.string.equip_ler_nome))
            }
            FilledTonalIconButton(onClick = onProcurar, shape = FormaBotao, modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)) {
                Icon(Icones.Busca, contentDescription = stringResource(R.string.catalogo_procurar))
            }
        }
        if (mostrarSugestoes && sugestoes.isNotEmpty()) {
            androidx.compose.material3.Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    sugestoes.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    mostrarSugestoes = false
                                    onReconhecido(item)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(item.nome, style = MaterialTheme.typography.bodyMedium)
                            val sub = listOf(item.marca, item.modelo, item.medida, item.referencia)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    if (aviso.isNotEmpty()) Text(aviso, color = MaterialTheme.colorScheme.error)

    if (lendo) CameraEtiqueta(
        lista = lista,
        onReconhecido = { item, foto ->
            lendo = false
            onReconhecido(item)
            ToastBus.sucesso(msgReconhecido.replace("{nome}", item.nome))
            guardar(foto)
        },
        onTexto = { texto, foto ->
            lendo = false
            onNomeLido(texto)
            guardar(foto)
        },
        onFechar = { lendo = false },
    )
}

/**
 * PDFs digitalizados da obra: tocar abre; o botão ao lado envia.
 * [filtro] escolhe quais mostrar (padrão: os da obra, sem equipamento e sem ser projeto em obra).
 */
@Composable
fun ListaDocumentos(
    obraId: String,
    filtro: (DocumentoEntity) -> Boolean = { it.equipamentoId == null && it.tipo.isEmpty() },
) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.obter(context).documentoDao() }
    val todos by remember(obraId) { dao.observar(obraId) }.collectAsState(initial = emptyList())
    val documentos = todos.filter(filtro)

    // Em grelha, como as fotos.
    documentos.withIndex().chunked(3).forEach { linha ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            linha.forEach { (i, d) ->
                val numero = documentos.size - i
                Column(Modifier.weight(1f)) {
                    MiniaturaDocumento(d, "PDF $numero")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PDF $numero", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = {
                            Compartilhar.copiaDeArquivo(context, d.caminhoLocal, "documento_$numero")?.let { Compartilhar.enviar(context, listOf(it)) }
                        }) { Icon(Icones.Partilhar, contentDescription = stringResource(R.string.equip_enviar)) }
                    }
                }
            }
            repeat(3 - linha.size) { Box(Modifier.weight(1f)) }
        }
    }
}

/**
 * Contagem do que o equipamento tem: "1 foto", "3 fotos"; havendo algum PDF, tudo conta como
 * anexo ("1 anexo", "2 anexos" para uma foto e um PDF).
 */
@Composable
fun rotuloAnexosEquipamento(fotos: Int, documentos: Int): String {
    val total = fotos + documentos
    val chave = when {
        documentos == 0 && total == 1 -> R.string.equip_qtd_foto_um
        documentos == 0 -> R.string.equip_qtd_fotos
        total == 1 -> R.string.equip_qtd_anexo_um
        else -> R.string.equip_qtd_anexos
    }
    return stringResource(chave).replace("{n}", "$total")
}

/** Abre o documento (PDF ou o e-mail anexado no PC) na app certa do aparelho. */
fun abrirDocumento(context: Context, caminho: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(caminho))
    val pedido = Intent(Intent.ACTION_VIEW).setDataAndType(uri, de.arqueirover.obranobolso.core.Compartilhar.tipoMime(listOf(File(caminho)))).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(pedido, null)) }
}

/** Miniatura quadrada da primeira página do PDF, como uma foto; tocar abre o documento. */
@Composable
fun MiniaturaDocumento(d: DocumentoEntity, rotulo: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var imagem by remember(d.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(d.id) { imagem = withContext(Dispatchers.IO) { miniaturaPdf(d.caminhoLocal) } }
    Box(
        modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClickLabel = rotulo) { abrirDocumento(context, d.caminhoLocal) },
        contentAlignment = Alignment.Center,
    ) {
        imagem?.let {
            Image(it.asImageBitmap(), contentDescription = rotulo, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        } ?: Icon(Icones.Pdf, contentDescription = rotulo)
        // Selo PDF no canto, para distinguir de uma foto.
        Box(
            Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 4.dp, vertical = 1.dp),
        ) { Text("PDF", color = Color.White, style = MaterialTheme.typography.labelSmall) }
    }
}

/** Primeira página em imagem pequena, sobre branco; nulo se o PDF não abrir. */
private fun miniaturaPdf(caminho: String): Bitmap? = runCatching {
    ParcelFileDescriptor.open(File(caminho), ParcelFileDescriptor.MODE_READ_ONLY).use { ficheiro ->
        PdfRenderer(ficheiro).use { leitor ->
            leitor.openPage(0).use { pagina ->
                val imagem = Bitmap.createBitmap(320, (320L * pagina.height / pagina.width).toInt().coerceIn(1, 1280), Bitmap.Config.ARGB_8888)
                imagem.eraseColor(android.graphics.Color.WHITE)
                pagina.render(imagem, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                imagem
            }
        }
    }
}.getOrNull()
