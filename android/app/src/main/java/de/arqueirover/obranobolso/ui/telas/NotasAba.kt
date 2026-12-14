package de.arqueirover.obranobolso.ui.telas

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.arqueirover.obranobolso.R
import de.arqueirover.obranobolso.dados.FotoEntity
import de.arqueirover.obranobolso.dados.NotaEntity
import de.arqueirover.obranobolso.nucleo.Compartilhar
import de.arqueirover.obranobolso.nucleo.Midia
import de.arqueirover.obranobolso.ui.comum.BotaoWhatsApp
import de.arqueirover.obranobolso.ui.comum.Vazio
import de.arqueirover.obranobolso.ui.comum.dataLegivel

/** Notas em blocos de duas colunas, com as fotos das notas logo abaixo. */
@Composable
fun NotasAba(notas: List<NotaEntity>, fotos: List<FotoEntity>, nomes: Map<String, String>, acoes: AcoesGaleria) {
    if (notas.isEmpty() && fotos.isEmpty()) {
        Vazio(Icons.Rounded.Notes, stringResource(R.string.notas_vazio))
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Cada coluna tem altura própria, para os blocos se ajustarem sem buracos.
        listOf(0, 1).forEach { coluna ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                notas.filterIndexed { i, _ -> i % 2 == coluna }.forEach { BlocoNota(it) }
            }
        }
    }
    if (fotos.isNotEmpty()) Galeria(fotos, nomes, acoes)
}

@Composable
private fun BlocoNota(n: NotaEntity) {
    val (icone, tipo) = when {
        n.tipo == "audio" -> Icons.Rounded.Mic to R.string.notas_gravacao_audio
        n.tipo == "video" -> Icons.Rounded.Videocam to R.string.notas_gravacao_video
        n.tipo == "desenho" -> Icons.Rounded.Draw to R.string.notas_tipo_desenho
        else -> Icons.Rounded.NoteAlt to R.string.notas_tipo_nota
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(if (n.origem == "acesso_obra") R.string.notas_ponteiro_acesso else tipo),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (n.texto.isNotEmpty()) Text(n.texto, style = MaterialTheme.typography.bodyMedium)
            n.desenhoCaminhoPng?.let { caminho ->
                val imagem = remember(caminho) { BitmapFactory.decodeFile(caminho)?.asImageBitmap() }
                imagem?.let { Image(it, n.texto, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
            }
            n.midiaCaminho?.let { TocadorNota(n.tipo, it) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    dataLegivel(n.criadaEm),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BotaoWhatsApp(texto = n.texto) { contexto ->
                    val anexo = n.midiaCaminho ?: n.desenhoCaminhoPng
                    listOfNotNull(anexo?.let { Compartilhar.copiaDeArquivo(contexto, it, Midia.nomeBase("", "Nota", n.criadaEm)) })
                }
            }
        }
    }
}
