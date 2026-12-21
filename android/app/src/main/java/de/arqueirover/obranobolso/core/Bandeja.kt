package de.arqueirover.obranobolso.core

/**
 * Personalização da bandeja inferior da obra: quais seções aparecem, em que ordem e se ficam
 * em duas linhas de 5 (a de cima é a principal) ou numa só linha com rolagem.
 * Guardada como texto "layout;id1,id2,…" e sincronizada entre aparelhos Android ("androidTray").
 */
object Bandeja {
    const val DUAS_LINHAS = "duas_linhas"
    const val UMA_LINHA = "uma_linha"
    const val MAXIMO = 10

    /** Todas as seções possíveis, na ordem padrão: as 5 primeiras formam a linha de cima. */
    val SECOES = listOf(
        "fotos", "equipamentos", "bancada", "notas", "acesso",
        "desenho_tecnico", "projeto", "conferencia", "predio",
    )

    data class Config(val layout: String = DUAS_LINHAS, val itens: List<String> = SECOES) {
        val umaLinha get() = layout == UMA_LINHA
    }

    /** Texto guardado → configuração; o inválido volta ao padrão, sem repetidos nem ids estranhos. */
    fun ler(texto: String?): Config {
        if (texto.isNullOrBlank()) return Config()
        val layout = texto.substringBefore(';').trim().takeIf { it == DUAS_LINHAS || it == UMA_LINHA } ?: DUAS_LINHAS
        val itens = texto.substringAfter(';', "").split(',').map { it.trim() }.filter { it in SECOES }.distinct().take(MAXIMO)
        return Config(layout, itens.ifEmpty { SECOES })
    }

    fun texto(c: Config): String = "${c.layout};${c.itens.joinToString(",")}"

    /** Texto válido vindo de outro aparelho? (o que não for, é ignorado na sincronização). */
    fun valido(texto: String): Boolean = texto.length <= 300 && texto.substringBefore(';') in setOf(DUAS_LINHAS, UMA_LINHA) &&
        texto.substringAfter(';', "").split(',').all { it in SECOES }
}
