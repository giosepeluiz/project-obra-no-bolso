//! Motor de junção (*merge*) item a item sem perder edições,
//! com suporte a desvio de relógio, marcas de exclusão, conflitos no histórico e reconstrução do índice.

use std::collections::{BTreeMap, HashMap};

use crate::model::{
    EstadoObra, agora_utc_iso, parse_utc, Anexo, CampoVersionado, ChaveConfig, ConfigSincronizada,
    ContagensObra, DadosObra, Equipamento, EntradaHistorico, EquipamentoSnapshot, Foto, IndiceGeral, Localizacao,
    MotivoHistorico, Nota, Obra, ResumoObraIndice, TipoNota, VideoAcesso, ESQUEMA_ATUAL,
};
use crate::rules::job::{atualizar_equipamento_com_historico, editar_nota_com_historico};

/// Corrige um timestamp UTC local pelo desvio de relógio estimado do servidor (`T-056`).
pub fn timestamp_corrigido_ms(iso: &str, desvio_relogio_ms: i64) -> i64 {
    let base = parse_utc(iso).map(|d| d.timestamp_millis()).unwrap_or(0);
    base.saturating_add(desvio_relogio_ms)
}

/// Compara duas versões pela ordem `(versao, atualizado_em, atualizado_por)`.
/// Retorna `true` se `candidato` vence `atual`.
fn candidato_vence(
    versao_cand: u64,
    atualizado_em_cand: &str,
    atualizado_por_cand: &str,
    versao_atual: u64,
    atualizado_em_atual: &str,
    atualizado_por_atual: &str,
) -> bool {
    (versao_cand, atualizado_em_cand, atualizado_por_cand)
        > (versao_atual, atualizado_em_atual, atualizado_por_atual)
}

/// Faz merge de `CampoVersionado<String>` preservando o perdedor de conflito no histórico (`T-050`).
pub fn merge_campo_texto(
    local: &CampoVersionado<String>,
    remoto: &CampoVersionado<String>,
) -> CampoVersionado<String> {
    if local == remoto {
        return local.clone();
    }

    let (mut vencedor, perdedor) = if candidato_vence(
        remoto.versao,
        &remoto.atualizado_em,
        &remoto.atualizado_por,
        local.versao,
        &local.atualizado_em,
        &local.atualizado_por,
    ) {
        (remoto.clone(), local.clone())
    } else {
        (local.clone(), remoto.clone())
    };

    // Se ambos foram modificados com valores distintos na mesma faixa ou versão, preserva o perdedor como conflito
    if vencedor.valor != perdedor.valor {
        let ja_no_historico = vencedor
            .historico
            .iter()
            .any(|h| h.valor == perdedor.valor && h.atualizado_por == perdedor.atualizado_por);
        if !ja_no_historico {
            vencedor.historico.insert(
                0,
                EntradaHistorico {
                    versao: perdedor.versao,
                    valor: perdedor.valor,
                    atualizado_em: perdedor.atualizado_em,
                    atualizado_por: perdedor.atualizado_por,
                    motivo: MotivoHistorico::Conflito,
                },
            );
            vencedor.historico.truncate(3);
        }
    } else {
        unir_historico(&mut vencedor.historico, &perdedor.historico);
    }
    vencedor
}

/// Junta dois textos escritos ao mesmo tempo, como o git: o que só um mudou vale; se os dois mudaram,
/// fica o texto de quem vence e, no fim, as linhas novas do outro. `base` é o texto antes das mudanças.
pub fn juntar_texto(base: &str, vence: &str, outro: &str) -> String {
    if vence == outro || outro == base || vence.contains(outro) {
        return vence.to_string();
    }
    if vence == base || outro.contains(vence) {
        return outro.to_string();
    }
    let linhas = |t: &str| t.lines().map(|l| l.trim().to_string()).collect::<Vec<_>>();
    let (na_base, no_vence) = (linhas(base), linhas(vence));
    let mut fim = vence.trim_end().to_string();
    for l in linhas(outro) {
        if !l.is_empty() && !na_base.contains(&l) && !no_vence.contains(&l) {
            fim.push('\n');
            fim.push_str(&l);
        }
    }
    fim
}

/// Junta dois históricos e fica com as 3 versões mais novas.
fn unir_historico<T: Clone + PartialEq>(meu: &mut Vec<EntradaHistorico<T>>, outro: &[EntradaHistorico<T>]) {
    for h in outro {
        if !meu.contains(h) {
            meu.push(h.clone());
        }
    }
    meu.sort_by(|a, b| (b.versao, &b.atualizado_em).cmp(&(a.versao, &a.atualizado_em)));
    meu.truncate(3);
}

/// Como [`merge_campo_texto`], para texto livre: se os dois lados mudaram a partir do mesmo texto, junta-os.
fn merge_campo_livre(local: &CampoVersionado<String>, remoto: &CampoVersionado<String>) -> CampoVersionado<String> {
    let mut m = merge_campo_texto(local, remoto);
    let igual = |h: &EntradaHistorico<String>, versao: u64, valor: &str, em: &str| h.versao == versao && h.valor == valor && h.atualizado_em == em;
    let descende = |a: &CampoVersionado<String>, b: &CampoVersionado<String>| {
        a.historico.iter().any(|h| igual(h, b.versao, &b.valor, &b.atualizado_em))
    };
    if local.valor == remoto.valor || descende(local, remoto) || descende(remoto, local) {
        return m;
    }
    let base = local.historico.iter().find(|h| remoto.historico.iter().any(|r| igual(r, h.versao, &h.valor, &h.atualizado_em)));
    if let Some(base) = base {
        let outro = if m.valor == local.valor { &remoto.valor } else { &local.valor };
        let junto = juntar_texto(&base.valor, &m.valor, outro);
        if junto != m.valor {
            m.historico.insert(0, EntradaHistorico {
                versao: m.versao,
                valor: std::mem::replace(&mut m.valor, junto),
                atualizado_em: m.atualizado_em.clone(),
                atualizado_por: m.atualizado_por.clone(),
                motivo: MotivoHistorico::Conflito,
            });
            m.historico.truncate(3);
            m.versao += 1;
        }
    }
    m
}

/// Como estava na última sincronização. Sem nada no histórico desde então, o conteúdo não mudou aqui
/// (a versão também sobe ao trocar a ordem das notas). Nunca sincronizado não tem base.
fn base_comum<T: Clone>(historico: &[EntradaHistorico<T>], sincronizada: u64, atual: &T) -> Option<T> {
    match historico.iter().find(|h| h.versao == sincronizada) {
        Some(h) => Some(h.valor.clone()),
        None => (sincronizada > 0 && historico.iter().all(|h| h.versao < sincronizada)).then(|| atual.clone()),
    }
}

/// Os dois lados mudaram depois da última sincronização daqui?
fn mudaram_os_dois(versao_local: u64, sincronizada: u64, versao_remota: u64) -> bool {
    versao_local > sincronizada && versao_remota > sincronizada
}

/// Os campos de um equipamento que a pessoa edita.
pub fn retrato(e: &Equipamento) -> EquipamentoSnapshot {
    EquipamentoSnapshot {
        categoria: e.categoria.clone(),
        rotulo: e.rotulo.clone(),
        marca: e.marca.clone(),
        modelo: e.modelo.clone(),
        referencia: e.referencia.clone(),
        instalacao: e.instalacao.clone(),
        origem: e.origem,
        medida_corte: e.medida_corte.clone(),
        observacao: e.observacao.clone(),
    }
}

/// Junta um equipamento mudado nos dois lados. O produto (tipo, marca, modelo, referência e medida)
/// vai inteiro de um lado só, para nunca misturar a medida de um com o modelo do outro. Se os dois
/// trocaram o produto, o que não ficou aparece na observação, com "≠": a pedra é cortada por essa medida.
pub fn juntar_equipamento(base: &EquipamentoSnapshot, vence: &EquipamentoSnapshot, outro: &EquipamentoSnapshot) -> EquipamentoSnapshot {
    fn produto(e: &EquipamentoSnapshot) -> [&String; 6] {
        [&e.categoria, &e.rotulo, &e.marca, &e.modelo, &e.referencia, &e.medida_corte]
    }
    let mut m = if produto(vence) == produto(base) { outro.clone() } else { vence.clone() };
    m.instalacao = if vence.instalacao == base.instalacao { outro.instalacao.clone() } else { vence.instalacao.clone() };
    m.origem = if vence.origem == base.origem { outro.origem } else { vence.origem };
    m.observacao = juntar_texto(&base.observacao, &vence.observacao, &outro.observacao);
    if produto(vence) != produto(base) && produto(outro) != produto(base) && produto(vence) != produto(outro) {
        let nome = [&outro.marca, &outro.modelo, &outro.referencia, &outro.medida_corte];
        let nome = nome.into_iter().filter(|t| !t.is_empty()).cloned().collect::<Vec<_>>().join(" ");
        if !nome.is_empty() {
            m.observacao = format!("{}\n≠ {nome}", m.observacao).trim().to_string();
        }
    }
    m
}

/// Merge determinístico e comutativo de uma lista de notas com marcas de exclusão (`T-025`, `T-026`, `T-050`).
pub fn nota_remota_vence(local: &Nota, remota: &Nota) -> bool {
    candidato_vence(
        remota.versao,
        &remota.atualizado_em,
        &remota.atualizado_por,
        local.versao,
        &local.atualizado_em,
        &local.atualizado_por,
    )
}

pub fn merge_notas(local: &[Nota], remoto: &[Nota]) -> Vec<Nota> {
    let mut mapa: HashMap<String, Nota> = HashMap::new();
    for n in local {
        mapa.insert(n.id.clone(), n.clone());
    }

    for r in remoto {
        match mapa.get(&r.id) {
            None => {
                mapa.insert(r.id.clone(), r.clone());
            }
            Some(l) if l == r => {}
            Some(l) => {
                let (mut vencedor, perdedor) = if candidato_vence(
                    r.versao,
                    &r.atualizado_em,
                    &r.atualizado_por,
                    l.versao,
                    &l.atualizado_em,
                    &l.atualizado_por,
                ) {
                    (r.clone(), l.clone())
                } else {
                    (l.clone(), r.clone())
                };

                // Marca de exclusão vence e nunca ressuscita, mas registra edição conflitante no histórico
                if l.excluido_em.is_some() || r.excluido_em.is_some() {
                    let exclusao = match (&l.excluido_em, &r.excluido_em) {
                        (Some(a), Some(b)) => Some(if a >= b { a.clone() } else { b.clone() }),
                        (Some(a), None) => Some(a.clone()),
                        (None, Some(b)) => Some(b.clone()),
                        (None, None) => None,
                    };
                    vencedor.excluido_em = exclusao;
                }

                let base = base_comum(&l.historico, l.sincronizada_versao, &l.texto);
                let escrita = matches!(l.tipo, TipoNota::Nota | TipoNota::SolicitarCliente | TipoNota::Alerta);
                unir_historico(&mut vencedor.historico, &perdedor.historico);
                if let Some(base) = base.filter(|_| {
                    escrita && vencedor.excluido_em.is_none() && mudaram_os_dois(l.versao, l.sincronizada_versao, r.versao)
                }) {
                    let junto = juntar_texto(&base, &vencedor.texto, &perdedor.texto);
                    if junto != vencedor.texto {
                        let em = l.atualizado_em.clone().max(r.atualizado_em.clone());
                        let por = vencedor.atualizado_por.clone();
                        vencedor.versao = l.versao.max(r.versao);
                        editar_nota_com_historico(&mut vencedor, junto, &por, &em, MotivoHistorico::Conflito);
                    }
                } else if vencedor.texto != perdedor.texto {
                    let ja = vencedor.historico.iter().any(|h| {
                        h.valor == perdedor.texto && h.atualizado_por == perdedor.atualizado_por
                    });
                    if !ja {
                        let mut copia_para_hist = vencedor.clone();
                        let _ = &mut copia_para_hist;
                        let texto_vencedor = vencedor.texto.clone();
                        vencedor.texto = perdedor.texto.clone();
                        editar_nota_com_historico(
                            &mut vencedor,
                            texto_vencedor,
                            &perdedor.atualizado_por,
                            &perdedor.atualizado_em,
                            MotivoHistorico::Conflito,
                        );
                        // Mantém a versão vencedora maior
                        vencedor.versao = l.versao.max(r.versao);
                        vencedor.atualizado_em = if l.atualizado_em >= r.atualizado_em {
                            l.atualizado_em.clone()
                        } else {
                            r.atualizado_em.clone()
                        };
                    }
                }
                mapa.insert(vencedor.id.clone(), vencedor);
            }
        }
    }

    let mut lista: Vec<Nota> = mapa.into_values().collect();
    lista.sort_by(|a, b| {
        a.ordem
            .cmp(&b.ordem)
            .then_with(|| a.criada_em.cmp(&b.criada_em))
            .then_with(|| a.id.cmp(&b.id))
    });
    lista
}

/// Merge determinístico de equipamentos (`T-025`, `T-026`).
pub fn merge_equipamentos(local: &[Equipamento], remoto: &[Equipamento]) -> Vec<Equipamento> {
    let mut mapa: HashMap<String, Equipamento> = HashMap::new();
    for e in local {
        mapa.insert(e.id.clone(), e.clone());
    }

    for r in remoto {
        match mapa.get(&r.id) {
            None => {
                mapa.insert(r.id.clone(), r.clone());
            }
            Some(l) if l == r => {}
            Some(l) => {
                let (mut vencedor, perdedor) = if candidato_vence(
                    r.versao,
                    &r.atualizado_em,
                    &r.atualizado_por,
                    l.versao,
                    &l.atualizado_em,
                    &l.atualizado_por,
                ) {
                    (r.clone(), l.clone())
                } else {
                    (l.clone(), r.clone())
                };

                if l.excluido_em.is_some() || r.excluido_em.is_some() {
                    vencedor.excluido_em = l.excluido_em.clone().or_else(|| r.excluido_em.clone());
                }

                vencedor.substitui_id = l.substitui_id.clone().or_else(|| r.substitui_id.clone());

                // Une fotos sem perder nenhuma captura
                for f in &perdedor.fotos {
                    if !vencedor.fotos.contains(f) {
                        vencedor.fotos.push(f.clone());
                    }
                }
                vencedor.fotos.sort();

                unir_historico(&mut vencedor.historico, &perdedor.historico);
                let (rv, rp) = (retrato(&vencedor), retrato(&perdedor));
                if rv != rp {
                    let conflito = mudaram_os_dois(l.versao, l.sincronizada_versao, r.versao);
                    let base = base_comum(&l.historico, l.sincronizada_versao, &retrato(l));
                    let perdida = EntradaHistorico {
                        versao: perdedor.versao,
                        valor: rp.clone(),
                        atualizado_em: perdedor.atualizado_em.clone(),
                        atualizado_por: perdedor.atualizado_por.clone(),
                        motivo: if conflito { MotivoHistorico::Conflito } else { MotivoHistorico::Edicao },
                    };
                    unir_historico(&mut vencedor.historico, &[perdida]);
                    let junto = base.filter(|_| conflito && vencedor.excluido_em.is_none()).map(|b| juntar_equipamento(&b, &rv, &rp));
                    if let Some(junto) = junto.filter(|j| *j != rv) {
                        let em = l.atualizado_em.clone().max(r.atualizado_em.clone());
                        let por = vencedor.atualizado_por.clone();
                        vencedor.versao = l.versao.max(r.versao);
                        atualizar_equipamento_com_historico(&mut vencedor, junto, &por, &em, MotivoHistorico::Conflito);
                    }
                }

                mapa.insert(vencedor.id.clone(), vencedor);
            }
        }
    }

    let mut lista: Vec<Equipamento> = mapa.into_values().collect();
    lista.sort_by(|a, b| a.criado_em.cmp(&b.criado_em).then_with(|| a.id.cmp(&b.id)));
    lista
}

fn merge_chave_config<T: Clone + PartialEq>(
    local: &ChaveConfig<T>,
    remoto: &ChaveConfig<T>,
) -> ChaveConfig<T> {
    if candidato_vence(
        remoto.versao,
        &remoto.atualizado_em,
        &remoto.atualizado_por,
        local.versao,
        &local.atualizado_em,
        &local.atualizado_por,
    ) {
        remoto.clone()
    } else {
        local.clone()
    }
}

fn merge_opcional<T: Clone + PartialEq>(local: &Option<ChaveConfig<T>>, remoto: &Option<ChaveConfig<T>>) -> Option<ChaveConfig<T>> {
    match (local, remoto) {
        (Some(l), Some(r)) => Some(merge_chave_config(l, r)),
        (l, r) => l.clone().or_else(|| r.clone()),
    }
}

/// Faz junção chave a chave das configurações entre PC e Android (`T-054`).
pub fn merge_config(local: &ConfigSincronizada, remoto: &ConfigSincronizada) -> ConfigSincronizada {
    ConfigSincronizada {
        esquema: local.esquema.max(remoto.esquema),
        tema: merge_chave_config(&local.tema, &remoto.tema),
        fonte: merge_chave_config(&local.fonte, &remoto.fonte),
        idioma: merge_chave_config(&local.idioma, &remoto.idioma),
        idioma_pastas: merge_chave_config(&local.idioma_pastas, &remoto.idioma_pastas),
        logotipo: merge_chave_config(&local.logotipo, &remoto.logotipo),
        logotipo_canto: merge_chave_config(&local.logotipo_canto, &remoto.logotipo_canto),
        jpeg_xl: merge_chave_config(&local.jpeg_xl, &remoto.jpeg_xl),
        dados_moveis: merge_chave_config(&local.dados_moveis, &remoto.dados_moveis),
        animacoes: merge_opcional(&local.animacoes, &remoto.animacoes),
        tecnico_agenda: merge_chave_config(&local.tecnico_agenda, &remoto.tecnico_agenda),
        planilhas: merge_chave_config(&local.planilhas, &remoto.planilhas),
        nome_raiz: merge_chave_config(&local.nome_raiz, &remoto.nome_raiz),
        // Listas do usuário: fica a mais recente; a que só existe de um lado não se perde.
        itens_checklist: merge_opcional(&local.itens_checklist, &remoto.itens_checklist),
        tecnicos: merge_opcional(&local.tecnicos, &remoto.tecnicos),
        rotulo_fo: merge_opcional(&local.rotulo_fo, &remoto.rotulo_fo),
        itens_conferencia: merge_opcional(&local.itens_conferencia, &remoto.itens_conferencia),
        intervalo_sincronia_min: merge_opcional(
            &local.intervalo_sincronia_min,
            &remoto.intervalo_sincronia_min,
        ),
        intervalo_base_min: merge_opcional(&local.intervalo_base_min, &remoto.intervalo_base_min),
        dias_arquivo: merge_opcional(&local.dias_arquivo, &remoto.dias_arquivo),
        ordem_apartamentos: merge_opcional(&local.ordem_apartamentos, &remoto.ordem_apartamentos),
        categorias_equipamento: merge_chave_config(
            &local.categorias_equipamento,
            &remoto.categorias_equipamento,
        ),
    }
}

/// Reconstrói `_indice.json` por completo a partir das obras existentes (`T-031`).
pub fn reconstruir_indice(obras: &[(Obra, Option<String>)]) -> IndiceGeral {
    let mut resumos = Vec::new();
    let mut uso_categorias: BTreeMap<String, u64> = BTreeMap::new();

    for (obra, pasta_id) in obras {
        let fotos_ativas = obra.fotos.iter().filter(|f| f.excluido_em.is_none()).count() as u32;
        let eq_ativos: Vec<_> = obra
            .equipamentos
            .iter()
            .filter(|e| e.excluido_em.is_none())
            .collect();
        for eq in &eq_ativos {
            *uso_categorias.entry(eq.categoria.clone()).or_insert(0) += 1;
        }
        let notas_ativas = obra.notas.iter().filter(|n| n.excluido_em.is_none()).count() as u32;

        resumos.push(ResumoObraIndice {
            id: obra.id.clone(),
            nome: obra.dados.nome.valor.clone(),
            pasta_id: pasta_id.clone(),
            estado: obra.estado,
            tipo: obra.tipo,
            data_visita: obra.dados.data_visita.valor.clone(),
            contagens: ContagensObra {
                fotos: fotos_ativas,
                equipamentos: eq_ativos.len() as u32,
                notas: notas_ativas,
            },
            criado_em: obra.criado_em.clone(),
            atualizado_em: obra.atualizado_em.clone(),
            atualizado_por: obra.atualizado_por.clone(),
            versao: obra.versao,
            excluido_em: obra.excluido_em.clone(),
        });
    }

    resumos.sort_by(|a, b| b.atualizado_em.cmp(&a.atualizado_em));
    IndiceGeral {
        esquema: ESQUEMA_ATUAL,
        obras: resumos,
        uso_categorias,
        atualizado_em: agora_utc_iso(),
    }
}

fn merge_fotos(local: &[Foto], remoto: &[Foto]) -> Vec<Foto> {
    let mut mapa: HashMap<String, Foto> = HashMap::new();
    for f in local {
        mapa.insert(f.id.clone(), f.clone());
    }
    for r in remoto {
        match mapa.get(&r.id) {
            None => {
                mapa.insert(r.id.clone(), r.clone());
            }
            Some(l) => {
                let mut base = if r.atualizado_em > l.atualizado_em { r.clone() } else { l.clone() };
                if l.excluido_em.is_some() || r.excluido_em.is_some() {
                    base.excluido_em = l.excluido_em.clone().or_else(|| r.excluido_em.clone());
                }
                // Mesmo conteúdo dos dois lados: vale o que já foi confirmado no Drive.
                // Conteúdo diferente (foto girada num aparelho): fica a versão mais nova, com o
                // seu próprio estado de envio, para o arquivo novo ainda subir.
                if l.sha256 == r.sha256 && l.arquivo == r.arquivo {
                    base.file_id = l.file_id.clone().or_else(|| r.file_id.clone());
                    if l.estado_envio.eq_ignore_ascii_case("confirmado") || r.estado_envio.eq_ignore_ascii_case("confirmado") {
                        base.estado_envio = "confirmado".into();
                    }
                }
                mapa.insert(base.id.clone(), base);
            }
        }
    }
    let mut out: Vec<Foto> = mapa.into_values().collect();
    out.sort_by(|a, b| a.capturada_em.cmp(&b.capturada_em).then_with(|| a.id.cmp(&b.id)));
    out
}

fn merge_videos(local: &[VideoAcesso], remoto: &[VideoAcesso]) -> Vec<VideoAcesso> {
    let mut mapa: HashMap<String, VideoAcesso> = HashMap::new();
    for v in local {
        mapa.insert(v.id.clone(), v.clone());
    }
    for r in remoto {
        match mapa.get(&r.id) {
            None => {
                mapa.insert(r.id.clone(), r.clone());
            }
            Some(l) => {
                let mut base = if r.atualizado_em > l.atualizado_em { r.clone() } else { l.clone() };
                if l.excluido_em.is_some() || r.excluido_em.is_some() {
                    base.excluido_em = l.excluido_em.clone().or_else(|| r.excluido_em.clone());
                }
                base.file_id = l.file_id.clone().or_else(|| r.file_id.clone());
                if l.estado_envio.eq_ignore_ascii_case("confirmado") || r.estado_envio.eq_ignore_ascii_case("confirmado") {
                    base.estado_envio = "confirmado".into();
                }
                mapa.insert(base.id.clone(), base);
            }
        }
    }
    let mut out: Vec<VideoAcesso> = mapa.into_values().collect();
    out.sort_by(|a, b| a.criado_em.cmp(&b.criado_em).then_with(|| a.id.cmp(&b.id)));
    out
}

fn merge_anexos(local: &[Anexo], remoto: &[Anexo]) -> Vec<Anexo> {
    let mut mapa: HashMap<String, Anexo> = HashMap::new();
    for a in local {
        mapa.insert(a.id.clone(), a.clone());
    }
    for r in remoto {
        match mapa.get(&r.id) {
            None => {
                mapa.insert(r.id.clone(), r.clone());
            }
            Some(l) => {
                let mut base = if r.atualizado_em > l.atualizado_em { r.clone() } else { l.clone() };
                if l.excluido_em.is_some() || r.excluido_em.is_some() {
                    base.excluido_em = l.excluido_em.clone().or_else(|| r.excluido_em.clone());
                }
                base.file_id = l.file_id.clone().or_else(|| r.file_id.clone());
                // Tipo e equipamento só se completam: um documento não muda de dono.
                base.tipo = l.tipo.clone().or_else(|| r.tipo.clone());
                base.equipamento_id = l.equipamento_id.clone().or_else(|| r.equipamento_id.clone());
                mapa.insert(base.id.clone(), base);
            }
        }
    }
    let mut out: Vec<Anexo> = mapa.into_values().collect();
    out.sort_by(|a, b| a.criado_em.cmp(&b.criado_em).then_with(|| a.id.cmp(&b.id)));
    out
}

/// Mescla uma obra local e sua versão remota do Google Drive sem descartar edições de nenhum aparelho.
/// Último evento do ciclo da obra (criação/restauração/desarquivar ou arquivar), em ms.
/// Data ilegível conta como a mais antiga.
fn evento_de_ciclo(o: &Obra) -> i64 {
    let ms = |s: &Option<String>| {
        s.as_deref()
            .and_then(|t| chrono::DateTime::parse_from_rfc3339(t).ok())
            .map_or(i64::MIN, |d| d.timestamp_millis())
    };
    ms(&o.ciclo_em).max(ms(&o.arquivada_em))
}

pub fn merge_obra(local: &Obra, remoto: &Obra) -> Obra {
    let remoto_mais_novo = candidato_vence(
        remoto.versao,
        &remoto.atualizado_em,
        &remoto.atualizado_por,
        local.versao,
        &local.atualizado_em,
        &local.atualizado_por,
    );

    let dados = DadosObra {
        nome: merge_campo_texto(&local.dados.nome, &remoto.dados.nome),
        fo: merge_campo_texto(&local.dados.fo, &remoto.dados.fo),
        orc: merge_campo_texto(&local.dados.orc, &remoto.dados.orc),
        cliente: merge_campo_texto(&local.dados.cliente, &remoto.dados.cliente),
        dono_da_obra: merge_campo_texto(&local.dados.dono_da_obra, &remoto.dados.dono_da_obra),
        telefone: merge_campo_texto(&local.dados.telefone, &remoto.dados.telefone),
        telefone_dono: merge_campo_texto(&local.dados.telefone_dono, &remoto.dados.telefone_dono),
        contato: merge_campo_texto(&local.dados.contato, &remoto.dados.contato),
        material: merge_campo_texto(&local.dados.material, &remoto.dados.material),
        espessura: merge_campo_texto(&local.dados.espessura, &remoto.dados.espessura),
        frentes: merge_campo_texto(&local.dados.frentes, &remoto.dados.frentes),
        instalacao: merge_campo_texto(&local.dados.instalacao, &remoto.dados.instalacao),
        pormenores: merge_campo_livre(&local.dados.pormenores, &remoto.dados.pormenores),
        data_visita: merge_campo_texto(&local.dados.data_visita, &remoto.dados.data_visita),
        tecnico: merge_campo_texto(&local.dados.tecnico, &remoto.dados.tecnico),
        morada: merge_campo_texto(&local.dados.morada, &remoto.dados.morada),
    };

    let localizacao = Localizacao {
        prevista: match (&local.localizacao.prevista, &remoto.localizacao.prevista) {
            (Some(a), Some(b)) => Some(if b.atualizado_em > a.atualizado_em { b.clone() } else { a.clone() }),
            (a, b) => a.clone().or_else(|| b.clone()),
        },
        capturada: match (&local.localizacao.capturada, &remoto.localizacao.capturada) {
            (Some(a), Some(b)) => Some(if b.atualizado_em > a.atualizado_em { b.clone() } else { a.clone() }),
            (a, b) => a.clone().or_else(|| b.clone()),
        },
        link_pendente_resolucao: local
            .localizacao
            .link_pendente_resolucao
            .clone()
            .or_else(|| remoto.localizacao.link_pendente_resolucao.clone()),
    };

    let mut notas = merge_notas(&local.notas, &remoto.notas);
    for n in &mut notas {
        let l_match = local.notas.iter().find(|x| x.id == n.id);
        let r_match = remoto.notas.iter().find(|x| x.id == n.id);
        // O arquivo e o estado de envio vêm do lado cuja nota ficou (um desenho editado é outro arquivo).
        let (fica, outra) = match (l_match, r_match) {
            (Some(l), Some(r)) if nota_remota_vence(l, r) => (Some(r), Some(l)),
            (None, r) => (r, None),
            (l, r) => (l, r),
        };
        n.drive_midia_file_id = fica
            .and_then(|x| x.drive_midia_file_id.clone())
            .or_else(|| outra.and_then(|x| x.drive_midia_file_id.clone()));
        n.sincronizada_versao = fica.map_or(0, |x| x.sincronizada_versao);
    }

    let mut equipamentos = merge_equipamentos(&local.equipamentos, &remoto.equipamentos);
    for eq in &mut equipamentos {
        let l_match = local.equipamentos.iter().find(|x| x.id == eq.id);
        let r_match = remoto.equipamentos.iter().find(|x| x.id == eq.id);
        let l_sync = l_match.map(|x| x.sincronizada_versao).unwrap_or(0);
        let r_sync = r_match.map(|x| x.sincronizada_versao).unwrap_or(0);
        eq.sincronizada_versao = l_sync.max(r_sync);
        if eq.nota_id.is_none() {
            eq.nota_id = l_match
                .and_then(|x| x.nota_id.clone())
                .or_else(|| r_match.and_then(|x| x.nota_id.clone()));
        }
    }

    let mut acesso_nota_ids = local.acesso_nota_ids.clone();
    for id in &remoto.acesso_nota_ids {
        if !acesso_nota_ids.contains(id) {
            acesso_nota_ids.push(id.clone());
        }
    }

    let mut itens = local.itens.clone();
    // Resposta retirada (voltar ao do prédio) não pode reaparecer pela cópia antiga do outro lado.
    let local_ja_viu_remoto = local.sincronizada_versao >= remoto.versao;
    let local_sem_edicao = local.versao <= local.sincronizada_versao;
    if remoto_mais_novo && local_sem_edicao {
        itens.respostas.clone_from(&remoto.itens.respostas);
    }
    for (k, v) in &remoto.itens.respostas {
        if (!itens.respostas.contains_key(k) && !local_ja_viu_remoto) || remoto_mais_novo {
            itens.respostas.insert(k.clone(), v.clone());
        }
    }
    // Item a item, quando se sabe a hora: a resposta (ou a retirada dela) mais nova vale.
    let horas: std::collections::BTreeSet<_> = local.itens.respondido_em.keys().chain(remoto.itens.respondido_em.keys()).collect();
    for k in horas {
        let (l, r) = (local.itens.respondido_em.get(k), remoto.itens.respondido_em.get(k));
        // No mesmo segundo, decide a obra mais nova.
        let vence = if r > l || (r == l && remoto_mais_novo) { &remoto.itens } else { &local.itens };
        match vence.respostas.get(k) {
            Some(v) => itens.respostas.insert(k.clone(), v.clone()),
            None => itens.respostas.remove(k),
        };
        if let Some(em) = l.max(r) {
            itens.respondido_em.insert(k.clone(), em.clone());
        }
    }

    let conferencia = match (&local.conferencia.atualizado_em, &remoto.conferencia.atualizado_em) {
        (Some(a), Some(b)) if b > a => remoto.conferencia.clone(),
        (None, Some(_)) => remoto.conferencia.clone(),
        _ if local.conferencia.itens.is_empty() && !remoto.conferencia.itens.is_empty() => remoto.conferencia.clone(),
        _ => local.conferencia.clone(),
    };

    let ciclo_vencedor = if evento_de_ciclo(remoto) > evento_de_ciclo(local) { remoto } else { local };

    let (atualizado_em, atualizado_por) = if remoto_mais_novo {
        (remoto.atualizado_em.clone(), remoto.atualizado_por.clone())
    } else {
        (local.atualizado_em.clone(), local.atualizado_por.clone())
    };

    Obra {
        esquema: local.esquema.max(remoto.esquema),
        id: local.id.clone(),
        // Obra que virou prédio no outro aparelho.
        tipo: if remoto_mais_novo { remoto.tipo } else { local.tipo },
        // Uma obra só anda para a frente: concluída num aparelho não volta por uma mudança feita noutro.
        estado: [EstadoObra::Concluida, EstadoObra::EmObra]
            .into_iter()
            .find(|e| local.estado == *e || remoto.estado == *e)
            .unwrap_or(local.estado),
        origem: local.origem.clone(),
        criado_em: if local.criado_em <= remoto.criado_em { local.criado_em.clone() } else { remoto.criado_em.clone() },
        atualizado_em,
        atualizado_por,
        versao: local.versao.max(remoto.versao),
        dados,
        localizacao,
        fotos: merge_fotos(&local.fotos, &remoto.fotos),
        videos_acesso: merge_videos(&local.videos_acesso, &remoto.videos_acesso),
        equipamentos,
        notas,
        acesso_nota_ids,
        conferencia,
        itens,
        // Lista antiga de apartamentos ainda por converter do outro lado: não se perde.
        predio: match (&local.predio, &remoto.predio) {
            (Some(l), Some(r)) if l.apartamentos.is_empty() => {
                Some(crate::model::Predio { apartamentos: r.apartamentos.clone(), ..l.clone() })
            }
            (l, r) => l.clone().or_else(|| r.clone()),
        },
        anexos: merge_anexos(&local.anexos, &remoto.anexos),
        conclusao: {
            let (l, r) = (&local.conclusao, &remoto.conclusao);
            let (fica, outra) = if r.concluida_em.is_some() && (remoto_mais_novo || l.concluida_em.is_none()) { (r, l) } else { (l, r) };
            let mut c = fica.clone();
            // O celular não envia as pendências: não se perdem por isso.
            if c.pendencias_na_conclusao.is_empty() && c.concluida_em == outra.concluida_em {
                c.pendencias_na_conclusao.clone_from(&outra.pendencias_na_conclusao);
            }
            c.editada_apos_conclusao_em = c.editada_apos_conclusao_em.max(outra.editada_apos_conclusao_em.clone());
            c
        },
        planilha: local.planilha.clone().or_else(|| remoto.planilha.clone()),
        link_pasta_planilha: if remoto_mais_novo {
            remoto.link_pasta_planilha.clone().or_else(|| local.link_pasta_planilha.clone())
        } else {
            local.link_pasta_planilha.clone().or_else(|| remoto.link_pasta_planilha.clone())
        },
        excluido_em: local.excluido_em.clone().or_else(|| remoto.excluido_em.clone()),
        // Ciclo e arquivamento andam juntos e vêm do lado com o evento mais recente
        // (desarquivar/restaurar mexe no ciclo; arquivar, na data de arquivo).
        ciclo_em: ciclo_vencedor.ciclo_em.clone().or_else(|| local.ciclo_em.clone()).or_else(|| remoto.ciclo_em.clone()),
        arquivada_em: ciclo_vencedor.arquivada_em.clone(),
        medida_em: crate::rules::job::mais_antiga(local.medida_em.as_deref().into_iter().chain(remoto.medida_em.as_deref())),
        drive_pasta_id: local.drive_pasta_id.clone().or_else(|| remoto.drive_pasta_id.clone()),
        drive_obra_json_id: local.drive_obra_json_id.clone().or_else(|| remoto.drive_obra_json_id.clone()),
        sincronizada_versao: local.sincronizada_versao.max(remoto.sincronizada_versao),
        so_planilha: local.so_planilha && remoto.so_planilha,
        spreadsheet_key: local.spreadsheet_key.clone().or_else(|| remoto.spreadsheet_key.clone()),
        // Um app antigo regrava a obra sem estes campos: ausente nunca apaga o que já se sabe.
        predio_id: local.predio_id.clone().or_else(|| remoto.predio_id.clone()),
        equipamentos_ocultos: if remoto_mais_novo {
            remoto.equipamentos_ocultos.clone().or_else(|| local.equipamentos_ocultos.clone())
        } else {
            local.equipamentos_ocultos.clone().or_else(|| remoto.equipamentos_ocultos.clone())
        },
    }
}
