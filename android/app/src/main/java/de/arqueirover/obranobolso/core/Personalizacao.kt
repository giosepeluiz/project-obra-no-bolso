package de.arqueirover.obranobolso.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Regras do código da obra (o "FO") que a pessoa pode renomear em Personalizar.
 * Espelha `core/src/rules/name.rs` e `desktop/ui/src/jobLabel.tsx`.
 */
object CodigoObra {
    const val PADRAO = "FO"
    const val MAX_ROTULO = 16
    const val MAX_CODIGO = 12

    /** Sem caracteres de controle, sem espaços nas pontas, no máximo 16 caracteres. Vazio é permitido. */
    fun limparRotulo(texto: String) = texto.filterNot { it.isISOControl() }.trim().take(MAX_ROTULO)

    /** No padrão "FO" o código é só número (até 5 algarismos); com outro nome aceita letras e `. - / _`. */
    fun limparCodigo(texto: String, rotulo: String = PADRAO): String =
        if (rotulo == PADRAO) {
            texto.filter { it in '0'..'9' }.take(RegrasObraNova.MAX_FO)
        } else {
            texto.filter { it.isLetterOrDigit() || it in ".-/_" }.take(MAX_CODIGO)
        }

    /** Tira do começo o próprio nome do código ("FO 12" → "12"), ignorando maiúsculas. */
    fun semRotulo(codigo: String, rotulo: String): String {
        var c = codigo.trim()
        for (r in listOf(rotulo, PADRAO).filter { it.isNotEmpty() }) {
            if (c.startsWith(r, ignoreCase = true)) c = c.substring(r.length).trim()
        }
        return c
    }

    /** "FO 12", "OS 12" ou só "12" quando o nome do código está vazio. */
    fun comRotulo(codigo: String, rotulo: String): String {
        val numero = semRotulo(codigo, rotulo)
        if (numero.isEmpty()) return ""
        return if (rotulo.isEmpty()) numero else "$rotulo $numero"
    }
}

/** Intervalo de sincronização escolhido em Personalizar. */
object IntervaloSincronia {
    /** Ausente = automático (comportamento de sempre). */
    const val AUTOMATICO = -1
    const val MANUAL = 0
    const val UMA_VEZ_POR_DIA = 1440
    val OPCOES = listOf(AUTOMATICO, 5, 15, 30, 60, UMA_VEZ_POR_DIA, MANUAL)

    fun valido(min: Int) = min in OPCOES
}

/** Quando atualizar a base de encastres. Padrão: sempre que o app abre. */
object IntervaloBase {
    const val AO_ABRIR = -1
    const val MANUAL = 0
    const val POR_DIA = 1440
    const val POR_SEMANA = 10080
    val OPCOES = listOf(AO_ABRIR, POR_DIA, POR_SEMANA, MANUAL)

    fun valido(min: Int) = min in OPCOES
}

/** Item do checklist de conferência. `rotulo` vazio num item de fábrica = texto traduzido do app. */
data class ItemConferenciaCfg(
    val id: String,
    val grupo: String,
    val rotulo: String = "",
    val deFabrica: Boolean = false,
    val ordem: Int = 0,
    val oculto: Boolean = false,
)

/** Lista editável da conferência; o JSON é o mesmo da configuração do PC (`reviewChecklist`). */
object ChecklistConferencia {
    const val MAX_ITENS = 120
    const val MAX_TEXTO = 120
    const val MAX_GRUPO = 60
    val GRUPOS_FABRICA = listOf("countertop", "finishes", "logistics")

    fun padrao(): List<ItemConferenciaCfg> = listOf(
        "medidas" to "countertop", "modulos_moveis" to "countertop", "centro_equipamentos" to "countertop",
        "rodatampos_forras" to "finishes", "rasgos_rebaixo" to "finishes", "acessorios_bancada" to "finishes",
        "tomadas" to "finishes", "equipamentos" to "finishes", "fotos_obra" to "finishes",
        "acesso_obra" to "logistics", "elevadores_escadas" to "logistics", "estacionamento" to "logistics",
    ).mapIndexed { i, (id, g) -> ItemConferenciaCfg(id, g, "", true, i + 1) }

    fun deJson(texto: String?): List<ItemConferenciaCfg>? {
        if (texto.isNullOrBlank()) return null
        return runCatching {
            val arr = JSONArray(texto)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ItemConferenciaCfg(
                    id = o.getString("id"),
                    grupo = o.optString("group").ifBlank { "countertop" },
                    rotulo = o.optString("label"),
                    deFabrica = o.optBoolean("builtIn", false),
                    ordem = o.optInt("order", i + 1),
                    oculto = !o.isNull("deletedAt") && o.optString("deletedAt").isNotBlank(),
                )
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun paraJson(lista: List<ItemConferenciaCfg>, agoraIso: String): String {
        val arr = JSONArray()
        lista.forEachIndexed { i, it ->
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("group", it.grupo)
                    .put("label", it.rotulo)
                    .put("builtIn", it.deFabrica)
                    .put("order", i + 1)
                    .put("deletedAt", if (it.oculto) agoraIso else JSONObject.NULL),
            )
        }
        return arr.toString()
    }

    /** Lista efetiva: a salva ou, se não houver, a padrão; sempre na ordem escolhida. */
    fun efetiva(salva: List<ItemConferenciaCfg>?): List<ItemConferenciaCfg> =
        (salva ?: padrao()).sortedBy { it.ordem }

    /** Itens visíveis agrupados na ordem em que cada grupo aparece pela primeira vez. */
    fun visiveisPorGrupo(salva: List<ItemConferenciaCfg>?): List<Pair<String, List<ItemConferenciaCfg>>> =
        efetiva(salva).filter { !it.oculto }.groupBy { it.grupo }.toList()

    /** Confere o que veio da tela antes de gravar: ids únicos, textos no limite, item próprio com texto. */
    fun validar(lista: List<ItemConferenciaCfg>): String? {
        if (lista.size > MAX_ITENS) return "Máximo de $MAX_ITENS itens."
        if (lista.map { it.id }.toSet().size != lista.size) return "Há itens repetidos."
        for (it in lista) {
            if (it.rotulo.length > MAX_TEXTO || it.grupo.length > MAX_GRUPO) return "Texto longo demais."
            if (!it.deFabrica && it.rotulo.isBlank()) return "Todo item novo precisa de texto."
        }
        return null
    }

    fun idNovo(): String = "x_" + java.util.UUID.randomUUID().toString().take(8).lowercase(Locale.ROOT)
}
