package de.arqueirover.obranobolso.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.core.Catalogo
import de.arqueirover.obranobolso.core.ErroPredio
import de.arqueirover.obranobolso.core.RegrasPredio
import de.arqueirover.obranobolso.core.SugestoesApartamento
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.ItemChecklistEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.ui.common.Icones
import de.arqueirover.obranobolso.ui.common.Vazio
import de.arqueirover.obranobolso.ui.theme.FormaBotao
import kotlinx.coroutines.launch

/** Frase que explica de onde vem o que está na tela (prédio → apartamentos). */
@Composable
fun DicaHeranca(texto: Int) {
    Text(stringResource(texto), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Etiqueta "Igual ao prédio", "Diferente do prédio" ou "Só neste apartamento". */
@Composable
fun SeloHeranca(texto: Int, destaque: Boolean = true) {
    Surface(
        shape = FormaBotao,
        color = if (destaque) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (destaque) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            stringResource(texto),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun textoErroPredio(e: ErroPredio): String = when (e.motivo) {
    ErroPredio.Motivo.SEM_NOME -> stringResource(R.string.predio_nomes_dica)
    ErroPredio.Motivo.NOME_LONGO -> stringResource(R.string.predio_erro_longo).replace("{nome}", e.nome)
    ErroPredio.Motivo.DEMAIS -> stringResource(R.string.predio_erro_demais)
    ErroPredio.Motivo.REPETIDO -> stringResource(R.string.predio_erro_repetido).replace("{nome}", e.nome)
}

/** O que o apartamento tem de diferente do prédio, em frases curtas (mesma ordem do PC). */
@Composable
private fun diferencas(
    apto: ObraEntity,
    proprios: List<EquipamentoEntity>,
    doPredio: List<EquipamentoEntity>,
    itens: List<ItemChecklistEntity>,
): List<String> {
    val ocultos = RegrasPredio.ocultos(apto)
    val campos = listOf(
        R.string.campo_codigo to apto.fo, R.string.campo_orc to apto.orc, R.string.campo_cliente to apto.cliente,
        R.string.campo_dono_obra to apto.donoDaObra, R.string.campo_telefone to apto.telefone,
        R.string.campo_telefone_dono to apto.telefoneDono, R.string.campo_contato to apto.contato, R.string.campo_material to apto.material,
        R.string.campo_espessura to apto.espessura, R.string.campo_frentes to apto.frentes, R.string.campo_pormenores to apto.pormenores,
        R.string.campo_data_visita to apto.dataVisita, R.string.campo_tecnico to apto.tecnico, R.string.campo_morada to apto.morada,
    )
    val respostas = ItensObra(apto.itensJson)
    val semItem = stringResource(R.string.predio_sem_item)
    return buildList {
        doPredio.filter { it.id in ocultos }.forEach { add(semItem.replace("{item}", it.rotulo)) }
        proprios.forEach { add("${it.rotulo}: ${Catalogo.nomeCompleto(it.marca, it.modelo, it.medidaCorteCm, it.referencia, it.categoriaId).ifBlank { "—" }}") }
        campos.filter { it.second.isNotBlank() }.forEach { (nome, valor) -> add("${stringResource(nome)}: ${valor.trim()}") }
        itens.filter { respostas.respondido(it.id) }.forEach { item ->
            val r = respostas.resposta(item.id)
            val lado = when (r.lado) {
                "left" -> stringResource(R.string.itens_esquerda)
                "right" -> stringResource(R.string.itens_direita)
                else -> ""
            }
            val valor = listOf(stringResource(if (r.tem == true) R.string.comum_sim else R.string.comum_nao), lado, r.obs)
            add("${nomeDoItem(item)}: ${valor.filter { it.isNotBlank() }.joinToString(" · ")}")
        }
    }
}

private fun nomeOrdem(ordem: String): Int = when (ordem) {
    "desc" -> R.string.predio_ordem_desc
    "measured" -> R.string.predio_ordem_medicao
    "pending" -> R.string.predio_ordem_pendentes
    else -> R.string.predio_ordem_asc
}

/** Aba Apartamentos do prédio: progresso e um cartão por apartamento, com o que ele tem de diferente. */
@Composable
fun PredioAba(
    apartamentos: List<ObraEntity>,
    equipamentosDoPredio: List<EquipamentoEntity>,
    equipamentosDosApartamentos: List<EquipamentoEntity>,
    itens: List<ItemChecklistEntity>,
    ordem: String,
    onOrdem: (String) -> Unit,
    onAbrir: (String) -> Unit,
    onAdicionar: () -> Unit,
) {
    if (apartamentos.isEmpty()) {
        Vazio(Icones.Predio, stringResource(R.string.predio_vazio_novo))
        Button(onClick = onAdicionar, shape = FormaBotao, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
            Text(stringResource(R.string.predio_adicionar))
        }
        return
    }
    val prontos = apartamentos.count { it.estado == "concluida" }
    Text(
        stringResource(R.string.predio_progresso).replace("{n}", "$prontos").replace("{total}", "${apartamentos.size}"),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    LinearProgressIndicator(progress = { prontos.toFloat() / apartamentos.size }, modifier = Modifier.fillMaxWidth())
    DicaHeranca(R.string.predio_explicacao)
    if (apartamentos.size > 1) {
        val opcoes = RegrasPredio.ORDENS.map { it to stringResource(nomeOrdem(it)) }
        SeletorSuspenso(stringResource(nomeOrdem(ordem)), opcoes, rotulo = stringResource(R.string.lista_ordenar), onEscolher = onOrdem)
    }
    apartamentos.forEach { apto ->
        val pronto = apto.estado == "concluida"
        val proprios = equipamentosDosApartamentos.filter { it.obraId == apto.id }
        val lista = diferencas(apto, proprios, equipamentosDoPredio, itens)
        Card(
            onClick = { onAbrir(apto.id) },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    if (pronto) Icones.CertoCheio else Icones.Circulo,
                    contentDescription = estadoLegivel(apto.estado),
                    tint = if (pronto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(apto.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (lista.isEmpty()) {
                        Text(stringResource(R.string.predio_igual), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    lista.take(3).forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (lista.size > 3) {
                        Text(
                            stringResource(R.string.predio_mais_diferencas).replace("{n}", "${lista.size - 3}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(Icones.VDir, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Um ou vários apartamentos: nomes escritos (com sugestões) ou preenchidos por andares e lados. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovosApartamentosDialog(
    onAdicionar: suspend (List<String>) -> Unit,
    onFechar: () -> Unit,
    /** Nomes que o prédio já tem: ensinam o padrão às sugestões. */
    existentes: List<String> = emptyList(),
) {
    // Com a posição do cursor: depois de uma sugestão, ele vai para o fim.
    var campo by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    val texto = campo.text
    fun escrever(novo: String) { campo = TextFieldValue(novo, TextRange(novo.length)) }
    var de by rememberSaveable { mutableStateOf("1") }
    var ate by rememberSaveable { mutableStateOf("") }
    var lados by rememberSaveable { mutableStateOf("") }
    var erro by remember { mutableStateOf<ErroPredio?>(null) }
    var gravando by remember { mutableStateOf(false) }
    var descartar by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val escritos = RegrasPredio.separarNomes(texto)
    val nomes = remember(texto) { escritos.map(SugestoesApartamento::corrigir) }
    val corrigidos = escritos.zip(nomes).filter { (antes, depois) -> antes != depois }
    val sugestoes = remember(texto, existentes) { SugestoesApartamento.sugerir(texto, existentes) }
    val gerados = RegrasPredio.gerarNomes(de.toIntOrNull(), ate.toIntOrNull(), lados)
    val fechar = { if (texto.isNotBlank()) descartar = true else onFechar() }
    if (descartar) DialogoDescartar({ descartar = false }, onFechar)

    AlertDialog(
        onDismissRequest = fechar,
        title = { Text(stringResource(R.string.predio_adicionar)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = campo,
                    onValueChange = { if (it.text.length <= 20_000) campo = it; erro = null },
                    label = { Text(stringResource(R.string.predio_nomes_rotulo)) },
                    placeholder = { Text(stringResource(R.string.predio_apartamento_placeholder)) },
                    supportingText = { Text(stringResource(R.string.predio_nomes_dica)) },
                    isError = erro != null,
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                )
                if (sugestoes.isNotEmpty()) {
                    val rotulo = stringResource(R.string.predio_sugestoes)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.semantics { contentDescription = rotulo }) {
                        sugestoes.forEach { s ->
                            SuggestionChip(onClick = { escrever(SugestoesApartamento.aplicar(texto, s)); erro = null }, label = { Text(s.trim()) })
                        }
                    }
                }
                if (corrigidos.isNotEmpty()) {
                    Text(
                        stringResource(R.string.predio_corrigido).replace("{nomes}", corrigidos.joinToString { (antes, depois) -> "$antes → $depois" }),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                erro?.let {
                    Text(textoErroPredio(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                HorizontalDivider()
                Text(stringResource(R.string.predio_gerar), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val numero = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(de, { v -> de = v.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.predio_andar_de)) }, singleLine = true, keyboardOptions = numero, modifier = Modifier.weight(1f))
                    OutlinedTextField(ate, { v -> ate = v.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.predio_andar_ate)) }, singleLine = true, keyboardOptions = numero, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(lados, { lados = it.take(100) }, label = { Text(stringResource(R.string.predio_lados)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    enabled = gerados.isNotEmpty(),
                    onClick = {
                        // Junta ao que já foi escrito, sem repetir.
                        escrever((nomes + gerados).distinctBy { it.uppercase() }.joinToString("\n"))
                        erro = null
                    },
                    shape = FormaBotao,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                ) { Text(stringResource(R.string.predio_gerar_botao)) }
            }
        },
        confirmButton = {
            Button(
                enabled = nomes.isNotEmpty() && !gravando,
                shape = FormaBotao,
                onClick = {
                    gravando = true
                    scope.launch {
                        try {
                            onAdicionar(nomes)
                            onFechar()
                        } catch (e: ErroPredio) {
                            erro = e
                        } finally {
                            gravando = false
                        }
                    }
                },
            ) { Text(stringResource(R.string.comum_adicionar) + if (nomes.isEmpty()) "" else " (${nomes.size})") }
        },
        dismissButton = { TextButton(onClick = fechar) { Text(stringResource(R.string.comum_cancelar)) } },
    )
}

/** Equipamento do prédio que este apartamento não tem: riscado da lista, com o caminho de volta. */
@Composable
fun CartaoSemEquipamento(eq: EquipamentoEntity, onVoltar: () -> Unit) {
    val nome = stringResource(R.string.predio_sem_item).replace("{item}", eq.rotulo)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icones.Proibido, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(nome, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                SeloHeranca(R.string.predio_diferente)
            }
            BotaoVoltarIgual(onVoltar)
        }
    }
}

@Composable
fun BotaoVoltarIgual(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
        Icon(Icones.Desfazer, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.predio_voltar_igual), modifier = Modifier.padding(start = 6.dp))
    }
}
