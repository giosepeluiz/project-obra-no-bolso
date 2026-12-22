package de.arqueirover.obranobolso.core

import de.arqueirover.obranobolso.data.EquipamentoEntity
import de.arqueirover.obranobolso.data.NotaEntity
import de.arqueirover.obranobolso.data.ObraEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Junta a obra deste aparelho com a do Drive sem perder o que cada lado mudou.
 * `ObraEntity.baseDriveJson` guarda os campos como estavam na última sincronização: comparando com
 * ela sabe-se quem mudou o quê (espelha `merge_obra` de `core/src/sync.rs`).
 */
object JuncaoDrive {
    /** Campos de `details`, pelo nome que têm no job.json. */
    fun campos(o: ObraEntity): Map<String, String> = linkedMapOf(
        "name" to o.nome, "fo" to o.fo, "quote" to o.orc, "client" to o.cliente, "owner" to o.donoDaObra,
        "phone" to o.telefone, "ownerPhone" to o.telefoneDono, "contact" to o.contato, "material" to o.material,
        "thickness" to o.espessura, "edges" to o.frentes, "installation" to o.instalacao, "details" to o.pormenores,
        "visitDate" to o.dataVisita, "technician" to o.tecnico, "address" to o.morada,
    )

    private fun comCampos(o: ObraEntity, v: Map<String, String>): ObraEntity = o.copy(
        nome = v.getValue("name").ifBlank { o.nome }, fo = v.getValue("fo"), orc = v.getValue("quote"),
        cliente = v.getValue("client"), donoDaObra = v.getValue("owner"), telefone = v.getValue("phone"),
        telefoneDono = v.getValue("ownerPhone"), contato = v.getValue("contact"), material = v.getValue("material"),
        espessura = v.getValue("thickness"), frentes = v.getValue("edges"), instalacao = v.getValue("installation"),
        pormenores = v.getValue("details"), dataVisita = v.getValue("visitDate"), tecnico = v.getValue("technician"),
        morada = v.getValue("address"),
    )

    private fun ler(json: String) = runCatching { JSONObject(json) }.getOrDefault(JSONObject())

    /** `details` a enviar: um campo que não mudou aqui vai como veio, para não passar por cima do outro aparelho. */
    fun detalhesParaEnviar(o: ObraEntity): JSONObject {
        val base = ler(o.baseDriveJson)
        val out = JSONObject()
        for ((k, valor) in campos(o)) {
            val b = base.optJSONObject(k)
            out.put(
                k,
                if (b != null && b.optString("value") == valor) {
                    b
                } else {
                    JSONObject().put("value", valor).put("createdAt", b?.optString("createdAt")?.ifBlank { null } ?: o.criadoEm)
                        .put("updatedAt", o.atualizadoEm).put("updatedBy", "android")
                        .put("version", b?.let { it.optLong("version", 1L) + 1L } ?: o.versao)
                        .put("history", comHistorico(b?.optJSONArray("history"), b, "edit"))
                },
            )
        }
        return out
    }

    /** Põe a versão que sai no começo do histórico; ficam as 3 últimas. */
    private fun comHistorico(historico: JSONArray?, sai: JSONObject?, motivo: String): JSONArray {
        val out = JSONArray()
        if (sai != null && sai.optString("value").isNotEmpty()) {
            out.put(
                JSONObject().put("version", sai.optLong("version", 1L)).put("value", sai.optString("value"))
                    .put("updatedAt", sai.optString("updatedAt")).put("updatedBy", sai.optString("updatedBy")).put("reason", motivo),
            )
        }
        for (i in 0 until (historico?.length() ?: 0)) if (out.length() < 3) out.put(historico!!.opt(i))
        return out
    }

    /**
     * Junta dois textos escritos ao mesmo tempo, como o git: o que só um mudou vale; se os dois mudaram,
     * fica o de quem vence e, no fim, as linhas novas do outro (igual a `juntar_texto` do PC).
     */
    fun juntarTexto(base: String, vence: String, outro: String): String {
        if (vence == outro || outro == base || outro in vence) return vence
        if (vence == base || vence in outro) return outro
        val naBase = base.lines().map { it.trim() }
        val noVence = vence.lines().map { it.trim() }
        val novas = outro.lines().map { it.trim() }.filter { it.isNotEmpty() && it !in naBase && it !in noVence }
        return (listOf(vence.trimEnd()) + novas).joinToString("\n")
    }

    fun baseDaNota(texto: String, midiaId: String): String = JSONObject().put("text", texto).put("media", midiaId).toString()

    /** Os dois lados mudaram depois da última sincronização daqui, e sabe-se como estava antes. */
    fun mudaramOsDois(versao: Long, sincronizada: Long, versaoRemota: Long, base: String): Boolean =
        versao > sincronizada && versaoRemota > sincronizada && base.isNotBlank()

    /** A nota de texto daqui com a do Drive. */
    fun juntarNota(local: NotaEntity, textoRemoto: String, remotaMaisNova: Boolean): String {
        val base = ler(local.baseJson).optString("text")
        return if (remotaMaisNova) juntarTexto(base, textoRemoto, local.texto) else juntarTexto(base, local.texto, textoRemoto)
    }

    fun baseDoEquipamento(e: EquipamentoEntity): String = JSONObject()
        .put("produto", JSONArray(produto(e))).put("instalacao", e.instalacao).put("origem", e.origem).put("observacao", e.observacao).toString()

    private fun produto(e: EquipamentoEntity) = listOf(e.categoriaId, e.rotulo, e.marca, e.modelo, e.referencia, e.medidaCorteCm)

    /**
     * Junta um equipamento mudado nos dois lados. O produto (tipo, marca, modelo, referência e medida) vai
     * inteiro de um lado só, para nunca misturar a medida de um com o modelo do outro. Se os dois trocaram
     * o produto, o que não ficou aparece na observação, com "≠" (igual a `juntar_equipamento` do PC).
     */
    fun juntarEquipamento(base: String, vence: EquipamentoEntity, outro: EquipamentoEntity): EquipamentoEntity {
        val b = ler(base)
        val arr = b.optJSONArray("produto") ?: JSONArray()
        val pb = (0 until arr.length()).map { arr.optString(it) }
        val venceTrocou = produto(vence) != pb
        val p = if (venceTrocou) vence else outro
        var obs = juntarTexto(b.optString("observacao"), vence.observacao, outro.observacao)
        if (venceTrocou && produto(outro) != pb && produto(vence) != produto(outro)) {
            val nome = listOf(outro.marca, outro.modelo, outro.referencia, outro.medidaCorteCm).filter { it.isNotEmpty() }.joinToString(" ")
            if (nome.isNotEmpty()) obs = "$obs\n≠ $nome".trim()
        }
        return vence.copy(
            categoriaId = p.categoriaId, rotulo = p.rotulo, marca = p.marca, modelo = p.modelo, referencia = p.referencia,
            medidaCorteCm = p.medidaCorteCm, observacao = obs,
            instalacao = if (vence.instalacao == b.optString("instalacao")) outro.instalacao else vence.instalacao,
            origem = if (vence.origem == b.optString("origem")) outro.origem else vence.origem,
            notaId = vence.notaId ?: outro.notaId,
        )
    }

    /**
     * O formulário abriu com [aberta] e gravou [editada]; entretanto a obra pode ter mudado no banco ([atual]).
     * Só se grava o que a pessoa mudou.
     */
    fun sobreAtual(aberta: ObraEntity, editada: ObraEntity, atual: ObraEntity): ObraEntity {
        if (aberta == atual) return editada
        fun <T> v(f: (ObraEntity) -> T): T = if (f(editada) != f(aberta)) f(editada) else f(atual)
        val antes = campos(aberta)
        val agora = campos(atual)
        val mudouLocal = editada.localizacaoLink != aberta.localizacaoLink || editada.localizacaoLat != aberta.localizacaoLat
        val local = if (mudouLocal) editada else atual
        return comCampos(atual, campos(editada).mapValues { (k, x) -> if (x != antes[k]) x else agora.getValue(k) }).copy(
            tipo = v { it.tipo }, estado = v { it.estado }, soPlanilha = v { it.soPlanilha },
            editadaAposConclusaoEm = v { it.editadaAposConclusaoEm },
            localizacaoLink = local.localizacaoLink, localizacaoLat = local.localizacaoLat,
            localizacaoLon = local.localizacaoLon, localizacaoAviso = local.localizacaoAviso,
            atualizadoEm = editada.atualizadoEm, versao = atual.versao + 1L,
        )
    }

    /**
     * [detalhes] já com as chaves em inglês; [apartamento]: vazio quer dizer "igual ao prédio" e vale.
     * O valor daqui que perder para o do Drive fica no histórico do campo, dentro de [detalhes].
     */
    fun juntarCampos(local: ObraEntity, detalhes: JSONObject, remotoMaisNovo: Boolean, apartamento: Boolean): ObraEntity {
        val base = ler(local.baseDriveJson)
        val v = campos(local).mapValues { (k, l) ->
            val rObj = detalhes.optJSONObject(k) ?: return@mapValues l
            val r = rObj.optString("value")
            val b = base.optJSONObject(k)?.optString("value")
            when {
                l == r -> l
                b == null -> if (remotoMaisNovo && (apartamento || r.isNotBlank())) r else l
                l == b -> r
                r == b -> l
                k == "details" -> if (rObj.optString("updatedAt") > local.atualizadoEm) juntarTexto(b, r, l) else juntarTexto(b, l, r)
                rObj.optString("updatedAt") > local.atualizadoEm -> {
                    val daqui = JSONObject().put("value", l).put("version", rObj.optLong("version", 1L)).put("updatedAt", local.atualizadoEm).put("updatedBy", "android")
                    rObj.put("history", comHistorico(rObj.optJSONArray("history"), daqui, "conflict"))
                    r
                }
                else -> l
            }
        }
        return comCampos(local, v)
    }

    /** Respostas item a item: vale a mais nova; sem hora gravada, a do lado mais novo. */
    fun juntarItens(local: String, remoto: String, remotoMaisNovo: Boolean): String {
        val l = ler(local)
        val r = ler(remoto)
        val rl = l.optJSONObject("answers") ?: JSONObject()
        val rr = r.optJSONObject("answers") ?: JSONObject()
        val hl = l.optJSONObject(HORAS) ?: JSONObject()
        val hr = r.optJSONObject(HORAS) ?: JSONObject()
        val out = JSONObject((if (remotoMaisNovo) rr else rl).toString())
        val horas = JSONObject()
        for (k in hl.keys().asSequence().toSet() + hr.keys().asSequence().toSet()) {
            val a = hl.optString(k)
            val b = hr.optString(k)
            val vence = (if (b > a || (b == a && remotoMaisNovo)) rr else rl).optJSONObject(k)
            if (vence == null) out.remove(k) else out.put(k, vence)
            horas.put(k, maxOf(a, b))
        }
        val historico = (if (remotoMaisNovo) r else l).optJSONArray("history") ?: JSONArray()
        return JSONObject().put("answers", out).put("history", historico).apply { if (horas.length() > 0) put(HORAS, horas) }.toString()
    }

    /** Uma obra só anda para a frente: concluída num aparelho não volta por uma mudança feita noutro. */
    fun estado(a: String, b: String): String = listOf("concluida", "em_obra").firstOrNull { it == a || it == b } ?: a

    /** Mesmo conteúdo, sem ligar à ordem das chaves. */
    fun iguais(a: Any?, b: Any?): Boolean = when {
        a is JSONObject && b is JSONObject ->
            a.keys().asSequence().toSet() == b.keys().asSequence().toSet() && a.keys().asSequence().all { iguais(a.opt(it), b.opt(it)) }
        a is JSONArray && b is JSONArray -> a.length() == b.length() && (0 until a.length()).all { iguais(a.opt(it), b.opt(it)) }
        else -> a == b
    }

    fun mesmasRespostas(a: String, b: String): Boolean =
        iguais(ler(a).optJSONObject("answers") ?: JSONObject(), ler(b).optJSONObject("answers") ?: JSONObject())

    const val HORAS = "answeredAt"
}
