package de.arqueirover.obranobolso.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import de.arqueirover.obranobolso.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Um destino da barra inferior, com balão de submenu opcional. */
data class ItemBarra(
    val icone: ImageVector,
    val rotulo: String,
    val selecionado: Boolean,
    val contador: Int = 0,
    val menuBalao: List<OpcaoBalao> = emptyList(),
    val onClick: () -> Unit = {},
)

/** Item dentro do balão de fala do botão central ou dos destinos. */
data class OpcaoBalao(val icone: ImageVector, val rotulo: String, val onClick: () -> Unit)

/** Ação principal, em destaque no centro da barra, com ícone + badge "+" e balão opcional. */
data class AcaoCentral(
    val icone: ImageVector,
    val rotulo: String,
    val comMais: Boolean = false,
    val menuBalao: List<OpcaoBalao> = emptyList(),
    val onClick: () -> Unit = {},
)

/** Barra inferior no estilo de rede social: destinos dos lados e a ação principal no meio. */
@Composable
fun BarraInferior(itens: List<ItemBarra>, central: AcaoCentral?) {
    var balaoAberto by remember(central?.rotulo) { mutableStateOf(false) }
    var balaoItemAberto by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val meio = itens.size / 2
            itens.forEachIndexed { i, item ->
                if (i == meio && central != null) {
                    Box(contentAlignment = Alignment.Center) {
                        FilledIconButton(
                            onClick = {
                                balaoItemAberto = null
                                if (central.menuBalao.isNotEmpty()) balaoAberto = !balaoAberto else central.onClick()
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp).size(56.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    central.icone,
                                    contentDescription = central.rotulo,
                                    modifier = Modifier
                                        .size(if (central.comMais) 23.dp else 28.dp)
                                        .offset(x = if (central.comMais) (-3).dp else 0.dp, y = if (central.comMais) 2.dp else 0.dp),
                                )
                                if (central.comMais) {
                                    val corMais = MaterialTheme.colorScheme.onPrimary
                                    Canvas(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = (-1).dp, y = 2.dp)
                                            .size(11.dp),
                                    ) {
                                        val traco = 2.8.dp.toPx()
                                        drawLine(corMais, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = traco, cap = StrokeCap.Round)
                                        drawLine(corMais, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = traco, cap = StrokeCap.Round)
                                    }
                                }
                            }
                        }
                        if (balaoAberto && central.menuBalao.isNotEmpty()) {
                            PopupBalaoFala(
                                opcoes = central.menuBalao,
                                onFechar = { balaoAberto = false },
                            )
                        }
                    }
                }
                val cor = if (item.selecionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = item.selecionado,
                                role = Role.Tab,
                                onClick = {
                                    if (item.menuBalao.isNotEmpty()) {
                                        balaoAberto = false
                                        balaoItemAberto = if (balaoItemAberto == i) null else i
                                    } else {
                                        balaoAberto = false
                                        balaoItemAberto = null
                                        item.onClick()
                                    }
                                },
                            )
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BadgedBox(badge = { if (item.contador > 0) Badge { Text("${item.contador}") } }) {
                            Icon(item.icone, contentDescription = null, tint = cor)
                        }
                        Text(
                            item.rotulo,
                            style = MaterialTheme.typography.labelSmall,
                            color = cor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (balaoItemAberto == i && item.menuBalao.isNotEmpty()) {
                        PopupBalaoFala(
                            opcoes = item.menuBalao,
                            onFechar = { balaoItemAberto = null },
                            pontaParaCima = false,
                        )
                    }
                }
            }
        }
    }
}

/** Popup de balão de fala que mantém a ponta alinhada exatamente ao centro do elemento âncora. */
@Composable
fun PopupBalaoFala(
    opcoes: List<OpcaoBalao>,
    onFechar: () -> Unit,
    pontaParaCima: Boolean = false,
) {
    val density = LocalDensity.current
    val margemPx = with(density) { 8.dp.roundToPx() }
    val gapPx = with(density) { 6.dp.roundToPx() }
    val minBordaPontaPx = with(density) { 28.dp.roundToPx() }
    var deslocamentoPontaPx by remember { mutableIntStateOf(0) }

    val positionProvider = remember(pontaParaCima, margemPx, gapPx, minBordaPontaPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val anchorCenterX = anchorBounds.left + anchorBounds.width / 2
                val maxX = (windowSize.width - popupContentSize.width - margemPx).coerceAtLeast(margemPx)
                val x = (anchorCenterX - popupContentSize.width / 2).coerceIn(margemPx, maxX)
                val y = if (pontaParaCima) {
                    (anchorBounds.bottom + gapPx).coerceAtMost(
                        (windowSize.height - popupContentSize.height - margemPx).coerceAtLeast(margemPx),
                    )
                } else {
                    (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(margemPx)
                }
                val maxPontaRelX = (popupContentSize.width - minBordaPontaPx).coerceAtLeast(minBordaPontaPx)
                val pontaCentroRelX = (anchorCenterX - x).coerceIn(minBordaPontaPx, maxPontaRelX)
                deslocamentoPontaPx = pontaCentroRelX - popupContentSize.width / 2
                return IntOffset(x, y)
            }
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onFechar,
        properties = PopupProperties(focusable = true),
    ) {
        BalaoFalaMenu(
            opcoes = opcoes,
            onFechar = onFechar,
            pontaParaCima = pontaParaCima,
            deslocamentoPontaPx = deslocamentoPontaPx,
        )
    }
}

/** Submenu em formato de balão de fala de quadrinhos apontando para cima ou para baixo. */
@Composable
fun BalaoFalaMenu(
    opcoes: List<OpcaoBalao>,
    onFechar: () -> Unit,
    pontaParaCima: Boolean = false,
    deslocamentoPontaPx: Int = 0,
) {
    val corFundo = MaterialTheme.colorScheme.surface
    val corBorda = MaterialTheme.colorScheme.outline
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (pontaParaCima) {
            PontaBalaoFala(corFundo = corFundo, corBorda = corBorda, paraCima = true, deslocamentoX = deslocamentoPontaPx)
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = corFundo,
            border = BorderStroke(1.dp, corBorda),
            shadowElevation = 8.dp,
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = 4.dp)) {
                opcoes.forEachIndexed { idx, op ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                onFechar()
                                op.onClick()
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(op.icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(op.rotulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (idx < opcoes.lastIndex) HorizontalDivider(color = corBorda.copy(alpha = 0.5f))
                }
            }
        }
        if (!pontaParaCima) {
            PontaBalaoFala(corFundo = corFundo, corBorda = corBorda, paraCima = false, deslocamentoX = deslocamentoPontaPx)
        }
    }
}

@Composable
private fun PontaBalaoFala(
    corFundo: androidx.compose.ui.graphics.Color,
    corBorda: androidx.compose.ui.graphics.Color,
    paraCima: Boolean,
    deslocamentoX: Int = 0,
) {
    Canvas(
        modifier = Modifier
            .zIndex(1f)
            .size(width = 22.dp, height = 11.dp)
            .offset { IntOffset(deslocamentoX, if (paraCima) 1.dp.roundToPx() else (-1).dp.roundToPx()) },
    ) {
        val baseY = if (paraCima) size.height else 0f
        val pontaY = if (paraCima) 0f else size.height
        val triangulo = Path().apply {
            moveTo(0f, baseY)
            lineTo(size.width / 2f, pontaY)
            lineTo(size.width, baseY)
            close()
        }
        drawPath(triangulo, color = corFundo)
        val bordaPonta = Path().apply {
            moveTo(0f, baseY)
            lineTo(size.width / 2f, pontaY)
            lineTo(size.width, baseY)
        }
        drawPath(bordaPonta, color = corBorda, style = Stroke(width = 1.dp.toPx()))
    }
}

/** Aviso de "ainda não há nada", no meio do espaço disponível. */
@Composable
fun Vazio(icone: ImageVector, texto: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icone, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** Duas perguntas seguidas antes de apagar ou alterar algo já guardado. */
@Composable
fun DuplaConfirmacao(pergunta: String, onConfirmar: () -> Unit, onFechar: () -> Unit) {
    var segunda by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onFechar,
        icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
        text = { Text(if (segunda) stringResource(R.string.comum_dupla_confirmacao) else pergunta) },
        confirmButton = {
            Button(
                onClick = {
                    if (segunda) {
                        onConfirmar()
                        onFechar()
                    } else {
                        segunda = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.comum_confirmar)) }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
}

/** Linha com interruptor liga/desliga; `extra` fica ao lado do nome (ex.: lado esquerdo ou direito). */
@Composable
fun LinhaInterruptor(
    rotulo: String,
    ligado: Boolean,
    onMudar: (Boolean) -> Unit,
    apoio: String? = null,
    extra: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(rotulo)
            apoio?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        extra()
        Spacer(Modifier.width(8.dp))
        Switch(checked = ligado, onCheckedChange = onMudar)
    }
}

/** Campo que grava sozinho: ao concluir no teclado, ao perder o foco ou ao sair da tela. */
@Composable
fun CampoAutomatico(rotulo: String, inicial: String, limite: Int, onGravar: (String) -> Unit, modifier: Modifier = Modifier) {
    var texto by remember(inicial) { mutableStateOf(inicial) }
    var focado by remember { mutableStateOf(false) }
    val foco = LocalFocusManager.current
    val atual by rememberUpdatedState(texto)
    val gravar by rememberUpdatedState(onGravar)
    var gravado by remember(inicial) { mutableStateOf(inicial) }
    fun guardar() {
        val novo = atual.trim()
        if (novo != gravado) {
            gravado = novo
            gravar(novo)
        }
    }
    DisposableEffect(Unit) { onDispose { guardar() } }
    OutlinedTextField(
        value = texto,
        onValueChange = { texto = it.take(limite) },
        label = { Text(rotulo) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { foco.clearFocus() }),
        modifier = modifier.fillMaxWidth().onFocusChanged {
            if (focado && !it.isFocused) guardar()
            focado = it.isFocused
        },
    )
}

/** Data e hora legíveis, no fuso do aparelho e no idioma do app. */
@Composable
fun dataLegivel(iso: String): String {
    val idioma = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return remember(iso, idioma) {
        runCatching {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(idioma)
                .withZone(ZoneId.systemDefault())
                .format(Instant.parse(iso))
        }.getOrDefault(iso)
    }
}

enum class EstadoSeloDrive { ENVIADO, ENVIANDO, PENDENTE, PLANILHA }

fun estadoDrivePorStatus(estadoEnvio: String): EstadoSeloDrive = when (estadoEnvio) {
    "CONFIRMADO", "LOCAL_LIMPO" -> EstadoSeloDrive.ENVIADO
    "ENVIANDO" -> EstadoSeloDrive.ENVIANDO
    else -> EstadoSeloDrive.PENDENTE
}

fun estadoDriveDeNota(sincronizadaVersao: Long, versao: Long, temArquivo: Boolean, driveMidiaFileId: String): EstadoSeloDrive =
    if (sincronizadaVersao >= versao && (!temArquivo || driveMidiaFileId.isNotBlank())) {
        EstadoSeloDrive.ENVIADO
    } else {
        EstadoSeloDrive.PENDENTE
    }

fun estadoDriveDeEquipamento(sincronizadaVersao: Long, versao: Long): EstadoSeloDrive =
    if (sincronizadaVersao >= versao) EstadoSeloDrive.ENVIADO else EstadoSeloDrive.PENDENTE

fun estadoDriveDeObra(
    driveObraJsonId: String,
    sincronizadaVersao: Long,
    versao: Long,
    temPendenciaMidia: Boolean,
    enviandoAgora: Boolean,
    soPlanilha: Boolean = false,
): EstadoSeloDrive = when {
    soPlanilha -> EstadoSeloDrive.PLANILHA
    enviandoAgora -> EstadoSeloDrive.ENVIANDO
    driveObraJsonId.isNotBlank() && sincronizadaVersao >= versao && !temPendenciaMidia -> EstadoSeloDrive.ENVIADO
    else -> EstadoSeloDrive.PENDENTE
}

/** Selo visual discreto de sincronia com o Google Drive (inclui nuvem tracejada para obras só da planilha). */
@Composable
fun SeloDrive(estado: EstadoSeloDrive, emMiniatura: Boolean = false, modifier: Modifier = Modifier) {
    val modBase = if (emMiniatura) {
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.58f))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    } else {
        modifier
    }
    if (estado == EstadoSeloDrive.PLANILHA) {
        val desc = stringResource(R.string.drive_status_planilha)
        val corTracejada = if (emMiniatura) Color(0xFFCBD5E1) else Color(0xFF64748B)
        Box(
            modifier = modBase.semantics { contentDescription = desc },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(16.dp)) {
                val w = size.width
                val h = size.height
                val p = Path().apply {
                    moveTo(w * 0.27f, h * 0.78f)
                    lineTo(w * 0.75f, h * 0.78f)
                    cubicTo(w * 0.90f, h * 0.78f, w * 0.96f, h * 0.66f, w * 0.95f, h * 0.56f)
                    cubicTo(w * 0.94f, h * 0.45f, w * 0.85f, h * 0.39f, w * 0.76f, h * 0.40f)
                    cubicTo(w * 0.73f, h * 0.23f, w * 0.57f, h * 0.16f, w * 0.43f, h * 0.21f)
                    cubicTo(w * 0.32f, h * 0.24f, w * 0.26f, h * 0.35f, w * 0.25f, h * 0.43f)
                    cubicTo(w * 0.12f, h * 0.44f, w * 0.05f, h * 0.54f, w * 0.06f, h * 0.64f)
                    cubicTo(w * 0.07f, h * 0.73f, w * 0.15f, h * 0.78f, w * 0.27f, h * 0.78f)
                    close()
                }
                drawPath(
                    path = p,
                    color = corTracejada,
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.4.dp.toPx(), 2.2.dp.toPx()), 0f),
                    ),
                )
            }
        }
        return
    }

    val (icone, cor, descRes) = when (estado) {
        EstadoSeloDrive.ENVIADO -> Triple(
            Icons.Rounded.CloudDone,
            if (emMiniatura) Color(0xFF4ADE80) else Color(0xFF16A34A),
            R.string.drive_status_enviado,
        )
        EstadoSeloDrive.ENVIANDO -> Triple(
            Icons.Rounded.CloudUpload,
            if (emMiniatura) Color(0xFF60A5FA) else MaterialTheme.colorScheme.primary,
            R.string.drive_status_enviando,
        )
        EstadoSeloDrive.PENDENTE -> Triple(
            Icons.Rounded.CloudQueue,
            if (emMiniatura) Color(0xFFFBBF24) else Color(0xFFD97706),
            R.string.drive_status_pendente,
        )
        EstadoSeloDrive.PLANILHA -> Triple(
            Icons.Rounded.CloudQueue,
            Color(0xFF64748B),
            R.string.drive_status_planilha,
        )
    }
    Box(modifier = modBase, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icone,
            contentDescription = stringResource(descRes),
            tint = cor,
            modifier = Modifier.size(16.dp),
        )
    }
}
