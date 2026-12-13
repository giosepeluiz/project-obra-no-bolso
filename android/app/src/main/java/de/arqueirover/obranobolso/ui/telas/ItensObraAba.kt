package de.arqueirover.obranobolso.ui.telas

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.dados.EquipamentoEntity
import de.arqueirover.obranobolso.dados.FotoEntity
import de.arqueirover.obranobolso.dados.ItemChecklistEntity
import de.arqueirover.obranobolso.dados.ItensObra
import de.arqueirover.obranobolso.dados.Resposta
import androidx.compose.runtime.key

/** Botões de escolha única; tocar de novo na escolhida volta a "sem resposta". */
@Composable
private fun <T> Escolha(rotulo: String, valor: T?, opcoes: List<Pair<T, Int>>, onEscolher: (T?) -> Unit) {
    Text(rotulo, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        opcoes.forEach { (v, texto) ->
            val escolhida = valor == v
            OutlinedButton(
                onClick = { onEscolher(if (escolhida) null else v) },
                border = BorderStroke(
                    if (escolhida) 2.dp else 1.dp,
                    if (escolhida) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
            ) { Text((if (escolhida) "✓ " else "") + stringResource(texto)) }
        }
    }
}

/** Campo que grava sozinho ao perder o foco (não há botão "Salvar"). */
@Composable
private fun CampoAutomatico(rotulo: String, inicial: String, limite: Int, onGravar: (String) -> Unit) {
    var texto by remember(inicial) { mutableStateOf(inicial) }
    var focado by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = texto,
        onValueChange = { texto = it.take(limite) },
        label = { Text(rotulo) },
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (focado && !it.isFocused && texto.trim() != inicial) onGravar(texto.trim())
            focado = it.isFocused
        },
    )
}

private val NOMES_FABRICA = mapOf(
    "rodatampos" to R.string.itens_f_rodatampos,
    "rasgos" to R.string.itens_f_rasgos,
    "rebaixo" to R.string.itens_f_rebaixo,
    "doseador" to R.string.itens_f_doseador,
    "triturador" to R.string.itens_f_triturador,
    "tomada-bancada" to R.string.itens_f_tomada_bancada,
    "estacionamento" to R.string.itens_f_estacionamento,
    "mais-pessoas" to R.string.itens_f_mais_pessoas,
    "carro" to R.string.itens_f_carro,
    "grua" to R.string.itens_f_grua,
    "elevador" to R.string.itens_f_elevador,
    "escadas" to R.string.itens_f_escadas,
)

/** Nome digitado pela pessoa ou, nos itens de fábrica, o traduzido. */
@Composable
fun nomeDoItem(item: ItemChecklistEntity): String =
    item.rotulo.ifEmpty { NOMES_FABRICA[item.id]?.let { stringResource(it) } ?: item.id }

private val SIM_NAO = listOf(true to R.string.itens_sim, false to R.string.itens_nao)

@Composable
fun ItensObraAba(
    itens: ItensObra,
    lista: List<ItemChecklistEntity>,
    tomada: EquipamentoEntity?,
    fotos: List<FotoEntity>,
    onResponder: (itemId: String, resposta: Resposta) -> Unit,
    onGerenciar: () -> Unit,
    onModelo: (EquipamentoEntity, String) -> Unit,
    onFotografar: () -> Unit,
) {
    OutlinedButton(onClick = onGerenciar, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
        Text(stringResource(R.string.itens_gerenciar))
    }
    listOf("bancada" to R.string.itens_bancada, "logistica" to R.string.itens_logistica).forEach { (grupo, titulo) ->
        Text(stringResource(titulo), style = MaterialTheme.typography.titleMedium)
        lista.filter { it.grupo == grupo && (it.excluidoEm == null || itens.respondido(it.id)) }.forEach { item ->
            key(item.id) {
                Item(item, itens.resposta(item.id)) { onResponder(item.id, it) }
                if (item.id == "tomada-bancada" && itens.resposta(item.id).tem == true && tomada != null) {
                    DetalhesTomada(tomada, fotos, onModelo, onFotografar)
                }
            }
        }
    }
}

@Composable
private fun Item(item: ItemChecklistEntity, r: Resposta, onResponder: (Resposta) -> Unit) {
    val nome = nomeDoItem(item)
    if (item.tipo == "nivel") {
        Escolha(
            nome,
            r.nivel,
            listOf("facil" to R.string.itens_facil, "medio" to R.string.itens_medio, "dificil" to R.string.itens_dificil),
        ) { onResponder(r.copy(nivel = it)) }
        CampoAutomatico("$nome: ${stringResource(R.string.itens_observacao)}", r.obs, 500) {
            onResponder(r.copy(obs = it))
        }
        return
    }
    Escolha(nome, r.tem, SIM_NAO) { onResponder(r.copy(tem = it)) }
    if (item.tipo == "lado" && r.tem == true) {
        Escolha(
            "$nome: ${stringResource(R.string.itens_lado)}",
            r.lado,
            listOf("esquerda" to R.string.itens_esquerda, "direita" to R.string.itens_direita),
        ) { onResponder(r.copy(lado = it)) }
    }
}

@Composable
private fun DetalhesTomada(
    tomada: EquipamentoEntity,
    fotos: List<FotoEntity>,
    onModelo: (EquipamentoEntity, String) -> Unit,
    onFotografar: () -> Unit,
) {
    CampoAutomatico(stringResource(R.string.itens_modelo_tomada), tomada.modelo, 200) { onModelo(tomada, it) }
    OutlinedButton(onClick = onFotografar, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)) {
        Text("${stringResource(R.string.itens_fotos_tomada)} (${fotos.size})")
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fotos.forEach { f ->
            val imagem = remember(f.id) {
                f.caminhoMiniatura?.let { BitmapFactory.decodeFile(it) }?.asImageBitmap()
            }
            imagem?.let { Image(it, stringResource(R.string.itens_f_tomada_bancada), Modifier.size(80.dp)) }
        }
    }
}
