package de.arqueirover.obranobolso.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.OrientationEventListener
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.CameraRecursos
import de.arqueirover.obranobolso.core.RegrasDesenho

internal tailrec fun Context.atividade(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.atividade()
    else -> null
}

/**
 * Quartos de volta para o que está na tela ficar em pé com o celular virado. Com [travar], a tela
 * deixa de girar enquanto a página está aberta: só as ferramentas acompanham o aparelho.
 */
@Composable
fun rememberQuartos(travar: Boolean = true): Int {
    val context = LocalContext.current
    val rotacaoTela = LocalView.current.display?.rotation ?: 0
    var celular by remember { mutableIntStateOf(rotacaoTela) }
    DisposableEffect(Unit) {
        val atividade = if (travar) context.atividade() else null
        val antes = atividade?.requestedOrientation
        atividade?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        val ouvinte = object : OrientationEventListener(context) {
            override fun onOrientationChanged(graus: Int) {
                celular = CameraRecursos.rotacaoDoAparelho(graus, celular) ?: return
            }
        }
        if (ouvinte.canDetectOrientation()) ouvinte.enable()
        onDispose {
            ouvinte.disable()
            if (antes != null) atividade.requestedOrientation = antes
        }
    }
    return CameraRecursos.quartosNaTela(celular, rotacaoTela)
}

/** Gira o conteúdo em quartos de volta, trocando também largura e altura no layout. */
fun Modifier.girarQuartos(quartos: Int) = layout { medivel, limites ->
    val deitado = quartos % 2 != 0
    val p = medivel.measure(
        if (deitado) Constraints(maxWidth = limites.maxHeight, maxHeight = limites.maxWidth) else limites.copy(minWidth = 0, minHeight = 0),
    )
    val (w, h) = if (deitado) p.height to p.width else p.width to p.height
    layout(w, h) { p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { rotationZ = 90f * quartos } }
}

/** Ângulo animado dos ícones: gira sempre pelo caminho mais curto. */
@Composable
private fun anguloDe(quartos: Int): Float {
    var alvo by remember { mutableFloatStateOf(quartos * 90f) }
    val falta = Math.floorMod((quartos * 90 - alvo.toInt()), 360).let { if (it > 180) it - 360 else it }
    if (falta != 0) alvo += falta
    return animateFloatAsState(alvo, spring(stiffness = Spring.StiffnessMediumLow), label = "giroFerramentas").value
}

class BotaoDock(
    val id: String,
    val rotulo: String,
    val icone: ImageVector? = null,
    val ativo: Boolean = false,
    /** Sem painel, o toque age logo; com painel, ele abre por cima do botão. */
    val agir: (() -> Unit)? = null,
    val conteudo: (@Composable () -> Unit)? = null,
    val painel: (@Composable ColumnScope.(fechar: () -> Unit) -> Unit)? = null,
)

/** Editor em tela inteira com ferramentas flutuantes: serve à nota desenhada e à escrita. */
@Composable
fun EditorCheio(
    botoes: List<BotaoDock>,
    onFechar: () -> Unit,
    onSalvar: () -> Unit,
    podeSalvar: Boolean,
    onDesfazer: (() -> Unit)?,
    onRefazer: (() -> Unit)?,
    quartos: Int = 0,
    /** Enquanto se desenha, as ferramentas saem da frente. */
    apagado: Boolean = false,
    titulo: String? = null,
    onTitulo: (String) -> Unit = {},
    extra: (@Composable (angulo: Float) -> Unit)? = null,
    conteudo: @Composable BoxScope.() -> Unit,
) {
    var aberto by remember { mutableStateOf<String?>(null) }
    BackHandler { if (aberto != null) aberto = null else onFechar() }
    val angulo = anguloDe(quartos)
    val visivel by animateFloatAsState(if (apagado) 0.2f else 1f, label = "ferramentas")
    Box(Modifier.fillMaxSize()) {
        conteudo()
        Row(
            Modifier.align(Alignment.TopCenter).alpha(visivel).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Cartao(if (titulo != null) Modifier.weight(1f, fill = false) else Modifier) {
                BotaoFerramenta(Icones.Fechar, stringResource(R.string.comum_fechar), angulo, onClick = onFechar)
                if (titulo != null) {
                    val dica = stringResource(R.string.desenho_titulo_campo)
                    BasicTextField(
                        value = titulo,
                        onValueChange = { onTitulo(it.replace("\n", " ").take(120)) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.padding(end = 12.dp).widthIn(max = 260.dp).semantics { contentDescription = dica },
                        decorationBox = { campo ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (titulo.isEmpty()) Text(dica, style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                campo()
                            }
                        },
                    )
                }
            }
            if (titulo == null) Box(Modifier.weight(1f))
            Cartao {
                extra?.invoke(angulo)
                BotaoFerramenta(Icones.Desfazer, stringResource(R.string.desenho_desfazer), angulo, ligado = onDesfazer != null) { onDesfazer?.invoke() }
                BotaoFerramenta(Icones.Refazer, stringResource(R.string.desenho_refazer), angulo, ligado = onRefazer != null) { onRefazer?.invoke() }
                BotaoFerramenta(Icones.Certo, stringResource(R.string.comum_salvar), angulo, ligado = podeSalvar, ativo = podeSalvar, onClick = onSalvar)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).alpha(visivel).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            botoes.forEachIndexed { i, b ->
                val painel = b.painel ?: return@forEachIndexed
                // O painel nasce do botão que o abriu.
                val origem = TransformOrigin((i + 0.5f) / botoes.size, 1f)
                AnimatedVisibility(
                    aberto == b.id,
                    enter = scaleIn(spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium), 0.5f, origem) + fadeIn(),
                    exit = scaleOut(targetScale = 0.7f, transformOrigin = origem) + fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 8.dp,
                    ) {
                        Column(
                            Modifier.girarQuartos(quartos).widthIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) { painel { aberto = null } }
                    }
                }
            }
            Cartao(Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
                botoes.forEach { b ->
                    BotaoFerramenta(
                        b.icone, b.rotulo, angulo,
                        modifier = Modifier.weight(1f),
                        ativo = b.ativo,
                        marcado = aberto == b.id,
                        conteudo = b.conteudo,
                    ) {
                        b.agir?.invoke()
                        aberto = if (b.painel != null && aberto != b.id) b.id else null
                    }
                }
            }
        }
    }
}

@Composable
private fun Cartao(modifier: Modifier = Modifier, conteudo: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp,
    ) { Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically, content = conteudo) }
}

@Composable
fun BotaoFerramenta(
    icone: ImageVector?,
    rotulo: String,
    angulo: Float = 0f,
    modifier: Modifier = Modifier,
    ligado: Boolean = true,
    ativo: Boolean = false,
    marcado: Boolean = false,
    cor: Color = MaterialTheme.colorScheme.onSurface,
    conteudo: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .defaultMinSize(minWidth = 40.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (ativo) MaterialTheme.colorScheme.primary else if (marcado) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(enabled = ligado, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = rotulo; selected = ativo }
            .alpha(if (ligado) 1f else 0.35f),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.rotate(angulo), contentAlignment = Alignment.Center) {
            if (conteudo != null) conteudo()
            else if (icone != null) Icon(icone, null, Modifier.size(24.dp), tint = if (ativo) MaterialTheme.colorScheme.onPrimary else cor)
        }
    }
}

class OpcaoFerramenta(val valor: String, val nome: String, val icone: ImageVector? = null, val marcado: Boolean = false, val amostra: (@Composable () -> Unit)? = null)

/** Opções com ícone (ou amostra) e nome, em colunas iguais. */
@Composable
fun GradeOpcoes(opcoes: List<OpcaoFerramenta>, valor: String?, colunas: Int, onEscolher: (String) -> Unit) {
    opcoes.chunked(colunas).forEach { linha ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            linha.forEach { o ->
                val ativo = o.marcado || o.valor == valor
                val cor = if (ativo) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (ativo) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable(role = Role.Button) { onEscolher(o.valor) }
                        .semantics { selected = ativo }
                        .padding(vertical = 8.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (o.icone != null) Icon(o.icone, null, Modifier.size(26.dp), tint = cor) else o.amostra?.invoke()
                    Text(o.nome, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center, color = cor, fontWeight = FontWeight.Medium)
                }
            }
            repeat(colunas - linha.size) { Box(Modifier.weight(1f)) }
        }
    }
}

fun corDe(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Black)

@Composable
fun Bolinha(cor: String, lado: Dp = 24.dp) =
    Box(Modifier.size(lado).background(corDe(cor), CircleShape).border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), CircleShape))

/** Tons de escrever nas duas primeiras linhas; os pastel nas outras duas. */
@Composable
fun Paleta(valor: String?, onEscolher: (String) -> Unit) {
    val res = LocalContext.current
    RegrasDesenho.CORES.chunked(6).forEach { linha ->
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            linha.forEach { (nome, cor) ->
                val rotulo = remember(nome, res) { res.getString(res.resources.getIdentifier("desenho_cor_$nome", "string", res.packageName)) }
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .then(if (cor == valor) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                        .clickable(role = Role.Button) { onEscolher(cor) }
                        .semantics { contentDescription = rotulo; selected = cor == valor },
                    contentAlignment = Alignment.Center,
                ) { Bolinha(cor, 34.dp) }
            }
        }
    }
}
