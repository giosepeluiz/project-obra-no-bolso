package de.arqueirover.obranobolso.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.core.ChecklistConferencia
import de.arqueirover.obranobolso.core.CodigoObra
import de.arqueirover.obranobolso.core.ItemConferenciaCfg
import de.arqueirover.obranobolso.core.RegrasLocal
import de.arqueirover.obranobolso.data.ConfigUsuario
import de.arqueirover.obranobolso.data.PreferenciasStore
import de.arqueirover.obranobolso.ui.common.DuplaConfirmacao
import de.arqueirover.obranobolso.ui.common.dataLegivel
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import java.io.ByteArrayOutputStream
import org.json.JSONObject

private val VERDE_CHECK = Color(0xFF16A34A)
private const val PREFIXO_DATA_PNG = "data:image/png;base64,"

/** Estado estruturado da conferência em `conferenciaJson`, mantendo retrocompatibilidade com os campos antigos. */
private class ConferenciaObra(json: String) {
    private val raiz = runCatching { JSONObject(json) }.getOrDefault(JSONObject())
    private val itensObj = raiz.optJSONObject("items") ?: raiz.optJSONObject("itens") ?: JSONObject()

    val assinaturaCliente: String? = (
        raiz.optString("clientSignature").takeIf { it.isNotEmpty() && !raiz.isNull("clientSignature") }
            ?: raiz.optString("assinaturaCliente").takeIf { it.isNotEmpty() && !raiz.isNull("assinaturaCliente") }
        )
    val assinaturaEm: String? = (
        raiz.optString("signedAt").takeIf { it.isNotEmpty() && !raiz.isNull("signedAt") }
            ?: raiz.optString("assinaturaEm").takeIf { it.isNotEmpty() && !raiz.isNull("assinaturaEm") }
        )

    fun marcado(obra: ObraEntity, id: String): Boolean {
        if (itensObj.has(id)) {
            val v = itensObj.optString(id)
            return v == "yes" || v == "sim"
        }
        return when (id) {
            "medidas" -> obra.conferenciaRegua == "yes" || obra.conferenciaRegua == "sim"
            "centro_equipamentos" -> obra.conferenciaCentros == "yes" || obra.conferenciaCentros == "sim"
            "rodatampos_forras" -> obra.conferenciaRtForra == "yes" || obra.conferenciaRtForra == "sim"
            "equipamentos" -> obra.conferenciaEquipamentos == "yes" || obra.conferenciaEquipamentos == "sim"
            "acesso_obra" -> obra.conferenciaAcesso == "yes" || obra.conferenciaAcesso == "sim"
            else -> false
        }
    }

    fun atualizarItem(id: String, marcado: Boolean): String {
        val copia = JSONObject(raiz.toString())
        val novosItens = JSONObject(itensObj.toString())
        val valor = if (marcado) "yes" else "missing"
        novosItens.put(id, valor)
        if (id == "cliente_acompanhou" && !marcado) {
            novosItens.put("cliente_aprovou_medidas", "missing")
        }
        copia.remove("itens")
        copia.put("items", novosItens)
        copia.put("updatedAt", RegrasLocal.agoraIsoUtc())
        return copia.toString()
    }

    fun atualizarAssinatura(dataUrl: String?, quando: String?): String {
        val copia = JSONObject(raiz.toString())
        copia.remove("assinaturaCliente")
        copia.remove("assinaturaEm")
        if (dataUrl == null) {
            copia.remove("clientSignature")
            copia.remove("signedAt")
        } else {
            copia.put("clientSignature", dataUrl)
            copia.put("signedAt", quando ?: RegrasLocal.agoraIsoUtc())
        }
        copia.put("updatedAt", RegrasLocal.agoraIsoUtc())
        return copia.toString()
    }
}

private fun legendaAssinatura(obra: ObraEntity, rotulo: String = CodigoObra.PADRAO): String {
    val foTexto = CodigoObra.comRotulo(obra.fo, rotulo)
    val pessoas = listOf(obra.cliente.trim(), obra.donoDaObra.trim()).filter { it.isNotEmpty() }.joinToString(" – ")
    return listOf(foTexto, pessoas).filter { it.isNotEmpty() }.joinToString(" · ")
}

@Composable
private fun rotuloCentroEquipamentos(equipamentos: List<EquipamentoEntity>): String {
    val ativos = equipamentos.asSequence().filter { it.excluidoEm == null }.map { it.categoriaId }.toSet()
    val encontrados = buildList {
        if ("lava-loica" in ativos) add(stringResource(R.string.conferencia_centro_lava_loica))
        if ("tanque" in ativos) add(stringResource(R.string.conferencia_centro_tanque))
        if ("lavatorio-wc" in ativos) add(stringResource(R.string.conferencia_centro_lavatorio))
        if ("placa" in ativos || "placa-extra" in ativos) add(stringResource(R.string.conferencia_centro_placa))
    }
    if (encontrados.isEmpty()) return stringResource(R.string.conferencia_centro_padrao)
    val conector = stringResource(R.string.conferencia_centro_conector)
    val texto = if (encontrados.size == 1) {
        encontrados.first()
    } else {
        "${encontrados.dropLast(1).joinToString(", ")}$conector${encontrados.last()}"
    }
    return stringResource(R.string.conferencia_centro_prefixo, texto)
}

/** Nome do grupo: os três de fábrica são traduzidos; um grupo criado pela pessoa aparece como foi escrito. */
@Composable
private fun tituloGrupoConferencia(grupo: String): String = when (grupo) {
    "countertop" -> stringResource(R.string.conferencia_grupo_bancada)
    "finishes" -> stringResource(R.string.conferencia_grupo_acabamentos)
    "logistics" -> stringResource(R.string.conferencia_grupo_logistica)
    else -> grupo
}

/** Texto do item: o escolhido pela pessoa ou, se vazio, o texto traduzido do app. */
@Composable
private fun rotuloItemConferencia(item: ItemConferenciaCfg, centroEquipamentos: String): String {
    if (item.rotulo.isNotBlank()) return item.rotulo
    val res = when (item.id) {
        "medidas" -> R.string.conferencia_medidas
        "modulos_moveis" -> R.string.conferencia_modulos_moveis
        "rodatampos_forras" -> R.string.conferencia_rodatampos_forras
        "rasgos_rebaixo" -> R.string.conferencia_rasgos_rebaixo
        "acessorios_bancada" -> R.string.conferencia_acessorios_bancada
        "tomadas" -> R.string.conferencia_tomadas
        "equipamentos" -> R.string.conferencia_equipamentos
        "fotos_obra" -> R.string.conferencia_fotos_obra
        "acesso_obra" -> R.string.conferencia_acesso_obra
        "elevadores_escadas" -> R.string.conferencia_elevadores_escadas
        "estacionamento" -> R.string.conferencia_estacionamento
        else -> null
    }
    return if (item.id == "centro_equipamentos") centroEquipamentos else res?.let { stringResource(it) } ?: item.id
}

/** Conferência em grupos com check verde, adaptação pelos equipamentos e assinatura do cliente. */
@Composable
fun ConferenciaAba(
    obra: ObraEntity,
    equipamentos: List<EquipamentoEntity>,
    onSalvar: (ObraEntity) -> Unit,
) {
    val conf = remember(obra.conferenciaJson) { ConferenciaObra(obra.conferenciaJson) }
    var abrindoAssinatura by remember { mutableStateOf(false) }

    // A lista pode ter sido editada em Personalizar; sem edição vale a lista de sempre.
    val contexto = LocalContext.current
    val cfgUsuario by remember { PreferenciasStore(contexto).configFlow }.collectAsState(initial = ConfigUsuario())
    val listaSalva = remember(cfgUsuario.checklistConferenciaJson) { ChecklistConferencia.deJson(cfgUsuario.checklistConferenciaJson) }
    val centroEquip = rotuloCentroEquipamentos(equipamentos)
    val grupos = ChecklistConferencia.visiveisPorGrupo(listaSalva).map { (grupo, itens) ->
        tituloGrupoConferencia(grupo) to itens.map { it.id to rotuloItemConferencia(it, centroEquip) }
    }

    fun salvarItem(id: String, marcado: Boolean) {
        val valor = if (marcado) "sim" else "falta"
        val novoJson = conf.atualizarItem(id, marcado)
        var atualizada = obra.copy(
            conferenciaJson = novoJson,
            atualizadoEm = RegrasLocal.agoraIsoUtc(),
            versao = obra.versao + 1L,
        )
        atualizada = when (id) {
            "medidas" -> atualizada.copy(conferenciaRegua = valor)
            "centro_equipamentos" -> atualizada.copy(conferenciaCentros = valor)
            "rodatampos_forras" -> atualizada.copy(conferenciaRtForra = valor)
            "equipamentos" -> atualizada.copy(conferenciaEquipamentos = valor)
            "acesso_obra" -> atualizada.copy(conferenciaAcesso = valor)
            else -> atualizada
        }
        onSalvar(atualizada)
    }

    // Aviso explicando que o checklist indica o que foi conferido na visita, e não obrigatoriedade.
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                stringResource(R.string.conferencia_aviso_checklist),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }

    grupos.forEach { (tituloGrupo, itens) ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    tituloGrupo,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                itens.forEachIndexed { idx, (id, rotulo) ->
                    LinhaCheckVerde(
                        rotulo = rotulo,
                        marcado = conf.marcado(obra, id),
                        onAlternar = { salvarItem(id, it) },
                    )
                    if (idx < itens.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }
        }
    }

    // Bloco à parte para confirmação e assinatura do cliente.
    val acompanhou = conf.marcado(obra, "cliente_acompanhou")
    val aprovou = acompanhou && conf.marcado(obra, "cliente_aprovou_medidas")
    val forneceu = conf.marcado(obra, "cliente_forneceu_projeto")
    val temAssinatura = conf.assinaturaCliente != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.conferencia_grupo_cliente),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            LinhaCheckVerde(
                rotulo = stringResource(R.string.conferencia_cliente_acompanhou),
                marcado = acompanhou,
                onAlternar = { salvarItem("cliente_acompanhou", it) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            LinhaCheckVerde(
                rotulo = stringResource(R.string.conferencia_cliente_aprovou_medidas),
                marcado = aprovou,
                desabilitado = !acompanhou,
                onAlternar = { salvarItem("cliente_aprovou_medidas", it) },
                extra = {
                    if (aprovou) {
                        IconButton(onClick = { abrindoAssinatura = true }) {
                            Icon(
                                Icons.Rounded.Draw,
                                contentDescription = stringResource(R.string.conferencia_assinar_cliente),
                                tint = if (temAssinatura) VERDE_CHECK else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            LinhaCheckVerde(
                rotulo = stringResource(R.string.conferencia_cliente_forneceu_projeto),
                marcado = forneceu,
                onAlternar = { salvarItem("cliente_forneceu_projeto", it) },
            )
        }
    }

    if (abrindoAssinatura) {
        DialogoAssinaturaCliente(
            obra = obra,
            assinaturaAtual = conf.assinaturaCliente,
            assinaturaEm = conf.assinaturaEm,
            onFechar = { abrindoAssinatura = false },
            onSalvar = { dataUrl ->
                val agora = RegrasLocal.agoraIsoUtc()
                onSalvar(
                    obra.copy(
                        conferenciaJson = conf.atualizarAssinatura(dataUrl, agora.takeIf { dataUrl != null }),
                        atualizadoEm = agora,
                        versao = obra.versao + 1L,
                    )
                )
            },
        )
    }
}

@Composable
private fun LinhaCheckVerde(
    rotulo: String,
    marcado: Boolean,
    desabilitado: Boolean = false,
    onAlternar: (Boolean) -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .alpha(if (desabilitado) 0.45f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = !desabilitado, role = Role.Checkbox) { onAlternar(!marcado) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(24.dp),
                shape = RoundedCornerShape(6.dp),
                color = if (marcado) VERDE_CHECK else Color.Transparent,
                border = BorderStroke(2.dp, if (marcado) VERDE_CHECK else MaterialTheme.colorScheme.outline),
            ) {
                if (marcado) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Text(
                rotulo,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        extra?.invoke()
    }
}

@Composable
private fun DialogoAssinaturaCliente(
    obra: ObraEntity,
    assinaturaAtual: String?,
    assinaturaEm: String?,
    onFechar: () -> Unit,
    onSalvar: (String?) -> Unit,
) {
    val contextoAssinatura = LocalContext.current
    val rotuloCodigo by remember { PreferenciasStore(contextoAssinatura).configFlow }.collectAsState(initial = ConfigUsuario())
    val legenda = remember(obra, rotuloCodigo.rotuloCodigo) { legendaAssinatura(obra, rotuloCodigo.rotuloCodigo) }
    var confirmarRefazer by remember { mutableStateOf(false) }

    if (confirmarRefazer) {
        DuplaConfirmacao(
            pergunta = "${stringResource(R.string.conferencia_assinatura_refazer)}?",
            onConfirmar = {
                confirmarRefazer = false
                onSalvar(null)
            },
            onFechar = { confirmarRefazer = false },
        )
    }

    Dialog(onDismissRequest = onFechar) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.conferencia_assinatura_titulo), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (assinaturaAtual != null) {
                    val bmp = remember(assinaturaAtual) {
                        val b64 = assinaturaAtual.removePrefix(PREFIXO_DATA_PNG)
                        runCatching {
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        }.getOrNull()
                    }
                    Surface(
                        shape = FormaBotao,
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            bmp?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = stringResource(R.string.conferencia_assinatura_titulo),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(170.dp),
                                )
                            }
                            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Color(0xFF94A3B8))
                            Text(
                                legenda.ifEmpty { stringResource(R.string.conferencia_assinatura_titulo) },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF334155),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    assinaturaEm?.let {
                        Text(
                            dataLegivel(it),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        OutlinedButton(onClick = { confirmarRefazer = true }, shape = FormaBotao) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.conferencia_assinatura_refazer))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = onFechar, shape = FormaBotao) {
                            Text(stringResource(R.string.comum_fechar))
                        }
                    }
                } else {
                    val tracos = remember { mutableStateListOf<List<Offset>>() }
                    var emCurso by remember { mutableStateOf<List<Offset>>(emptyList()) }
                    var tamanho by remember { mutableStateOf(IntSize(640, 240)) }

                    Text(
                        stringResource(R.string.conferencia_assinatura_instrucao),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = FormaBotao,
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .background(Color.White)
                                    .border(1.dp, Color(0xFFE2E8F0), FormaBotao)
                                    .clipToBounds()
                                    .onSizeChanged { if (it.width > 0 && it.height > 0) tamanho = it }
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { p -> emCurso = listOf(p) },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                emCurso = emCurso + change.position
                                            },
                                            onDragEnd = {
                                                if (emCurso.isNotEmpty()) tracos.add(emCurso)
                                                emCurso = emptyList()
                                            },
                                            onDragCancel = { emCurso = emptyList() },
                                        )
                                    },
                            ) {
                                Canvas(Modifier.fillMaxSize()) {
                                    // Linha guia para assinar acima dela.
                                    val yLinha = size.height * 0.78f
                                    drawLine(
                                        color = Color(0xFF64748B),
                                        start = Offset(24f, yLinha),
                                        end = Offset(size.width - 24f, yLinha),
                                        strokeWidth = 2f,
                                    )
                                    fun desenhar(pts: List<Offset>) {
                                        if (pts.isEmpty()) return
                                        if (pts.size == 1) {
                                            drawCircle(Color(0xFF111827), radius = 3.5f, center = pts.first())
                                            return
                                        }
                                        val caminho = Path().apply {
                                            moveTo(pts.first().x, pts.first().y)
                                            pts.drop(1).forEach { lineTo(it.x, it.y) }
                                        }
                                        drawPath(caminho, Color(0xFF111827), style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                    tracos.forEach(::desenhar)
                                    desenhar(emCurso)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                legenda.ifEmpty { stringResource(R.string.conferencia_assinatura_titulo) },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF334155),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { tracos.clear(); emCurso = emptyList() }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.conferencia_assinatura_limpar))
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onFechar) { Text(stringResource(R.string.comum_cancelar)) }
                        Spacer(Modifier.width(4.dp))
                        Button(
                            enabled = tracos.isNotEmpty(),
                            shape = FormaBotao,
                            onClick = {
                                val bmp = Bitmap.createBitmap(tamanho.width.coerceAtLeast(1), tamanho.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                                val canvas = android.graphics.Canvas(bmp)
                                canvas.drawColor(android.graphics.Color.WHITE)
                                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.parseColor("#111827")
                                    strokeWidth = 6f
                                    style = Paint.Style.STROKE
                                    strokeCap = Paint.Cap.ROUND
                                    strokeJoin = Paint.Join.ROUND
                                }
                                tracos.forEach { pts ->
                                    if (pts.size == 1) {
                                        canvas.drawCircle(pts.first().x, pts.first().y, 3.5f, paint)
                                    } else if (pts.size > 1) {
                                        val p = android.graphics.Path().apply {
                                            moveTo(pts.first().x, pts.first().y)
                                            pts.drop(1).forEach { lineTo(it.x, it.y) }
                                        }
                                        canvas.drawPath(p, paint)
                                    }
                                }
                                val out = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                                bmp.recycle()
                                val dataUrl = PREFIXO_DATA_PNG + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                                onSalvar(dataUrl)
                                onFechar()
                            },
                        ) {
                            Text(stringResource(R.string.comum_confirmar))
                        }
                    }
                }
            }
        }
    }
}
