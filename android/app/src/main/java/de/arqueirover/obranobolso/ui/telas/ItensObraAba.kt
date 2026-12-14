package de.arqueirover.obranobolso.ui.telas

import android.graphics.BitmapFactory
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import de.arqueirover.obranobolso.ui.comum.CampoAutomatico
import de.arqueirover.obranobolso.ui.comum.LinhaInterruptor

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
    "dificuldade-escadas" to R.string.itens_f_dificuldade_escadas,
    "escadas" to R.string.itens_f_escadas,
)

/** Nome digitado pela pessoa ou, nos itens de fábrica, o traduzido. */
@Composable
fun nomeDoItem(item: ItemChecklistEntity): String =
    item.rotulo.ifEmpty { NOMES_FABRICA[item.id]?.let { stringResource(it) } ?: item.id }

/** Checklist em interruptores; os mesmos dados aparecem em qualquer tela que o mostre. */
@Composable
fun ItensObraAba(
    itens: ItensObra,
    lista: List<ItemChecklistEntity>,
    onResponder: (itemId: String, resposta: Resposta) -> Unit,
    onGerenciar: () -> Unit,
    grupos: List<String> = listOf("bancada", "logistica"),
    tomada: EquipamentoEntity? = null,
    fotos: List<FotoEntity> = emptyList(),
    onModelo: (EquipamentoEntity, String) -> Unit = { _, _ -> },
    onFotografar: () -> Unit = {},
) {
    grupos.forEach { grupo ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (grupo == "bancada") R.string.itens_bancada else R.string.itens_logistica),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onGerenciar) {
                Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.itens_gerenciar))
            }
        }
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
        // Itens com nota: ligado mostra a caixa de texto. Respostas antigas "médio/difícil" contam como ligado.
        val ligado = r.tem ?: (r.nivel == "medio" || r.nivel == "dificil")
        LinhaInterruptor(nome, ligado, { onResponder(r.copy(tem = it, nivel = null)) })
        if (ligado) {
            CampoAutomatico(stringResource(R.string.itens_observacao), r.obs, 500, { onResponder(r.copy(tem = true, nivel = null, obs = it)) })
        }
        return
    }
    LinhaInterruptor(nome, r.tem == true, { onResponder(r.copy(tem = it)) }) {
        if (item.tipo == "lado" && r.tem == true) {
            listOf("esquerda" to R.string.itens_esquerda, "direita" to R.string.itens_direita).forEach { (v, texto) ->
                FilterChip(
                    selected = r.lado == v,
                    onClick = { onResponder(r.copy(lado = if (r.lado == v) null else v)) },
                    label = { Text(stringResource(texto)) },
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun DetalhesTomada(
    tomada: EquipamentoEntity,
    fotos: List<FotoEntity>,
    onModelo: (EquipamentoEntity, String) -> Unit,
    onFotografar: () -> Unit,
) {
    CampoAutomatico(stringResource(R.string.itens_modelo_tomada), tomada.modelo, 200, { onModelo(tomada, it) })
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
