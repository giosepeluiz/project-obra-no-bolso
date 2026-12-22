package de.arqueirover.obranobolso.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** A mesma tabela está no PC (`building.test.tsx`). */
class ApartmentSuggestionsTest {
    @Test
    fun sugestoes() {
        val casos = listOf(
            Triple("", listOf<String>(), listOf<String>("1º ESQ", "1A", "101", "BLOCO A ")),
            Triple("2", listOf<String>(), listOf<String>("2º ESQ", "2º DTO", "2º FRT", "2A", "2º")),
            Triple("2 e", listOf<String>(), listOf<String>("2º ESQ", "2E")),
            Triple("2º", listOf<String>(), listOf<String>("2º ESQ", "2º DTO", "2º FRT", "2º FRT-ESQ", "2º FRT-DTO")),
            Triple("2ºf", listOf<String>(), listOf<String>("2º FRT", "2º FRT-ESQ", "2º FRT-DTO")),
            Triple("3 fd", listOf<String>(), listOf<String>("3º FRT-DTO")),
            Triple("3 frente d", listOf<String>(), listOf<String>("3º FRT-DTO")),
            Triple("rc d", listOf<String>(), listOf<String>("R/C DTO", "R/C D")),
            Triple("b", listOf<String>(), listOf<String>("BLOCO A ", "BLOCO 1 ")),
            Triple("bloco 2", listOf<String>(), listOf<String>("BLOCO 2 1º ESQ", "BLOCO 2 1A", "BLOCO 2 101")),
            Triple("", listOf<String>("1º ESQ"), listOf<String>("1º DTO", "2º ESQ", "R/C ESQ")),
            Triple("", listOf<String>("1º ESQ", "1º DTO", "2º ESQ"), listOf<String>("2º DTO", "3º ESQ", "3º DTO", "R/C ESQ", "R/C DTO")),
            Triple("1º ESQ\n1º DTO\n2º ESQ, ", listOf<String>(), listOf<String>("2º DTO", "3º ESQ", "3º DTO", "R/C ESQ", "R/C DTO")),
            Triple("", listOf<String>("2A", "2B", "3A"), listOf<String>("3B", "4A", "4B", "1A", "1B")),
            Triple("5", listOf<String>("2A", "2B"), listOf<String>("5A", "5B", "5C")),
            Triple("8d", listOf<String>("2A", "2B"), listOf<String>()),
            Triple("", listOf<String>("BLOCO A 1º ESQ", "BLOCO A 1º DTO"), listOf<String>("BLOCO A 1º FRT", "BLOCO A 2º ESQ", "BLOCO A 2º DTO", "BLOCO A R/C ESQ", "BLOCO A R/C DTO")),
            Triple("bl", listOf<String>("BLOCO A 1A"), listOf<String>("BLOCO A ", "BLOCO B ")),
            Triple("bl", listOf<String>("BLOCO 9 1A", "BLOCO 10 1A"), listOf<String>("BLOCO 10 ", "BLOCO 9 ", "BLOCO 11 ")),
            Triple("bloco b", listOf<String>("BLOCO A 1º ESQ", "BLOCO A 1º DTO"), listOf<String>("BLOCO B 1º ESQ", "BLOCO B 1º DTO")),
            Triple("3 d", listOf<String>("BLOCO A - 1º ESQ"), listOf<String>("BLOCO A - 3º DTO", "BLOCO A - 3D")),
            Triple("2 d", listOf<String>("Bloco A 1º Esquerdo"), listOf<String>("Bloco A 2º Direito", "Bloco A 2D")),
            Triple("", listOf<String>("101", "102", "201"), listOf<String>("202", "301", "302")),
            Triple("30", listOf<String>("101", "102"), listOf<String>("301", "302", "303")),
            Triple("dto", listOf<String>("1º ESQ", "1º DTO"), listOf<String>("2º DTO", "R/C DTO")),
            Triple("LOJA", listOf<String>("1º ESQ"), listOf<String>()),
            Triple("", listOf<String>("LOJA"), listOf<String>("1º ESQ", "1A", "101", "BLOCO A ")),
            Triple("999999999999999999999", listOf<String>(), listOf<String>()),
            Triple("(((*[", listOf<String>("\\\\["), listOf<String>()),
            Triple("1º esq", listOf<String>("1º ESQ"), listOf<String>()),
        )
        for ((texto, existentes, esperado) in casos) {
            assertEquals("\"$texto\" com $existentes", esperado, SugestoesApartamento.sugerir(texto, existentes))
        }
    }

    @Test
    fun aplicarTrocaSoOUltimoNome() {
        assertEquals("1A, 2B\n", SugestoesApartamento.aplicar("1A, 2", "2B"))
        assertEquals("BLOCO A ", SugestoesApartamento.aplicar("bl", "BLOCO A "))
    }

    @Test
    fun blocosNumeradosEmOrdem() {
        assertEquals("BLOCO 2 1A", listOf("BLOCO 10 1A", "BLOCO 2 1A").sortedWith(RegrasPredio.ORDEM).first())
    }

    @Test
    fun corrigeONomeEscritoComErroENaoMexeNoCerto() {
        listOf(
            "2º Esqerdo" to "2º Esquerdo",
            "2 esquedro" to "2º Esquerdo",
            "2º Isquerdo" to "2º Esquerdo",
            "2o esquerda" to "2º Esquerda",
            "2ºESQUERO" to "2º ESQUERDO",
            "3 dereito" to "3º Direito",
            "3° Direto" to "3º Direito",
            "1 frete" to "1º Frente",
            "1º frente-direto" to "1º Frente-Direito",
            "2 esq." to "2º ESQ",
            "2oesq" to "2º ESQ",
            "10 eqs" to "10º ESQ",
            "rc dot" to "R/C DTO",
            "r/c" to "R/C",
            "cave esqurdo" to "CAVE Esquerdo",
            "2a" to "2A",
            "2° a" to "2º A",
            "2-b" to "2-B",
            "bolco a 1 esq" to "Bloco A 1º ESQ",
            "BLCO 2 - 3 DTO" to "BLOCO 2 - 3º DTO",
            "blocoa 2 esq" to "Bloco A 2º ESQ",
            "bl. b 1º dto" to "BL B 1º DTO",
            "2º andar esqerdo" to "2º andar Esquerdo",
        ).forEach { (escrito, certo) ->
            assertEquals(certo, SugestoesApartamento.corrigir(escrito))
            assertEquals(certo, SugestoesApartamento.corrigir(certo))
        }
        listOf("2º Esquerdo", "2º ESQ", "R/C DTO", "CAVE", "101", "201", "LOJA 2", "Loja Direta", "2º João", "Portaria", "5º", "5", "Sala do Diretor", "BLOCO A", "1º FRT-ESQ", "Bruno 2", "...", "1001 A").forEach { assertEquals(it, SugestoesApartamento.corrigir(it)) }
    }
}
