package de.arqueirover.obranobolso.ui.common

import androidx.compose.ui.draw.blur
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Bandeja inferior: até 10 destinos em 2 linhas de 5 (ou 1 linha com rolagem), recolhida por padrão.
// ---------------------------------------------------------------------------------------------

/** Um destino da bandeja. [id] é o que fica guardado na personalização. */
data class ItemBandeja(
    val id: String,
    val icone: ImageVector,
    val rotulo: String,
    val selecionado: Boolean,
    val contador: Int = 0,
    val onClick: () -> Unit,
)

/** Itens por linha na bandeja de duas linhas. */
const val ITENS_POR_LINHA = 5

/** Molas usadas em toda a navegação: um pouco elásticas, nunca lentas. */
private fun <T> molaElastica() = spring<T>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)
private fun <T> molaFirme() = spring<T>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)

/**
 * Bandeja inferior. Em [umaLinha] mostra todos os itens numa linha com rolagem horizontal.
 * Nas duas linhas, recolhida mostra só a de cima (os mais importantes); a pega ou o arrasto
 * para cima abre a segunda linha. O estado aberto/fechado fica até a tela fechar.
 */
@Composable
fun BandejaInferior(itens: List<ItemBandeja>, umaLinha: Boolean, chaveEstado: String = "bandeja") {
    var aberta by rememberSaveable(chaveEstado) { mutableStateOf(false) }
    val temSegunda = !umaLinha && itens.size > ITENS_POR_LINHA
    // A bandeja começa sempre recolhida; se a seção ativa estiver escondida na segunda linha,
    // a seta da pega fica na cor de destaque para mostrar que há algo ativo ali.
    val ativoEscondido = temSegunda && !aberta && itens.drop(ITENS_POR_LINHA).any { it.selecionado }
    val arrasto = rememberDraggableState { }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            if (temSegunda) {
                // Pega: toque ou arrasto abre e fecha; a seta gira para indicar o sentido.
                val giro by animateFloatAsState(if (aberta) 180f else 0f, molaFirme(), label = "giroPega")
                val rotulo = stringResource(if (aberta) R.string.bandeja_recolher else R.string.bandeja_expandir)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .toggleable(value = aberta, role = Role.Switch, onValueChange = { aberta = it })
                        .draggable(
                            state = arrasto,
                            orientation = Orientation.Vertical,
                            onDragStopped = { v -> if (v < -200f) aberta = true else if (v > 200f) aberta = false },
                        )
                        .semantics { contentDescription = rotulo },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = if (ativoEscondido) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp).rotate(giro),
                    )
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }
            if (umaLinha) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                ) {
                    itens.forEach { BotaoBandeja(it, Modifier.width(76.dp)) }
                }
            } else {
                LinhaBandeja(itens.take(ITENS_POR_LINHA), completar = temSegunda)
                AnimatedVisibility(
                    visible = temSegunda && aberta,
                    enter = expandVertically(molaFirme()) + fadeIn(tween(160)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
                ) {
                    LinhaBandeja(itens.drop(ITENS_POR_LINHA).take(ITENS_POR_LINHA), completar = true)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun LinhaBandeja(itens: List<ItemBandeja>, completar: Boolean) {
    // Uma linha só (ex.: 4 itens da tela inicial) se espalha pela largura toda; com duas linhas,
    // as vagas vazias mantêm os ícones de baixo alinhados com os de cima.
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        itens.forEach { BotaoBandeja(it, Modifier.weight(1f)) }
        if (completar) repeat(ITENS_POR_LINHA - itens.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * Um destino com ícone e nome. O ativo ganha uma pílula atrás do ícone que cresce com mola
 * e o ícone dá um pequeno salto, como uma aba sendo escolhida.
 */
@Composable
private fun BotaoBandeja(item: ItemBandeja, modifier: Modifier) {
    val ativo = item.selecionado
    val larguraPilula by animateDpAsState(if (ativo) 52.dp else 0.dp, molaElastica(), label = "pilula")
    val corIcone by animateColorAsState(
        if (ativo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(180), label = "corIcone",
    )
    val salto = remember { Animatable(1f) }
    LaunchedEffect(ativo) {
        if (ativo) {
            salto.snapTo(0.8f)
            salto.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
        }
    }
    Column(
        modifier = modifier
            .height(60.dp)
            .selectable(selected = ativo, role = Role.Tab, onClick = item.onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.height(30.dp).width(56.dp)) {
            Box(
                Modifier
                    .height(30.dp)
                    .width(larguraPilula)
                    .clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            )
            BadgedBox(badge = {
                // Contador amarelo, igual ao do PC (--color-accent-warm).
                if (item.contador > 0) Badge(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary) {
                    Text("${item.contador}", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            }) {
                Icon(
                    item.icone,
                    contentDescription = null,
                    tint = corIcone,
                    modifier = Modifier.size(22.dp).scale(salto.value),
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            item.rotulo,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (ativo) FontWeight.Bold else FontWeight.Normal,
            color = corIcone,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Botão flutuante com menu "explosivo": as opções saem em arco à volta dele.
// ---------------------------------------------------------------------------------------------

/**
 * Ação principal da tela, no canto inferior direito. Sem submenu, faz a ação no toque.
 * Com submenu, as opções saem do botão em arco (da esquerda para cima), com mola e em sequência;
 * o fundo escurece e tocar fora, no X ou no voltar fecha.
 */
@Composable
fun BotaoFlutuante(acao: AcaoCentral, camada: CamadaRadial, modifier: Modifier = Modifier) {
    // O menu é desenhado pela camada da tela (por cima de tudo); aqui só se diz se está aberto.
    val aberto = camada.opcoes != null && camada.dono == acao.rotulo
    LaunchedEffect(acao.rotulo) { if (camada.dono != acao.rotulo) camada.fechar() }
    val temMenu = acao.menuBalao.isNotEmpty()
    val giro by animateFloatAsState(if (aberto) 135f else 0f, molaFirme(), label = "giroFab")
    val escala = remember { Animatable(1f) }
    LaunchedEffect(acao.rotulo) {
        // Ao trocar de seção o botão "respira", mostrando que a ação mudou.
        escala.snapTo(0.6f)
        escala.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    val estado = stringResource(if (aberto) R.string.bandeja_menu_aberto else R.string.bandeja_menu_fechado)
    Surface(
        onClick = {
            when {
                !temMenu -> acao.onClick()
                aberto -> camada.fechar()
                else -> camada.abrir(acao.rotulo, acao.menuBalao)
            }
        },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 8.dp,
        modifier = modifier
            .size(60.dp)
            .scale(escala.value)
            .onGloballyPositioned { camada.centroBotao = it.boundsInWindow().center }
            .semantics {
                contentDescription = acao.rotulo
                if (temMenu) stateDescription = estado
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (temMenu && aberto) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(26.dp).rotate(giro - 135f))
            } else {
                IconeComMais(acao.icone, acao.comMais, MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

/** Estado do menu radial de uma tela: quem abriu, as opções e onde está o botão (na janela). */
class CamadaRadial {
    var opcoes by mutableStateOf<List<OpcaoBalao>?>(null)
        private set
    var dono by mutableStateOf("")
        private set
    var centroBotao by mutableStateOf(Offset.Zero)
    fun abrir(quem: String, lista: List<OpcaoBalao>) { dono = quem; opcoes = lista }
    fun fechar() { opcoes = null }
    val aberta: Boolean get() = opcoes != null
}

/** O desfoque só existe a partir do Android 12; antes, o menu escurece o fundo como antes. */
private val TEM_DESFOQUE = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

/**
 * Desfoca a tela por trás do menu em leque (vai no Scaffold). A partir do Android 12 o
 * fundo fica desfocado em vez de escuro; o raio anima para não dar um salto.
 */
@Composable
fun Modifier.desfocadoPor(camada: CamadaRadial): Modifier {
    if (!TEM_DESFOQUE) return this
    val raio by animateDpAsState(if (camada.aberta) 6.dp else 0.dp, tween(200), label = "desfoqueRadial")
    return if (raio > 0.dp) this.blur(raio) else this
}

@Composable
fun rememberCamadaRadial() = remember { CamadaRadial() }

/**
 * Desenha o menu radial por cima da tela inteira. Vai no fim de um Box que envolve o Scaffold,
 * para ficar acima da bandeja e do conteúdo; o voltar do sistema fecha o menu.
 */
@Composable
fun CamadaMenuRadial(camada: CamadaRadial) {
    val opcoes = camada.opcoes ?: return
    var origem by remember { mutableStateOf(Offset.Zero) }
    androidx.activity.compose.BackHandler { camada.fechar() }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origem = it.boundsInWindow().topLeft }) {
        key(camada.dono) { MenuRadial(opcoes, camada.centroBotao - origem, onFechar = { camada.fechar() }) }
    }
}

/** Ícone da ação com um "+" pequeno no canto quando ela cria algo. */
@Composable
fun IconeComMais(icone: ImageVector, comMais: Boolean, cor: Color) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            icone,
            contentDescription = null,
            modifier = Modifier
                .size(if (comMais) 24.dp else 28.dp)
                .offset(x = if (comMais) (-3).dp else 0.dp, y = if (comMais) 2.dp else 0.dp),
        )
        if (comMais) {
            Canvas(Modifier.align(Alignment.Center).offset(x = 10.dp, y = (-9).dp).size(11.dp)) {
                val traco = 2.8.dp.toPx()
                drawLine(cor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = traco, cap = StrokeCap.Round)
                drawLine(cor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = traco, cap = StrokeCap.Round)
            }
        }
    }
}

/** Distância entre o botão e as opções: cresce com o número de opções para os nomes não se tocarem. */
private fun raioDoArco(n: Int): Float = when {
    n <= 1 -> 104f
    else -> maxOf(118f, 92f * (n - 1) / (74f * PI.toFloat() / 180f))
}

/** As opções num arco de 196° (quase à esquerda, acima da bandeja) até 270° (em cima), saindo do [centro]. */
@Composable
private fun MenuRadial(opcoes: List<OpcaoBalao>, centro: Offset, onFechar: () -> Unit) {
    val densidade = LocalDensity.current
    val raioPx = with(densidade) { raioDoArco(opcoes.size).dp.toPx() }
    val n = opcoes.size
    val progresso = remember { opcoes.map { Animatable(0f) } }
    val fundo = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fundo.animateTo(1f, tween(180))
    }
    progresso.forEachIndexed { i, a ->
        LaunchedEffect(i) {
            delay(35L * i)
            a.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    run {
        Box(
            Modifier
                .fillMaxSize()
                // Com desfoque, só um véu leve para o contraste; sem ele (Android 11 ou antes), o escuro de sempre.
                .background(Color.Black.copy(alpha = (if (TEM_DESFOQUE) 0.12f else 0.42f) * fundo.value))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onFechar),
        ) {
            // O próprio botão, por cima do escuro, agora como X para fechar.
            val meioBotao = with(densidade) { 30.dp.toPx() }
            Surface(
                onClick = onFechar,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset((centro.x - meioBotao).roundToInt(), (centro.y - meioBotao).roundToInt()) }
                    .size(60.dp)
                    .semantics { contentDescription = "×" },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(26.dp).rotate(90f * (1f - fundo.value)))
                }
            }
            opcoes.forEachIndexed { i, op ->
                val angulo = if (n == 1) 270.0 else 196.0 + 74.0 * i / (n - 1)
                val rad = angulo * PI / 180.0
                val p = progresso[i].value
                val dx = (cos(rad) * raioPx * p).toFloat()
                val dy = (sin(rad) * raioPx * p).toFloat()
                val bolhaPx = with(densidade) { 52.dp.toPx() }
                val larguraPx = with(densidade) { 92.dp.toPx() }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset { IntOffset((centro.x + dx - larguraPx / 2f).roundToInt(), (centro.y + dy - bolhaPx / 2f).roundToInt()) }
                        .width(92.dp)
                        .graphicsLayer {
                            alpha = p.coerceIn(0f, 1f)
                            scaleX = 0.4f + 0.6f * p
                            scaleY = 0.4f + 0.6f * p
                        },
                ) {
                    Surface(
                        onClick = { onFechar(); op.onClick() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(52.dp).semantics { contentDescription = op.rotulo },
                    ) {
                        Box(contentAlignment = Alignment.Center) { Icon(op.icone, contentDescription = null, modifier = Modifier.size(24.dp)) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        op.rotulo,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Interruptor elástico.
// ---------------------------------------------------------------------------------------------

/**
 * Interruptor com efeito de elástico: a bolinha estica na direção em que vai, passa um pouco
 * do ponto e volta. Mesmo tamanho de toque do Material (48 dp), anunciado como interruptor.
 * Com [onMudar] nulo, só mostra o estado (o toque fica com a linha à volta).
 */
@Composable
fun InterruptorElastico(ligado: Boolean, onMudar: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, habilitado: Boolean = true) {
    val posicao by animateFloatAsState(if (ligado) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "posicao")
    val esticar = remember { Animatable(0f) }
    LaunchedEffect(ligado) {
        // Estica no começo do movimento e solta com mola.
        esticar.snapTo(1f)
        esticar.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 380f))
    }
    val corTrilho by animateColorAsState(
        if (ligado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        tween(200), label = "trilho",
    )
    val corBorda = if (ligado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val corBolinha = if (ligado) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val base = if (onMudar != null) {
        modifier.toggleable(value = ligado, enabled = habilitado, role = Role.Switch, onValueChange = onMudar)
    } else modifier
    Box(base.size(width = 56.dp, height = 48.dp).graphicsLayer { alpha = if (habilitado) 1f else 0.4f }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = 52.dp, height = 32.dp)) {
            val h = size.height
            val raio = h / 2f
            drawRoundRect(corTrilho, cornerRadius = androidx.compose.ui.geometry.CornerRadius(raio))
            drawRoundRect(
                corBorda,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(raio),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
            )
            val diametroBase = if (ligado) h - 8.dp.toPx() else h - 14.dp.toPx()
            val esticado = diametroBase * (1f + 0.45f * esticar.value)
            val folga = 4.dp.toPx()
            val minX = folga + diametroBase / 2f
            val maxX = size.width - folga - diametroBase / 2f
            val cx = minX + (maxX - minX) * posicao
            // A bolinha estica para o lado de onde veio (fica "puxada" pelo elástico).
            val desloc = (esticado - diametroBase) / 2f * if (ligado) -1f else 1f
            drawRoundRect(
                corBolinha,
                topLeft = Offset(cx - esticado / 2f + desloc, raio - diametroBase / 2f),
                size = androidx.compose.ui.geometry.Size(esticado, diametroBase),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(diametroBase / 2f),
            )
        }
    }
}
