package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.FotoEntity
import de.arqueirover.obranobolso.data.ItensObra
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.ObraEntity
import de.arqueirover.obranobolso.data.Resposta
import de.arqueirover.obranobolso.data.VideoAcessoEntity
import org.json.JSONArray
import java.text.Normalizer
import java.time.OffsetDateTime
import java.util.Locale

/** Como um equipamento do prédio vale num apartamento. */
enum class EquipamentoNoApartamento { IGUAL, DIFERENTE, SEM_ELE }

/** Pedido recusado; `motivo` escolhe o texto traduzido da tela. */
class ErroPredio(val motivo: Motivo, val nome: String = "") : IllegalArgumentException("$motivo $nome".trim()) {
    enum class Motivo { SEM_NOME, NOME_LONGO, DEMAIS, REPETIDO }
}

/**
 * Prédio e apartamentos, com as mesmas regras do PC (`core/src/rules/building.rs`): cada apartamento
 * é uma obra completa (`ObraEntity.predioId`) que herda do prédio tudo o que não foi marcado como
 * diferente. Nada herdado é gravado no apartamento: por isso uma mudança no prédio chega a todos.
 */
object RegrasPredio {
    const val MAX_NOME = 60
    const val MAX_POR_VEZ = 200

    /** Limpa e confere os nomes; um nome errado recusa o pedido inteiro, para nunca criar só metade. */
    fun validarNomes(pedidos: List<String>, existentes: List<String>): List<String> {
        val nomes = pedidos.map(::limparNome).filter { it.isNotEmpty() }
        if (nomes.isEmpty()) throw ErroPredio(ErroPredio.Motivo.SEM_NOME)
        if (nomes.size > MAX_POR_VEZ) throw ErroPredio(ErroPredio.Motivo.DEMAIS)
        nomes.firstOrNull { it.length > MAX_NOME }?.let { throw ErroPredio(ErroPredio.Motivo.NOME_LONGO, it.take(MAX_NOME)) }
        val vistos = existentes.map(::chave).toMutableSet()
        nomes.forEach { if (!vistos.add(chave(it))) throw ErroPredio(ErroPredio.Motivo.REPETIDO, it) }
        return nomes
    }

    fun limparNome(nome: String) = nome.trim().replace(Regex("\\s+"), " ")
    private fun chave(nome: String) = limparNome(nome).uppercase()

    /** "1º ESQ, 1º DTO; 2º ESQ" → nomes separados. */
    fun separarNomes(texto: String): List<String> = texto.split('\n', ',', ';').map(::limparNome).filter { it.isNotEmpty() }

    /** Andares e lados → nomes ("R/C ESQ", "1º ESQ"…). O andar 0 é o rés do chão. */
    fun gerarNomes(de: Int?, ate: Int?, lados: String): List<String> {
        if (de == null || ate == null || de < 0 || ate < de || ate > 100) return emptyList()
        val ls = lados.uppercase().split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }
        return (de..ate).map { if (it == 0) "R/C" else "${it}º" }
            .flatMap { andar -> if (ls.isEmpty()) listOf(andar) else ls.map { "$andar $it" } }
    }

    /** Ordem crescente: bloco, andar, lado e, no resto, os números como números (2A antes de 10A). */
    val ORDEM: Comparator<String> = Comparator { a, b ->
        val (x, y) = chaveOrdem(a) to chaveOrdem(b)
        compararNatural(x.bloco, y.bloco).takeIf { it != 0 }
            ?: x.andar.compareTo(y.andar).takeIf { it != 0 }
            ?: x.lado.compareTo(y.lado).takeIf { it != 0 }
            ?: compararNatural(x.norma, y.norma).takeIf { it != 0 }
            ?: a.compareTo(b)
    }

    private class ChaveOrdem(val bloco: String, val andar: Long, val lado: Int, val norma: String)

    private val ACENTOS = Regex("[\\u0300-\\u036f]")
    private val SINAIS = Regex("[^A-Z0-9-]+")
    private val NUMERO_LETRA = Regex("([0-9])(?=[A-Z])|([A-Z])(?=[0-9])")
    private val PEDACOS = Regex("[0-9]+|[^0-9]+")
    private val BLOCO = Regex("\\bBL(?:OCO|OC|OQUE)?\\b[ -]*([A-Z]+|[0-9]+)")
    private val HIFEN_INICIAL = Regex("^(-\\s*|\\s+-\\s+)")
    private val PALAVRAS = Regex("\\b(?:APTO|APT|AP|APARTAMENTO|FRACAO|ANDAR|PISO)\\b-?")
    private val FRENTE = Regex("\\b(?:FRT|FTE|FRENTE)\\b")
    private val ESQUERDO = Regex("\\b(?:ESQ|ESQUERD[OA])\\b")
    private val DIREITO = Regex("\\b(?:DTO|DRT|DIR|DIREIT[OA])\\b")
    private val LADOS = Regex("\\b(?:FRT|FTE|FRENTE|ESQ|ESQUERD[OA]|DTO|DRT|DIR|DIREIT[OA])\\b-?")
    private val RES_DO_CHAO = Regex("^(?:R ?-? ?C|RES DO CHAO|TERREO)\\b")
    private val CAVE = Regex("^(?:CAVE|CV)\\b[ -]*([0-9]{0,9})")
    private val ANDAR = Regex("^-?[0-9]{1,9}")

    /** Bloco, andar e lado, escritos de qualquer jeito ("1º ESQ", "1 Esquerdo", "Apto 1-ESQ"). */
    private fun chaveOrdem(nome: String): ChaveOrdem {
        val norma = Normalizer.normalize(nome.uppercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(ACENTOS, "").replace(SINAIS, " ").replace(NUMERO_LETRA, "$0 ").trim()
        val b = BLOCO.find(norma)
        var resto = if (b == null) norma else norma.substring(0, b.range.first) + norma.substring(b.range.last + 1).replace(HIFEN_INICIAL, "")
        resto = resto.replace(PALAVRAS, "")
        val frente = FRENTE.containsMatchIn(resto)
        val lado = when {
            ESQUERDO.containsMatchIn(resto) -> if (frente) 2 else 1
            DIREITO.containsMatchIn(resto) -> if (frente) 4 else 5
            else -> if (frente) 3 else 6
        }
        resto = resto.replace(LADOS, "").trim()
        val cave = CAVE.find(resto)
        val andar = when {
            RES_DO_CHAO.containsMatchIn(resto) -> 0L
            cave != null -> -maxOf(1L, cave.groupValues[1].toLongOrNull() ?: 1L)
            else -> ANDAR.find(resto)?.value?.toLongOrNull() ?: Long.MAX_VALUE
        }
        return ChaveOrdem(b?.groupValues?.get(1).orEmpty(), andar, lado, norma)
    }

    /** Números comparados como números, e antes das letras. */
    private fun compararNatural(a: String, b: String): Int {
        fun partir(s: String) = PEDACOS.findAll(s).map { it.value.trim(' ', '-') }.filter { it.isNotEmpty() }.toList()
        val (x, y) = partir(a) to partir(b)
        for (i in 0 until minOf(x.size, y.size)) {
            val (nx, ny) = x[i].toBigIntegerOrNull() to y[i].toBigIntegerOrNull()
            val c = when {
                nx != null && ny != null -> nx.compareTo(ny)
                nx != null -> -1
                ny != null -> 1
                else -> x[i].compareTo(y[i])
            }
            if (c != 0) return c
        }
        return x.size - y.size
    }

    /** Data da medição a guardar: a que já havia ou a primeira foto, vídeo ou desenho, o que vier antes. */
    fun quandoMedida(obra: ObraEntity, fotos: List<FotoEntity>, videos: List<VideoAcessoEntity>, notas: List<NotaEntity>): String? =
        (listOfNotNull(obra.medidaEm) + fotos.filter { it.excluidoEm == null }.map { it.capturadaEm } +
            videos.filter { it.excluidoEm == null }.map { it.criadoEm } +
            notas.filter { it.excluidoEm == null && it.tipo == "desenho" }.map { it.criadaEm })
            .filter { instante(it) != null }.minByOrNull { instante(it)!! }

    private fun instante(iso: String?) = iso?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

    /** Ordens da tela do prédio (iguais às do PC); a crescente é o padrão. */
    const val CRESCENTE = "asc"
    val ORDENS = listOf(CRESCENTE, "desc", "measured", "pending")

    /**
     * [medidos]: primeira foto, vídeo ou desenho de cada apartamento; sem nenhum, vale a conclusão.
     * Os empates (e os que ainda não foram medidos, no fim) ficam em ordem crescente.
     */
    fun ordenar(apartamentos: List<ObraEntity>, ordem: String, medidos: Map<String, String> = emptyMap()): List<ObraEntity> {
        val crescente = apartamentos.sortedWith(compareBy(ORDEM) { it.nome })
        return when (ordem) {
            "desc" -> crescente.reversed()
            "pending" -> crescente.sortedBy { it.estado == "concluida" }
            "measured" -> crescente.sortedBy { instante(medidos[it.id]) ?: instante(it.medidaEm) ?: instante(it.concluidaEm) ?: Long.MAX_VALUE }
            else -> crescente
        }
    }

    // ----- Quem é de quem -----

    fun predioDe(obra: ObraEntity?, obras: List<ObraEntity>): ObraEntity? =
        obra?.predioId?.let { id -> obras.firstOrNull { it.id == id } }

    fun apartamentosDe(obras: List<ObraEntity>, predioId: String): List<ObraEntity> =
        obras.filter { it.predioId == predioId && it.excluidoEm == null }.let { ordenar(it, CRESCENTE) }

    /** O que aparece nas listas: apartamentos ficam dentro do prédio; um sem prédio aparece solto, para não sumir. */
    fun obrasSoltas(obras: List<ObraEntity>): List<ObraEntity> {
        val ids = obras.map { it.id }.toSet()
        return obras.filter { it.predioId == null || it.predioId !in ids }
    }

    // ----- Herança -----

    fun ocultos(apto: ObraEntity): List<String> = lerOcultos(apto.equipamentosOcultosJson)

    fun lerOcultos(json: String): List<String> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }
    }.getOrDefault(emptyList())

    /** Equipamentos que valem no apartamento: os próprios e os herdados do prédio. */
    fun equipamentosDoApartamento(
        apto: ObraEntity,
        proprios: List<EquipamentoEntity>,
        doPredio: List<EquipamentoEntity>,
    ): List<EquipamentoEntity> {
        val meus = proprios.filter { it.excluidoEm == null }
        val fora = ocultos(apto).toSet() + meus.mapNotNull { it.substituiId }
        return doPredio.filter { it.excluidoEm == null && it.id !in fora } + meus
    }

    /** O apartamento como ele é de verdade. Só para mostrar: nunca gravar, senão o herdado viraria próprio. */
    fun obraEfetiva(apto: ObraEntity, predio: ObraEntity): ObraEntity {
        fun v(meu: String, dele: String) = meu.ifBlank { dele }
        val temLocal = !apto.localizacaoLink.isNullOrBlank()
        return apto.copy(
            fo = v(apto.fo, predio.fo), orc = v(apto.orc, predio.orc),
            cliente = v(apto.cliente, predio.cliente), telefone = v(apto.telefone, predio.telefone),
            donoDaObra = v(apto.donoDaObra, predio.donoDaObra), telefoneDono = v(apto.telefoneDono, predio.telefoneDono),
            contato = v(apto.contato, predio.contato), material = v(apto.material, predio.material),
            espessura = v(apto.espessura, predio.espessura), frentes = v(apto.frentes, predio.frentes),
            morada = v(apto.morada, predio.morada), dataVisita = v(apto.dataVisita, predio.dataVisita),
            tecnico = v(apto.tecnico, predio.tecnico), pormenores = v(apto.pormenores, predio.pormenores),
            linkPastaPlanilha = v(apto.linkPastaPlanilha, predio.linkPastaPlanilha),
            itensJson = ItensObra(apto.itensJson).sobre(ItensObra(predio.itensJson)),
            localizacaoLink = if (temLocal) apto.localizacaoLink else predio.localizacaoLink,
            localizacaoLat = if (temLocal) apto.localizacaoLat else predio.localizacaoLat,
            localizacaoLon = if (temLocal) apto.localizacaoLon else predio.localizacaoLon,
            localizacaoAviso = if (temLocal) apto.localizacaoAviso else predio.localizacaoAviso,
        )
    }

    /** Valor a gravar no apartamento: o mesmo do prédio grava-se vazio, para continuar a segui-lo. */
    fun valorProprio(novo: String, doPredio: String): String = novo.trim().let { if (it == doPredio.trim()) "" else it }

    /** Resposta a gravar no apartamento: igual à do prédio (ou desligada nos dois) deixa de ser própria. */
    fun respostaPropria(nova: Resposta, doPredio: Resposta): Resposta {
        fun desligada(r: Resposta) = r.tem != true && r.nivel == null && r.obs.isBlank()
        fun limpa(r: Resposta) = r.copy(lado = r.lado.takeIf { r.tem == true }, obs = r.obs.trim())
        return if (limpa(nova) == limpa(doPredio) || (desligada(nova) && desligada(doPredio))) Resposta() else nova
    }

    /** Quantas coisas este apartamento tem de diferente do prédio. */
    fun camposProprios(apto: ObraEntity): Int =
        listOf(
            apto.fo, apto.orc, apto.cliente, apto.telefone, apto.donoDaObra, apto.telefoneDono, apto.contato, apto.material,
            apto.espessura, apto.frentes, apto.morada, apto.dataVisita, apto.tecnico, apto.pormenores,
        ).count { it.isNotBlank() }
}
