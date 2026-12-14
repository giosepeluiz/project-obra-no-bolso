package de.arqueirover.obranobolso.ui.telas

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.dados.AppDatabase
import de.arqueirover.obranobolso.dados.ItensObra
import de.arqueirover.obranobolso.dados.CategoriaEquipamentoEntity
import de.arqueirover.obranobolso.dados.ObraEntity
import de.arqueirover.obranobolso.nucleo.ObraRepository
import de.arqueirover.obranobolso.nucleo.RegrasLocal
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetalheObraScreen(
    obraId: String,
    db: AppDatabase,
    repository: ObraRepository,
    onVoltar: () -> Unit,
    onAbrirCamera: (contextoFoto: String) -> Unit,
    usarJxl: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val obras by db.obraDao().observarAtivas().collectAsState(initial = emptyList())
    val obra = obras.firstOrNull { it.id == obraId }
    val fotos by db.obraDao().observarFotos(obraId).collectAsState(initial = emptyList())
    val videos by db.obraDao().observarVideos(obraId).collectAsState(initial = emptyList())
    val notas by db.obraDao().observarNotas(obraId).collectAsState(initial = emptyList())
    val equipamentos by db.obraDao().observarEquipamentos(obraId).collectAsState(initial = emptyList())
    val categorias by db.categoriaDao().observarAtivas().collectAsState(initial = emptyList())
    val itensChecklist by db.itemChecklistDao().observarTodos().collectAsState(initial = emptyList())
    var abrirItensSheet by remember { mutableStateOf(false) }
    val apartamentos by db.obraDao().observarApartamentos(obraId).collectAsState(initial = emptyList())

    if (obra == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.comum_carregando))
        }
        return
    }

    var aba by rememberSaveable(obraId) { mutableIntStateOf(0) }
    var abrirCategoriasSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(obra.nome, maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = onVoltar, modifier = Modifier.defaultMinSize(48.dp, 48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.comum_voltar))
                }
            },
            actions = {
                if (obra.estado != "concluida") {
                    IconButton(
                        onClick = {
                            scope.launch {
                                db.obraDao().salvar(
                                    obra.copy(
                                        estado = "concluida",
                                        concluidaEm = RegrasLocal.agoraIsoUtc(),
                                        atualizadoEm = RegrasLocal.agoraIsoUtc(),
                                    )
                                )
                            }
                        },
                        modifier = Modifier.defaultMinSize(48.dp, 48.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.retificacao_concluir))
                    }
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            repository.moverObraParaLixeira(obra)
                            onVoltar()
                        }
                    },
                    modifier = Modifier.defaultMinSize(48.dp, 48.dp),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.retificacao_mover_lixeira))
                }
            },
        )

        val abas = buildList {
            add(stringResource(R.string.aba_fotos))
            add(stringResource(R.string.aba_acesso_obra))
            add(stringResource(R.string.aba_notas))
            add(stringResource(R.string.aba_equipamentos))
            add(stringResource(R.string.aba_itens))
            add(stringResource(R.string.aba_conferencia))
            add(stringResource(R.string.aba_localizacao))
            if (obra.tipo == "predio") add(stringResource(R.string.aba_predio))
        }

        ScrollableTabRow(selectedTabIndex = aba.coerceIn(0, abas.lastIndex)) {
            abas.forEachIndexed { idx, titulo ->
                Tab(selected = aba == idx, onClick = { aba = idx }, text = { Text(titulo) })
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (aba) {
                0 -> {
                    Button(
                        onClick = { onAbrirCamera("obra") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 54.dp),
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                        Text(" ${stringResource(R.string.camera_tirar_sequencia)}")
                    }
                    val fotosObra = fotos.filter { it.contexto != "acesso_obra" }
                    if (fotosObra.isEmpty()) {
                        Text(stringResource(R.string.fotos_vazio), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        fotosObra.forEach { f ->
                            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(File(f.caminhoLocal).name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${f.formato.uppercase()} · ${f.bytes / 1024} KB · ${f.capturadaEm}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { scope.launch { repository.moverFotoParaLixeira(f, obra.nome) } },
                                        modifier = Modifier.defaultMinSize(48.dp, 48.dp),
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.comum_excluir))
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Acesso à obra: Fotos + Vídeo comprimido com Silenciar áudio + Nota-ponteiro
                    var mutarAudio by remember { mutableStateOf(true) }
                    var progressoVideo by remember { mutableIntStateOf(0) }
                    var comprimindoVideo by remember { mutableStateOf(false) }
                    var notaAcesso by remember { mutableStateOf("") }

                    val seletorVideo = rememberLauncherForActivityResult(
                        ActivityResultContracts.GetContent()
                    ) { uri ->
                        if (uri != null) {
                            scope.launch {
                                comprimindoVideo = true
                                progressoVideo = 0
                                runCatching {
                                    repository.anexarVideoAcessoComprimido(obra.id, uri, mutarAudio) {
                                        progressoVideo = it
                                    }
                                }
                                comprimindoVideo = false
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.acesso_mutar_audio), modifier = Modifier.weight(1f))
                        Switch(checked = mutarAudio, onCheckedChange = { mutarAudio = it })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onAbrirCamera("acesso_obra") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) { Text(stringResource(R.string.acesso_fotos)) }
                        Button(
                            onClick = { seletorVideo.launch("video/*") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
                            Text(" ${stringResource(R.string.acesso_gravar_video)}")
                        }
                    }

                    if (comprimindoVideo) {
                        LinearProgressIndicator(
                            progress = { progressoVideo / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    OutlinedTextField(
                        value = notaAcesso,
                        onValueChange = { notaAcesso = it },
                        label = { Text(stringResource(R.string.acesso_nota_ponteiro)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = notaAcesso.isNotBlank(),
                        onClick = {
                            val txt = notaAcesso
                            notaAcesso = ""
                            scope.launch { repository.adicionarNota(obra.id, "nota", txt, true) }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) { Text(stringResource(R.string.comum_adicionar)) }

                    videos.forEach { v ->
                        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(File(v.caminhoLocal).name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${v.bytes / 1024} KB · ${if (v.audioMutado) stringResource(R.string.acesso_mutar_audio) else "Audio"} · ${v.criadoEm}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }

                2 -> {
                    // Notas + Ponteiro Acesso à obra + Desenho com dupla confirmação
                    var notaTxt by remember { mutableStateOf("") }
                    var abrirDesenho by remember { mutableStateOf(false) }

                    OutlinedTextField(
                        value = notaTxt,
                        onValueChange = { notaTxt = it },
                        label = { Text(stringResource(R.string.notas_placeholder)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = notaTxt.isNotBlank(),
                            onClick = {
                                val t = notaTxt
                                notaTxt = ""
                                scope.launch { repository.adicionarNota(obra.id, "nota", t, false) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) { Text(stringResource(R.string.notas_adicionar)) }
                        OutlinedButton(
                            onClick = { abrirDesenho = !abrirDesenho },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) { Text(stringResource(R.string.aba_desenho)) }
                    }

                    // O texto digitado vira o título da gravação.
                    GravadorNota(obra.id) { tipo, arquivo ->
                        val titulo = notaTxt
                        notaTxt = ""
                        scope.launch { repository.salvarNotaMidia(obra.id, tipo, titulo, arquivo) }
                    }

                    if (abrirDesenho) {
                        CanvasDesenhoAndroid(
                            onSalvar = { titulo, bytes, quad ->
                                scope.launch { repository.salvarNotaDesenho(obra.id, titulo, bytes, quad) }
                                abrirDesenho = false
                            }
                        )
                    }

                    notas.forEach { n ->
                        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (n.origem == "acesso_obra") {
                                    Text(
                                        text = stringResource(R.string.notas_ponteiro_acesso),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    n.texto.ifEmpty {
                                        stringResource(if (n.tipo == "video") R.string.notas_gravacao_video else R.string.notas_gravacao_audio)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                n.midiaCaminho?.let { TocadorNota(n.tipo, it) }
                                Text(n.criadaEm, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                3 -> {
                    // Equipamentos + Gerenciar categorias CRUD
                    var catSel by remember { mutableStateOf(categorias.firstOrNull()?.id ?: "placa") }
                    var marca by remember { mutableStateOf("") }
                    var modelo by remember { mutableStateOf("") }
                    var nomeEq by rememberSaveable { mutableStateOf("") }
                    var medida by remember { mutableStateOf("") }

                    OutlinedButton(
                        onClick = { abrirCategoriasSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) { Text(stringResource(R.string.equipamentos_gerenciar_categorias)) }

                    CampoEquipamento(
                        nome = nomeEq,
                        onNome = { nomeEq = it },
                        onEscolhido = {
                            marca = it.marca
                            modelo = it.modelo
                        },
                        onFoto = { repository.registrarFotoJpeg(obra.id, "equipamento", it, usarJxl) },
                    )
                    OutlinedTextField(value = marca, onValueChange = { marca = it }, label = { Text(stringResource(R.string.equipamentos_marca)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = modelo, onValueChange = { modelo = it }, label = { Text(stringResource(R.string.equipamentos_modelo)) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = medida, onValueChange = { medida = it }, label = { Text(stringResource(R.string.equipamentos_medida_corte_cm)) }, modifier = Modifier.fillMaxWidth())

                    Button(
                        onClick = {
                            val rot = categorias.firstOrNull { it.id == catSel }?.rotulo ?: catSel
                            // Texto livre fora da lista não se perde: vira o modelo.
                            val marcaFinal = marca
                            val modeloFinal = modelo.ifBlank { nomeEq.removePrefix(marca).trim() }
                            val medidaFinal = medida
                            scope.launch {
                                repository.salvarEquipamento(obra.id, catSel, rot, marcaFinal, modeloFinal, medidaFinal, false, "")
                            }
                            nomeEq = ""
                            marca = ""
                            modelo = ""
                            medida = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp),
                    ) { Text(stringResource(R.string.equipamentos_adicionar)) }

                    equipamentos.forEach { eq ->
                        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${eq.rotulo} · ${eq.marca} ${eq.modelo}", fontWeight = FontWeight.SemiBold)
                                if (eq.medidaCorteCm.isNotBlank()) Text("${eq.medidaCorteCm} cm")
                                Text(eq.criadoEm, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                4 -> {
                    val tomada = equipamentos.firstOrNull { it.categoriaId == "tomada-bancada" }
                    ItensObraAba(
                        itens = ItensObra(obra.itensJson),
                        lista = itensChecklist,
                        onGerenciar = { abrirItensSheet = true },
                        tomada = tomada,
                        fotos = fotos.filter { it.contexto == "equipamento" },
                        onResponder = { id, r -> scope.launch { repository.responderItem(obra.id, id, r) } },
                        onModelo = { eq, modelo -> scope.launch { repository.atualizarModeloEquipamento(eq.id, modelo) } },
                        onFotografar = { onAbrirCamera("equipamento") },
                    )
                }

                5 -> {
                    // Conferência antes de sair
                    val itens = listOf(
                        stringResource(R.string.conferencia_regua) to obra.conferenciaRegua,
                        stringResource(R.string.conferencia_centros) to obra.conferenciaCentros,
                        stringResource(R.string.conferencia_rt_forra) to obra.conferenciaRtForra,
                        stringResource(R.string.conferencia_equipamentos) to obra.conferenciaEquipamentos,
                        stringResource(R.string.conferencia_acesso) to obra.conferenciaAcesso,
                        stringResource(R.string.conferencia_solicitar) to obra.conferenciaSolicitar,
                    )
                    itens.forEachIndexed { idx, (lbl, atual) ->
                        Text(lbl, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("sim" to R.string.conferencia_sim, "falta" to R.string.conferencia_falta, "na" to R.string.conferencia_na).forEach { (v, resId) ->
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val upd = when (idx) {
                                                0 -> obra.copy(conferenciaRegua = v)
                                                1 -> obra.copy(conferenciaCentros = v)
                                                2 -> obra.copy(conferenciaRtForra = v)
                                                3 -> obra.copy(conferenciaEquipamentos = v)
                                                4 -> obra.copy(conferenciaAcesso = v)
                                                else -> obra.copy(conferenciaSolicitar = v)
                                            }.copy(atualizadoEm = RegrasLocal.agoraIsoUtc())
                                            db.obraDao().salvar(upd)
                                        }
                                    },
                                    border = BorderStroke(if (atual == v) 2.dp else 1.dp, if (atual == v) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp),
                                ) { Text(stringResource(resId)) }
                            }
                        }
                    }
                }

                6 -> {
                    // Localização da obra com aviso da rua + T-033
                    var entrada by remember { mutableStateOf("") }
                    Text(stringResource(R.string.localizacao_aviso_rua), style = MaterialTheme.typography.bodyMedium)
                    obra.localizacaoLink?.let { link ->
                        Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(link, style = MaterialTheme.typography.bodySmall)
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                        }
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) {
                                    Icon(Icons.Rounded.Map, contentDescription = null)
                                    Text(" ${stringResource(R.string.localizacao_abrir_mapa)}")
                                }
                            }
                        }
                    }
                    obra.localizacaoAviso?.let { aviso ->
                        Text(aviso, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = entrada,
                        onValueChange = { entrada = it },
                        label = { Text(stringResource(R.string.localizacao_colar_link)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = entrada.isNotBlank(),
                        onClick = {
                            val e = entrada
                            entrada = ""
                            scope.launch { repository.atualizarLocalizacao(obra, e) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) { Text(stringResource(R.string.comum_salvar)) }
                }

                7 -> {
                    // Apartamentos de Prédio ordenados naturalmente
                    var aptNome by remember { mutableStateOf("") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = aptNome,
                            onValueChange = { aptNome = it },
                            label = { Text(stringResource(R.string.predio_apartamento_placeholder)) },
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = aptNome.isNotBlank(),
                            onClick = {
                                val n = aptNome
                                aptNome = ""
                                scope.launch { repository.adicionarApartamento(obra.id, n) }
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) { Text(stringResource(R.string.comum_adicionar)) }
                    }
                    apartamentos
                        .sortedWith(compareBy({ RegrasLocal.chaveOrdemApartamento(it.nome).first }, { RegrasLocal.chaveOrdemApartamento(it.nome).second }, { RegrasLocal.chaveOrdemApartamento(it.nome).third }))
                        .forEach { apt ->
                            Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                Text(apt.nome, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold)
                            }
                        }
                }
            }
        }
    }

    if (abrirItensSheet) {
        val linhas = itensChecklist.filter { it.excluidoEm == null }
            .map { LinhaGerenciador(it.id, nomeDoItem(it), it.grupo) }
        GerenciarCategoriasSheet(
            categorias = linhas,
            onFechar = { abrirItensSheet = false },
            onAdicionar = { r, g, t -> scope.launch { repository.adicionarItem(r, g, t) } },
            onEditar = { id, r, g ->
                val atual = linhas.firstOrNull { it.id == id }?.rotulo.orEmpty()
                scope.launch { repository.editarItem(id, atual, r, g) }
            },
            onExcluir = { id -> scope.launch { repository.excluirItem(id) } },
            onRestaurarPadroes = { scope.launch { repository.restaurarItensPadrao() } },
            titulo = R.string.itens_gerenciar,
            rotuloNovo = R.string.itens_novo,
            rotuloRestaurar = R.string.itens_restaurar,
            tituloEditar = R.string.itens_editar,
            tituloExcluir = R.string.itens_excluir,
            perguntaExcluir = R.string.itens_confirmar_excluir,
            grupos = listOf(
                "bancada" to stringResource(R.string.itens_bancada),
                "logistica" to stringResource(R.string.itens_logistica),
            ),
            tipos = listOf(
                "simNao" to stringResource(R.string.itens_tipo_simNao),
                "lado" to stringResource(R.string.itens_tipo_lado),
                "nivel" to stringResource(R.string.itens_tipo_nivel),
            ),
        )
    }

    if (abrirCategoriasSheet) {
        GerenciarCategoriasSheet(
            categorias = categorias.map { LinhaGerenciador(it.id, it.rotulo, it.grupo) },
            onFechar = { abrirCategoriasSheet = false },
            onAdicionar = { r, g, _ -> scope.launch { repository.adicionarCategoria(r, g) } },
            onEditar = { id, r, g -> scope.launch { repository.editarCategoria(id, r, g) } },
            onExcluir = { id -> scope.launch { repository.excluirCategoria(id) } },
            onRestaurarPadroes = { scope.launch { repository.restaurarCategoriasPadrao() } },
        )
    }
}

@Composable
private fun CanvasDesenhoAndroid(
    onSalvar: (titulo: String, pngBytes: ByteArray, quadriculado: Boolean) -> Unit,
) {
    var titulo by remember { mutableStateOf("") }
    var quadriculado by remember { mutableStateOf(true) }
    var confirmarLimpar by remember { mutableStateOf(false) }
    val tracos = remember { mutableStateListOf<List<Offset>>() }
    var atual by remember { mutableStateOf<List<Offset>>(emptyList()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = titulo,
            onValueChange = { titulo = it },
            label = { Text(stringResource(R.string.desenho_titulo_campo)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
            Checkbox(checked = quadriculado, onCheckedChange = { quadriculado = it })
            Text(stringResource(R.string.desenho_quadriculado))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(Color.White, RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p -> atual = listOf(p) },
                        onDrag = { change, _ -> atual = atual + change.position },
                        onDragEnd = {
                            if (atual.isNotEmpty()) tracos.add(atual)
                            atual = emptyList()
                        },
                    )
                },
        ) {
            if (quadriculado) {
                var x = 36f
                while (x < size.width) {
                    drawLine(Color(0x221F3A5F), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += 36f
                }
                var y = 36f
                while (y < size.height) {
                    drawLine(Color(0x221F3A5F), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += 36f
                }
            }
            (tracos + listOf(atual)).forEach { pts ->
                if (pts.size >= 2) {
                    val p = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(p, Color(0xFF15191E), style = Stroke(width = 6f, cap = StrokeCap.Round))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (confirmarLimpar) {
                        tracos.clear()
                        confirmarLimpar = false
                    } else {
                        confirmarLimpar = true
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    if (confirmarLimpar) {
                        stringResource(R.string.comum_confirmar)
                    } else {
                        stringResource(R.string.notas_limpar_desenho)
                    }
                )
            }
            Button(
                onClick = {
                    val bmp = Bitmap.createBitmap(400, 220, Bitmap.Config.ARGB_8888)
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                    onSalvar(titulo, baos.toByteArray(), quadriculado)
                },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp),
            ) { Text(stringResource(R.string.desenho_salvar)) }
        }
    }
}

/** Linha do gerenciador, comum a categorias e itens do checklist. */
private data class LinhaGerenciador(val id: String, val rotulo: String, val grupo: String)

/** Escolha única em botões empilhados; sem opções, não desenha nada. */
@Composable
private fun Escolhas(opcoes: List<Pair<String, String>>, valor: String, onEscolher: (String) -> Unit) {
    opcoes.forEach { (v, nome) ->
        OutlinedButton(
            onClick = { onEscolher(v) },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) { Text((if (v == valor) "✓ " else "") + nome) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GerenciarCategoriasSheet(
    categorias: List<LinhaGerenciador>,
    onFechar: () -> Unit,
    onAdicionar: (rotulo: String, grupo: String, tipo: String) -> Unit,
    onEditar: (String, String, String) -> Unit,
    onExcluir: (String) -> Unit,
    onRestaurarPadroes: () -> Unit,
    titulo: Int = R.string.equipamentos_gerenciar_categorias,
    rotuloNovo: Int = R.string.equipamentos_nova_categoria,
    tituloEditar: Int = R.string.equipamentos_editar_categoria,
    tituloExcluir: Int = R.string.equipamentos_excluir_categoria,
    perguntaExcluir: Int = R.string.equipamentos_confirmar_excluir_cat,
    rotuloRestaurar: Int = R.string.equipamentos_restaurar_padroes,
    grupos: List<Pair<String, String>> = emptyList(),
    tipos: List<Pair<String, String>> = emptyList(),
) {
    var novoTipo by remember { mutableStateOf("simNao") }
    var editGrupo by remember { mutableStateOf("") }
    var novoRotulo by remember { mutableStateOf("") }
    var novoGrupo by remember { mutableStateOf(grupos.firstOrNull()?.first ?: "Cozinha") }
    var editId by remember { mutableStateOf<String?>(null) }
    var editRotulo by remember { mutableStateOf("") }
    var excluirId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onFechar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(titulo), style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = novoRotulo,
                    onValueChange = { novoRotulo = it },
                    label = { Text(stringResource(rotuloNovo)) },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = novoRotulo.isNotBlank(),
                    onClick = {
                        onAdicionar(novoRotulo, novoGrupo, novoTipo)
                        novoRotulo = ""
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.comum_adicionar)) }
            }

            Escolhas(grupos, novoGrupo) { novoGrupo = it }
            Escolhas(tipos, novoTipo) { novoTipo = it }

            categorias.forEach { cat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val grupo = grupos.firstOrNull { it.first == cat.grupo }?.second ?: cat.grupo
                    Text("${cat.rotulo} ($grupo)", modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            editId = cat.id
                            editRotulo = cat.rotulo
                            editGrupo = cat.grupo
                        },
                        modifier = Modifier.defaultMinSize(48.dp, 48.dp),
                    ) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(tituloEditar)) }
                    IconButton(
                        onClick = { excluirId = cat.id },
                        modifier = Modifier.defaultMinSize(48.dp, 48.dp),
                    ) { Icon(Icons.Rounded.Delete, contentDescription = stringResource(tituloExcluir)) }
                }
            }

            OutlinedButton(
                onClick = onRestaurarPadroes,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
            ) { Text(stringResource(rotuloRestaurar)) }
        }
    }

    editId?.let { id ->
        AlertDialog(
            onDismissRequest = { editId = null },
            title = { Text(stringResource(tituloEditar)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editRotulo, onValueChange = { editRotulo = it }, singleLine = true)
                    Escolhas(grupos, editGrupo) { editGrupo = it }
                }
            },
            confirmButton = {
                Button(
                    enabled = editRotulo.isNotBlank(),
                    onClick = {
                        onEditar(id, editRotulo, editGrupo)
                        editId = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.comum_salvar)) }
            },
            dismissButton = {
                TextButton(onClick = { editId = null }) { Text(stringResource(R.string.comum_cancelar)) }
            },
        )
    }

    excluirId?.let { id ->
        AlertDialog(
            onDismissRequest = { excluirId = null },
            title = { Text(stringResource(tituloExcluir)) },
            text = { Text(stringResource(perguntaExcluir)) },
            confirmButton = {
                Button(
                    onClick = {
                        onExcluir(id)
                        excluirId = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.comum_confirmar)) }
            },
            dismissButton = {
                TextButton(onClick = { excluirId = null }) { Text(stringResource(R.string.comum_cancelar)) }
            },
        )
    }
}
