package de.arqueirover.obranobolso.core

import android.content.Context
import de.arqueirover.obranobolso.data.AppDatabase
import de.arqueirover.obranobolso.data.DocumentoEntity
import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.VideoAcessoEntity
import java.io.File

/** Uma obra (ou apartamento) com tudo o que é dela. */
class DadosEnvio(
    val obra: ObraEntity,
    val fotos: List<FotoEntity>,
    val videos: List<VideoAcessoEntity>,
    val notas: List<NotaEntity>,
    val equipamentos: List<EquipamentoEntity>,
    val documentos: List<DocumentoEntity>,
) {
    companion object {
        suspend fun ler(db: AppDatabase, obra: ObraEntity) = DadosEnvio(
            obra,
            db.obraDao().listarFotosDaObra(obra.id).filter { it.excluidoEm == null },
            db.obraDao().listarVideosDaObra(obra.id).filter { it.excluidoEm == null },
            db.obraDao().listarNotasDaObra(obra.id).filter { it.excluidoEm == null },
            db.obraDao().listarEquipamentosDaObra(obra.id).filter { it.excluidoEm == null },
            db.documentoDao().listarDaObra(obra.id).filter { it.excluidoEm == null },
        )
    }
}

/** Foto (vai em JPEG, com o texto por cima) ou outro arquivo, copiado como está. */
class ArquivoEnvio(val foto: FotoEntity?, val caminho: String, val nome: String)

class PassoEnvio(val id: String, val arquivos: List<ArquivoEnvio>, val texto: String, val existe: Boolean) {
    val partes get() = maxOf(1, (arquivos.size + EnvioObra.POR_PARTE - 1) / EnvioObra.POR_PARTE)
    fun parte(n: Int) = arquivos.drop(n * EnvioObra.POR_PARTE).take(EnvioObra.POR_PARTE)
}

class RotulosEnvio(val codigo: String, val item: String, val corte: String, val titulos: Map<String, String>)

/** Enviar a obra inteira pelo WhatsApp, em quatro passos (o mesmo do PC em `data/jobSend.ts`). */
object EnvioObra {
    val PASSOS = listOf("desenho", "equipamentos", "fotos", "acesso")

    /** Muitos arquivos de uma vez travam o WhatsApp: cada passo vai em partes deste tamanho. */
    const val POR_PARTE = 30

    private fun medida(m: String) = m.trim().let { if (it.lastOrNull()?.isDigit() == true) "$it cm" else it }

    private fun separar(d: DadosEnvio, nome: String, cliente: String): Map<String, List<ArquivoEnvio>> {
        val r = PASSOS.associateWith { mutableListOf<ArquivoEnvio>() }
        val nomes = Midia.nomes(d.fotos, nome, cliente)
        for (f in d.fotos) {
            val passo = when {
                f.contexto == "equipamento" || f.equipamentoId != null -> "equipamentos"
                f.contexto == "acesso_obra" -> "acesso"
                f.contexto == "desenho_tecnico" || f.contexto == "rascunho" -> "desenho"
                else -> "fotos"
            }
            r.getValue(passo) += ArquivoEnvio(f, f.caminhoLocal, nomes[f.id] ?: "${f.id}.jpg")
        }
        // Os nomes levam um número: dois arquivos do mesmo segundo não se substituem.
        d.documentos.forEachIndexed { i, x ->
            val base = Midia.nomeArquivo(File(x.nomeOriginal).nameWithoutExtension.ifBlank { "$nome PDF" })
            r.getValue(if (x.tipo != "project" && x.equipamentoId != null) "equipamentos" else "fotos") += ArquivoEnvio(null, x.caminhoLocal, "${base}_${i + 1}")
        }
        d.videos.forEachIndexed { i, v -> r.getValue("acesso") += ArquivoEnvio(null, v.caminhoLocal, "${Midia.nomeBase(nome, cliente, v.criadoEm)}_v${i + 1}") }
        d.notas.forEachIndexed { i, n ->
            listOfNotNull(n.desenhoCaminhoPng, n.midiaCaminho).forEach { r.getValue("fotos") += ArquivoEnvio(null, it, "${Midia.nomeBase(nome, cliente, n.criadaEm)}_n${i + 1}") }
        }
        return r
    }

    /**
     * [efetiva] e [equipamentos]: com o que a obra herda do prédio, para as mensagens;
     * [dados] e [apartamentos]: de quem são os arquivos.
     */
    fun passos(dados: DadosEnvio, efetiva: ObraEntity, equipamentos: List<EquipamentoEntity>, apartamentos: List<DadosEnvio>, rotulos: RotulosEnvio): List<PassoEnvio> {
        val obra = dados.obra
        val nome = RegrasObraNova.nomeAutomatico(efetiva.fo, efetiva.cliente, efetiva.donoDaObra, rotulos.codigo).ifBlank { efetiva.nome.uppercase() }
        val cabecalho = if (obra.predioId != null) "$nome – ${obra.nome.uppercase()}" else nome
        fun linhas(l: List<EquipamentoEntity>) = l.mapIndexed { i, e ->
            val produto = listOf(e.rotulo, e.marca, e.modelo).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
            "${rotulos.item} ${i + 1}: $produto" + if (e.medidaCorteCm.isBlank()) "" else " (${rotulos.corte} ${medida(e.medidaCorteCm)})"
        }
        val equip = linhas(equipamentos) + apartamentos.flatMap { a ->
            linhas(a.equipamentos).let { if (it.isEmpty()) it else listOf("", a.obra.nome.uppercase()) + it }
        }
        val acesso = (
            listOf(efetiva.morada.trim(), efetiva.localizacaoLink.orEmpty()) +
                dados.notas.filter { it.origem == "acesso_obra" && it.desenhoCaminhoPng == null && it.midiaCaminho == null }.map { TextoRico.semFormato(it.texto).trim() }
            ).filter { it.isNotEmpty() }
        fun titulo(p: String) = rotulos.titulos.getValue(p).uppercase()
        fun com(t: String, l: List<String>) = if (l.isEmpty()) t else "$t:\n${l.joinToString("\n").trim()}"
        val textos = mapOf(
            "desenho" to cabecalho,
            "equipamentos" to com(titulo("equipamentos"), equip),
            "fotos" to titulo("fotos"),
            "acesso" to com(titulo("acesso"), acesso),
        )
        val arquivos = listOf(separar(dados, cabecalho, "")) + apartamentos.map { separar(it, "$nome ${it.obra.nome}", "") }
        return PASSOS.map { id ->
            val meus = arquivos.flatMap { it.getValue(id) }
            PassoEnvio(id, meus, textos.getValue(id), meus.isNotEmpty() || (id == "equipamentos" && equip.isNotEmpty()) || (id == "acesso" && acesso.isNotEmpty()))
        }
    }

    /** Cópias prontas a enviar; o que ainda não está neste aparelho fica de fora. Fora da tela principal. */
    fun preparar(context: Context, arquivos: List<ArquivoEnvio>): List<File> = arquivos.mapNotNull { a ->
        if (a.foto != null) Compartilhar.copiasDeFotos(context, listOf(a.foto), mapOf(a.foto.id to a.nome)).firstOrNull()
        else if (a.caminho.isBlank()) null
        else Compartilhar.copiaDeArquivo(context, a.caminho, a.nome)
    }
}
