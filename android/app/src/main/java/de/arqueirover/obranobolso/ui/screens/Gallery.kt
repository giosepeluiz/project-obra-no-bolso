package de.arqueirover.obranobolso.ui.screens

import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.MenuSuspenso
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import de.arqueirover.obranobolso.ui.common.ToastBus
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import de.arqueirover.obranobolso.data.CategoriaEquipamentoEntity
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.VideoAcessoEntity
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.core.Compartilhar
import de.arqueirover.obranobolso.core.Legenda
import de.arqueirover.obranobolso.core.Midia
import de.arqueirover.obranobolso.ui.common.BotaoWhatsApp
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.SeloDrive
import de.arqueirover.obranobolso.ui.common.dataLegivel
import de.arqueirover.obranobolso.ui.common.estadoDrivePorStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O que a galeria precisa saber e fazer, igual em todas as seções. */
class AcoesGaleria(
    val visao: String, // "miniaturas" | "detalhes" | "lista"
    val onVisao: (String) -> Unit,
    val onExcluir: (List<FotoEntity>) -> Unit,
    val onLegenda: (FotoEntity, Legenda) -> Unit,
    val driveLigado: Boolean = false,
)

@Composable
private fun Miniatura(foto: FotoEntity, modifier: Modifier) {
    val context = LocalContext.current
    var imagem by remember(foto.id, foto.caminhoLocal) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(foto.id, foto.caminhoLocal) {
        imagem = withContext(Dispatchers.IO) { runCatching { Midia.miniatura(context, foto) }.getOrNull() }
    }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        imagem?.let {
            Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** Campo que abre um menu com as [opcoes] (chave e texto). O [rotulo] diz o que se está a escolher. */
@Composable
fun SeletorSuspenso(atual: String, opcoes: List<Pair<String, String>>, modifier: Modifier = Modifier, rotulo: String? = null, onEscolher: (String) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        Surface(
            shape = FormaBotao,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth().clickable { aberto = true },
        ) {
            Row(
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    rotulo?.let {
                        Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(atual, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
                Icon(Icones.Caret, contentDescription = null)
            }
        }
        MenuSuspenso(expanded = aberto, onDismissRequest = { aberto = false }) {
            opcoes.forEach { (chave, rotulo) ->
                DropdownMenuItem(text = { Text(rotulo) }, onClick = { aberto = false; onEscolher(chave) })
            }
        }
    }
}

/**
 * Galeria de fotos com três modos de ver, seleção de várias, download e Lixeira.
 * Não rola sozinha: quem a usa decide a rolagem.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Galeria(
    fotos: List<FotoEntity>,
    nomes: Map<String, String>,
    acoes: AcoesGaleria,
    videos: List<VideoAcessoEntity> = emptyList(),
    equipamentos: List<EquipamentoEntity> = emptyList(),
    categorias: List<CategoriaEquipamentoEntity> = emptyList(),
    filtroInicial: String = "todas",
    onFiltroMudou: (String) -> Unit = {},
    mostrarFiltro: Boolean = false,
    /** Texto curto sobre a miniatura (de que apartamento é a foto). */
    etiquetas: Map<String, String> = emptyMap(),
    /** Outro filtro, na mesma linha e à esquerda do tipo de foto (apartamento). */
    outroFiltro: (@Composable (Modifier) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filtroAtual by rememberSaveable(filtroInicial) { mutableStateOf(filtroInicial) }

    LaunchedEffect(filtroInicial) {
        if (filtroInicial != filtroAtual) filtroAtual = filtroInicial
    }

    val opcoesFiltro = remember(equipamentos, categorias, videos.size) {
        buildList {
            add("todas" to null as String?)
            add("obra" to null as String?)
            add("acesso" to null as String?)
            if (videos.isNotEmpty()) add("videos" to null as String?)
            val catsEquip = equipamentos.map { it.categoriaId }.distinct()
            catsEquip.forEach { catId ->
                val rotulo = categorias.firstOrNull { it.id == catId }?.rotulo
                    ?: equipamentos.firstOrNull { it.categoriaId == catId }?.rotulo
                    ?: catId
                add("eq:$catId" to rotulo)
            }
        }
    }

    val fotosFiltradas = remember(fotos, filtroAtual, equipamentos) {
        when {
            filtroAtual == "todas" -> fotos
            filtroAtual == "obra" -> fotos.filter {
                it.contexto != "acesso_obra" && it.contexto != "equipamento" && it.equipamentoId == null
            }
            filtroAtual == "acesso" -> fotos.filter { it.contexto == "acesso_obra" }
            filtroAtual == "videos" -> emptyList()
            filtroAtual.startsWith("eq:") -> {
                val catId = filtroAtual.removePrefix("eq:")
                val idsCat = equipamentos.filter { it.categoriaId == catId }.map { it.id }.toSet()
                val unicaCategoria = equipamentos.map { it.categoriaId }.distinct().size == 1
                fotos.filter { f ->
                    f.equipamentoId in idsCat || (f.equipamentoId == null && f.contexto == "equipamento" && unicaCategoria)
                }
            }
            else -> fotos
        }
    }
    val videosFiltrados = remember(videos, filtroAtual) {
        if (filtroAtual == "todas" || filtroAtual == "acesso" || filtroAtual == "videos") videos else emptyList()
    }

    var marcadas by rememberSaveable { mutableStateOf(listOf<String>()) }
    var aberta by rememberSaveable { mutableStateOf<String?>(null) }
    var excluir by remember { mutableStateOf<List<FotoEntity>>(emptyList()) }
    var aBaixar by remember { mutableStateOf<List<FotoEntity>>(emptyList()) }
    val selecao = fotosFiltradas.filter { it.id in marcadas }
    var escolhendo by rememberSaveable { mutableStateOf(false) }
    val selecionando = escolhendo || selecao.isNotEmpty()
    fun sair() {
        marcadas = emptyList()
        escolhendo = false
    }

    val salvas = stringResource(R.string.galeria_salvas)
    val semPermissao = stringResource(R.string.galeria_erro_salvar)
    fun gravar(lista: List<FotoEntity>) = scope.launch {
        val n = withContext(Dispatchers.IO) { Midia.baixar(context, lista, nomes) }
        val tudoCerto = n == lista.size
        val texto = if (tudoCerto) salvas.replace("{n}", "$n") else "$semPermissao (${lista.size - n})"
        if (tudoCerto) ToastBus.sucesso(texto) else ToastBus.aviso(texto)
        marcadas = emptyList()
    }
    val pedirEscrita = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) gravar(aBaixar) else ToastBus.aviso(semPermissao)
    }
    fun baixar(lista: List<FotoEntity>) {
        // Até o Android 9 é preciso permissão para escrever na pasta de Imagens.
        val precisa = Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (precisa) {
            aBaixar = lista
            pedirEscrita.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            gravar(lista)
        }
    }
    fun alternar(id: String) {
        marcadas = if (id in marcadas) marcadas - id else marcadas + id
    }
    fun tocar(f: FotoEntity) = if (selecionando) alternar(f.id) else aberta = f.id
    BackHandler(enabled = selecionando) { sair() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mostrarFiltro && opcoesFiltro.size > 1) {
            @Composable
            fun rotuloDoFiltro(chave: String, custom: String?): String = when (chave) {
                "todas" -> stringResource(R.string.galeria_filtro_todas)
                "obra" -> stringResource(R.string.galeria_filtro_obra)
                "acesso" -> stringResource(R.string.galeria_filtro_acesso)
                "videos" -> stringResource(R.string.galeria_videos)
                else -> custom ?: chave
            }
            val atualPar = opcoesFiltro.firstOrNull { it.first == filtroAtual } ?: opcoesFiltro.first()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                outroFiltro?.invoke(Modifier.weight(1f))
                SeletorSuspenso(
                    atual = rotuloDoFiltro(atualPar.first, atualPar.second),
                    opcoes = opcoesFiltro.map { (chave, custom) -> chave to rotuloDoFiltro(chave, custom) },
                    modifier = Modifier.weight(1f),
                    rotulo = if (outroFiltro != null) stringResource(R.string.galeria_tipo) else null,
                ) { chave ->
                    filtroAtual = chave
                    onFiltroMudou(chave)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (selecionando) {
                IconButton(onClick = { sair() }) {
                    Icon(Icones.Fechar, contentDescription = stringResource(R.string.fotos_limpar_selecao))
                }
                Text(stringResource(R.string.fotos_selecionadas_n).replace("{n}", "${selecao.size}"), Modifier.weight(1f))
                IconButton(onClick = { marcadas = fotosFiltradas.map { it.id } }) {
                    Icon(Icones.Tudo, contentDescription = stringResource(R.string.fotos_selecionar_todas))
                }
                if (selecao.isNotEmpty()) BotaoWhatsApp { Compartilhar.copiasDeFotos(it, selecao, nomes) }
                IconButton(enabled = selecao.isNotEmpty(), onClick = { baixar(selecao) }) {
                    Icon(Icones.Baixar, contentDescription = stringResource(R.string.comum_baixar))
                }
                IconButton(enabled = selecao.isNotEmpty(), onClick = { excluir = selecao }) {
                    Icon(Icones.Lixo, contentDescription = stringResource(R.string.fotos_mover_lixeira))
                }
            } else {
                TextButton(onClick = { escolhendo = true }, enabled = fotosFiltradas.isNotEmpty()) {
                    Icon(Icones.CertoCheio, contentDescription = null)
                    Text(" ${stringResource(R.string.galeria_selecionar)}")
                }
                Box(Modifier.weight(1f))
                listOf(
                    Triple("miniaturas", Icones.Cartoes, R.string.galeria_miniaturas),
                    Triple("detalhes", Icones.Fileiras, R.string.galeria_detalhes),
                    Triple("lista", Icones.Lista, R.string.galeria_lista),
                ).forEach { (v, icone, nome) ->
                    IconButton(onClick = { acoes.onVisao(v) }) {
                        Icon(
                            icone,
                            contentDescription = stringResource(nome),
                            tint = if (acoes.visao == v) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (videosFiltrados.isNotEmpty()) {
            videosFiltrados.forEach { v ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "${dataLegivel(v.criadoEm)} · ${v.bytes / 1024} KB" +
                                    if (v.audioMutado) " · ${stringResource(R.string.acesso_sem_audio)}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            if (acoes.driveLigado) {
                                SeloDrive(estadoDrivePorStatus(v.estadoEnvio))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { TocadorNota("video", v.caminhoLocal) }
                            BotaoWhatsApp {
                                listOfNotNull(Compartilhar.copiaDeArquivo(it, v.caminhoLocal, "video_${v.id.take(6)}"))
                            }
                        }
                    }
                }
            }
        }

        if (acoes.visao == "miniaturas") {
            fotosFiltradas.chunked(3).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    linha.forEach { f ->
                        Box(
                            Modifier.weight(1f).aspectRatio(1f)
                                .combinedClickable(onClick = { tocar(f) }, onLongClick = { alternar(f.id) }),
                        ) {
                            Miniatura(f, Modifier.fillMaxSize())
                            if (selecionando) Marca(f.id in marcadas, Modifier.align(Alignment.TopEnd))
                            etiquetas[f.id]?.let {
                                Text(
                                    it,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.align(Alignment.BottomStart)
                                        .padding(start = 4.dp, bottom = 4.dp, end = if (acoes.driveLigado) 32.dp else 4.dp)
                                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (acoes.driveLigado) {
                                SeloDrive(
                                    estado = estadoDrivePorStatus(f.estadoEnvio),
                                    emMiniatura = true,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                                )
                            }
                        }
                    }
                    repeat(3 - linha.size) { Box(Modifier.weight(1f)) }
                }
            }
        } else {
            val detalhes = acoes.visao == "detalhes"
            fotosFiltradas.forEach { f ->
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(onClick = { tocar(f) }, onLongClick = { alternar(f.id) })
                        .padding(vertical = if (detalhes) 6.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (selecionando) Marca(f.id in marcadas, Modifier)
                    Miniatura(f, Modifier.size(if (detalhes) 88.dp else 40.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            nomes[f.id].orEmpty(),
                            maxLines = if (detalhes) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (detalhes) {
                            Text(
                                "${dataLegivel(f.capturadaEm)} · ${f.bytes / 1024} KB · ${f.formato.uppercase()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val texto = Legenda.ler(f.legendaJson).texto
                            if (texto.isNotEmpty()) {
                                Text(texto, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (acoes.driveLigado) {
                        SeloDrive(estado = estadoDrivePorStatus(f.estadoEnvio))
                    }
                    if (!selecionando) BotaoWhatsApp { Compartilhar.copiasDeFotos(it, listOf(f), nomes) }
                }
            }
        }
    }

    if (aberta != null && fotosFiltradas.any { it.id == aberta }) {
        VisorPager(
            fotos = fotosFiltradas,
            fotoInicialId = aberta!!,
            nomes = nomes,
            onFechar = { aberta = null },
            onBaixar = { f -> baixar(listOf(f)) },
            onExcluir = { f -> excluir = listOf(f) },
            onLegenda = { f, leg -> acoes.onLegenda(f, leg) },
        )
    }

    if (excluir.isNotEmpty()) {
        val alvo = excluir
        DuplaConfirmacao(
            pergunta = stringResource(R.string.galeria_excluir).replace("{n}", "${alvo.size}"),
            onConfirmar = {
                acoes.onExcluir(alvo)
                marcadas = emptyList()
                aberta = null
            },
            onFechar = { excluir = emptyList() },
        )
    }
}

@Composable
private fun Marca(marcada: Boolean, modifier: Modifier) {
    Icon(
        if (marcada) Icones.CertoCheio else Icones.Circulo,
        contentDescription = null,
        tint = if (marcada) MaterialTheme.colorScheme.primary else Color.White,
        modifier = modifier.padding(4.dp).size(24.dp),
    )
}

/** Visor em tela cheia com navegação horizontal por arrasto (swipe). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VisorPager(
    fotos: List<FotoEntity>,
    fotoInicialId: String,
    nomes: Map<String, String>,
    onFechar: () -> Unit,
    onBaixar: (FotoEntity) -> Unit,
    onExcluir: (FotoEntity) -> Unit,
    onLegenda: (FotoEntity, Legenda) -> Unit,
) {
    val context = LocalContext.current
    val idxInicial = remember(fotoInicialId, fotos) {
        fotos.indexOfFirst { it.id == fotoInicialId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = idxInicial, pageCount = { fotos.size })
    val fotoAtual = fotos.getOrNull(pagerState.currentPage) ?: fotos.firstOrNull() ?: return
    var editar by remember(fotoAtual.id) { mutableStateOf(false) }
    var mudanca by remember(fotoAtual.id) { mutableStateOf<Legenda?>(null) }
    val legenda = Legenda.ler(fotoAtual.legendaJson)
    val nomeAtual = nomes[fotoAtual.id].orEmpty()

    Dialog(onDismissRequest = onFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onFechar) {
                    Icon(Icones.Fechar, contentDescription = stringResource(R.string.comum_fechar), tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(nomeAtual, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (fotos.size > 1) {
                        Text(
                            "${pagerState.currentPage + 1} / ${fotos.size}",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                IconButton(onClick = { editar = true }) {
                    Icon(Icones.Texto, contentDescription = stringResource(R.string.legenda_titulo), tint = Color.White)
                }
                BotaoWhatsApp(cor = Color.White) { Compartilhar.copiasDeFotos(it, listOf(fotoAtual), mapOf(fotoAtual.id to nomeAtual)) }
                IconButton(onClick = { onBaixar(fotoAtual) }) {
                    Icon(Icones.Baixar, contentDescription = stringResource(R.string.comum_baixar), tint = Color.White)
                }
                IconButton(onClick = { onExcluir(fotoAtual) }) {
                    Icon(Icones.Lixo, contentDescription = stringResource(R.string.comum_excluir), tint = Color.White)
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { pagina ->
                val f = fotos[pagina]
                val leg = Legenda.ler(f.legendaJson)
                var imagem by remember(f.id, f.legendaJson, f.caminhoLocal) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(f.id, f.legendaJson, f.caminhoLocal) {
                    imagem = withContext(Dispatchers.IO) {
                        runCatching {
                            val bmp = Midia.jpegDaFoto(context, f)?.let { Midia.decodificar(it, 1600) }
                            if (bmp != null && leg.texto.isNotBlank()) Midia.desenharLegenda(bmp, leg) else bmp
                        }.getOrNull()
                    }
                }
                imagem?.let {
                    Image(
                        it.asImageBitmap(),
                        contentDescription = nomes[f.id].orEmpty(),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.comum_carregando), color = Color.White)
                }
            }
        }
    }
    if (editar) {
        LegendaEditor(
            inicial = legenda,
            onAplicar = { nova -> if (legenda.texto.isEmpty()) onLegenda(fotoAtual, nova) else if (nova != legenda) mudanca = nova },
            onFechar = { editar = false },
        )
    }
    // Alterar um texto já guardado pede confirmação.
    mudanca?.let { nova ->
        DuplaConfirmacao(
            pergunta = stringResource(R.string.legenda_confirmar),
            onConfirmar = { onLegenda(fotoAtual, nova) },
            onFechar = { mudanca = null },
        )
    }
}
