package de.arqueirover.obranobolso.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import kotlinx.coroutines.launch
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
import de.arqueirover.obranobolso.ui.theme.FormaBotao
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

/**
 * Barra inferior limpa: cartão com cantos arredondados em cima, destinos com ícone e nome e,
 * no meio, a ação principal num círculo que sobe para fora da barra (só ícone, sem texto).
 * O destino ativo ganha um traço curto em cima do ícone, além da cor.
 */
@Composable
fun BarraInferior(itens: List<ItemBarra>, central: AcaoCentral?) {
    var balaoAberto by remember(central?.rotulo) { mutableStateOf(false) }
    var balaoItemAberto by remember { mutableStateOf<Int?>(null) }
    val corBarra = MaterialTheme.colorScheme.surface
    val formaBarra = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Surface(
            color = corBarra,
            shape = formaBarra,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val meio = itens.size / 2
                itens.forEachIndexed { i, item ->
                    // Espaço reservado para o botão central, que fica por cima da barra.
                    if (i == meio && central != null) Spacer(Modifier.width(76.dp))
                    val ativo = item.selecionado
                    val cor = if (ativo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .selectable(
                                    selected = ativo,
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
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(width = 18.dp, height = 3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (ativo) cor else Color.Transparent),
                            )
                            Spacer(Modifier.height(5.dp))
                            BadgedBox(badge = { if (item.contador > 0) Badge { Text("${item.contador}") } }) {
                                Icon(item.icone, contentDescription = null, tint = cor, modifier = Modifier.size(24.dp))
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                item.rotulo,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (ativo) FontWeight.SemiBold else FontWeight.Normal,
                                color = cor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (balaoItemAberto == i && item.menuBalao.isNotEmpty()) {
                            PopupBalaoFala(opcoes = item.menuBalao, onFechar = { balaoItemAberto = null }, pontaParaCima = false)
                        }
                    }
                }
            }
        }
        if (central != null) {
            // Botão principal: anel da cor da barra (efeito de recorte) e círculo cheio em destaque.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(corBarra),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    onClick = {
                        balaoItemAberto = null
                        if (central.menuBalao.isNotEmpty()) balaoAberto = !balaoAberto else central.onClick()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(60.dp).semantics { contentDescription = central.rotulo },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            central.icone,
                            contentDescription = null,
                            modifier = Modifier
                                .size(if (central.comMais) 24.dp else 28.dp)
                                .offset(x = if (central.comMais) (-3).dp else 0.dp, y = if (central.comMais) 2.dp else 0.dp),
                        )
                        if (central.comMais) {
                            val corMais = MaterialTheme.colorScheme.onPrimary
                            Canvas(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .offset(x = 10.dp, y = (-9).dp)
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
                    PopupBalaoFala(opcoes = central.menuBalao, onFechar = { balaoAberto = false })
                }
            }
        }
    }
}

/**
 * Menu suspenso padrão do app: fundo elevado, borda e sombra, para nunca se confundir com a
 * tela que está atrás (em especial no tema escuro e por cima de cartões brancos).
 */
@Composable
fun MenuSuspenso(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        content = content,
    )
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
    val corFundo = MaterialTheme.colorScheme.surfaceContainerHigh
    val corBorda = MaterialTheme.colorScheme.outlineVariant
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

/**
 * Pergunta única antes de apagar ou alterar algo já guardado. Não há segunda pergunta nem texto
 * para digitar: a pessoa confirma segurando o botão até a barra encher.
 */
@Composable
fun DuplaConfirmacao(
    pergunta: String,
    onConfirmar: () -> Unit,
    onFechar: () -> Unit,
    /** Lixeira para apagar; outro ícone (ex.: lápis) quando é só alterar. */
    icone: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Delete,
) {
    AlertDialog(
        onDismissRequest = onFechar,
        icon = { Icon(icone, contentDescription = null) },
        text = { Text(pergunta, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            BotaoSegurar(descricao = stringResource(R.string.comum_confirmar), icone = icone) {
                onConfirmar()
                onFechar()
            }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
}

/**
 * Botão de confirmação por pressão longa: a barra vermelha enche enquanto o dedo está sobre ele
 * e a ação só acontece quando chega ao fim. Soltar antes zera a barra e mostra um aviso
 * ("segure para confirmar"). Sem texto no botão; o leitor de tela anuncia a descrição e aceita
 * o gesto de toque longo.
 */
@Composable
fun BotaoSegurar(
    descricao: String,
    duracaoMs: Int = 1200,
    icone: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Delete,
    onCompleto: () -> Unit,
) {
    val progresso = remember { Animatable(0f) }
    val escopo = rememberCoroutineScope()
    val atual by rememberUpdatedState(onCompleto)
    val vibrar = LocalHapticFeedback.current
    val aviso = stringResource(R.string.comum_segure_confirmar)
    val cor = MaterialTheme.colorScheme.error
    val avisoAtual by rememberUpdatedState(aviso)
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 132.dp, minHeight = 48.dp)
            .clip(FormaBotao)
            .background(cor.copy(alpha = 0.16f))
            .border(1.dp, cor.copy(alpha = 0.7f), FormaBotao)
            .semantics {
                contentDescription = descricao
                role = Role.Button
                onLongClick(label = descricao) { atual(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val enchendo = escopo.launch {
                        progresso.snapTo(0f)
                        progresso.animateTo(1f, tween(duracaoMs, easing = LinearEasing))
                        vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
                        atual()
                    }
                    tryAwaitRelease()
                    if (progresso.value < 1f) {
                        enchendo.cancel()
                        escopo.launch { progresso.animateTo(0f, tween(150)) }
                        ToastBus.aviso(avisoAtual)
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(progresso.value)
                .background(cor),
        )
        Icon(
            icone,
            contentDescription = null,
            tint = if (progresso.value > 0.5f) MaterialTheme.colorScheme.onError else cor,
        )
    }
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
        InterruptorElastico(ligado, onMudar)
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
