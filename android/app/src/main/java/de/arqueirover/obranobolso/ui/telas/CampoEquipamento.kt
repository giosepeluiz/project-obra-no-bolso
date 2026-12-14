package de.arqueirover.obranobolso.ui.telas

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.nucleo.Catalogo
import de.arqueirover.obranobolso.nucleo.ItemCatalogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val ARQUIVO = "catalogo_equipamentos.txt"

/**
 * Nome do equipamento: texto livre, com sugestões da lista importada e leitura de uma foto.
 * A foto tirada é sempre entregue a [onFoto], para ficar guardada na obra.
 */
@Composable
fun CampoEquipamento(
    nome: String,
    onNome: (String) -> Unit,
    onEscolhido: (ItemCatalogo) -> Unit,
    onFoto: suspend (File) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nomeAtual by rememberUpdatedState(nome)
    var lista by remember { mutableStateOf<List<ItemCatalogo>>(emptyList()) }
    var aviso by remember { mutableStateOf("") }
    var lido by remember { mutableStateOf("") }
    var pendente by rememberSaveable { mutableStateOf<String?>(null) }

    val naoReconhecido = stringResource(R.string.catalogo_nao_reconhecido)
    val importada = stringResource(R.string.catalogo_importada)
    val invalida = stringResource(R.string.catalogo_invalida)
    val semCamera = stringResource(R.string.notas_erro_midia)
    val guardado = File(context.filesDir, ARQUIVO)

    LaunchedEffect(Unit) {
        lista = withContext(Dispatchers.IO) { if (guardado.isFile) Catalogo.ler(guardado.readText()) else emptyList() }
    }

    fun escolher(item: ItemCatalogo) {
        onNome(item.nome)
        onEscolhido(item)
    }

    fun analisar(foto: File) {
        fun guardar() = scope.launch { runCatching { onFoto(foto) }.onFailure { aviso = it.message.orEmpty() } }
        fun falhou() {
            aviso = naoReconhecido
            guardar()
        }
        runCatching { InputImage.fromFilePath(context, Uri.fromFile(foto)) }
            .onSuccess { imagem ->
                val leitor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                leitor.process(imagem)
                    .addOnSuccessListener { texto ->
                        val achado = Catalogo.reconhecer(lista, texto.text)
                        when {
                            achado == null -> {
                                aviso = naoReconhecido
                                lido = texto.text.take(300)
                            }
                            // Não apaga o que a pessoa já escreveu.
                            nomeAtual.isBlank() -> escolher(achado)
                            else -> lido = achado.nome
                        }
                    }
                    .addOnFailureListener { aviso = naoReconhecido }
                    // Só depois da leitura: guardar a foto converte e apaga o arquivo temporário.
                    .addOnCompleteListener {
                        leitor.close()
                        guardar()
                    }
            }
            .onFailure { falhou() }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { _ ->
        pendente?.let { caminho ->
            val foto = File(caminho)
            if (foto.length() > 0) {
                FileOutputStream(foto, true).use { it.fd.sync() }
                analisar(foto)
            } else {
                foto.delete()
            }
        }
        pendente = null
    }
    fun abrirCamera() {
        aviso = ""
        lido = ""
        val pasta = File(context.filesDir, "midia/leituras").apply { mkdirs() }
        val foto = File(pasta, "leitura_${System.currentTimeMillis()}.jpg")
        pendente = foto.absolutePath
        try {
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", foto))
        } catch (_: ActivityNotFoundException) {
            pendente = null
            aviso = semCamera
        }
    }
    val pedirCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) abrirCamera() else aviso = semCamera
    }

    val importar = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val itens = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)!!.use { entrada ->
                        val saida = java.io.ByteArrayOutputStream()
                        val bloco = ByteArray(8192)
                        while (saida.size() <= Catalogo.MAX_BYTES) {
                            val n = entrada.read(bloco)
                            if (n < 0) break
                            saida.write(bloco, 0, n)
                        }
                        saida.toByteArray()
                    }
                    require(bytes.size <= Catalogo.MAX_BYTES)
                    val texto = bytes.toString(Charsets.UTF_8)
                    Catalogo.ler(texto).also {
                        if (it.isNotEmpty()) {
                            // A lista anterior fica guardada ao lado.
                            if (guardado.isFile) guardado.copyTo(File(context.filesDir, "$ARQUIVO.anterior"), overwrite = true)
                            guardado.writeText(texto)
                        }
                    }
                }.getOrDefault(emptyList())
            }
            if (itens.isEmpty()) {
                aviso = invalida
            } else {
                lista = itens
                aviso = "$importada: ${itens.size}"
            }
        }
    }

    OutlinedTextField(
        value = nome,
        onValueChange = { onNome(it.take(200)) },
        label = { Text(stringResource(R.string.catalogo_nome)) },
        modifier = Modifier.fillMaxWidth(),
    )
    Catalogo.sugerir(lista, nome).filter { it.nome != nome }.forEach { item ->
        TextButton(onClick = { escolher(item) }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
            Text(item.nome)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                val permitida = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                if (permitida == PackageManager.PERMISSION_GRANTED) abrirCamera() else pedirCamera.launch(Manifest.permission.CAMERA)
            },
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
        ) { Text(stringResource(R.string.catalogo_ler_foto)) }
        OutlinedButton(
            onClick = { importar.launch("*/*") },
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
        ) { Text(stringResource(R.string.catalogo_importar)) }
    }
    if (aviso.isNotEmpty()) Text(aviso)
    if (lido.isNotEmpty()) {
        Text("${stringResource(R.string.catalogo_lido)}: $lido")
        TextButton(onClick = { onNome(lido.lineSequence().first()) }) { Text(stringResource(R.string.catalogo_usar)) }
    }
}
