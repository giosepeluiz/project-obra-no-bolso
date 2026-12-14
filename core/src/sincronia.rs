//! Motor de junção (*merge*) item a item sem perder edições (`especificacao/02-ARQUITETURA.md` §4.3),
//! com suporte a desvio de relógio, marcas de exclusão, conflitos no histórico e reconstrução do índice.

use std::collections::{BTreeMap, HashMap};

use crate::modelo::{
    agora_utc_iso, parse_utc, CampoVersionado, ChaveConfig, ConfigSincronizada, ContagensObra,
    Equipamento, EquipamentoSnapshot, IndiceGeral, MotivoHistorico, Nota, Obra, ResumoObraIndice,
    ESQUEMA_ATUAL,
};
use crate::regras::obra::{atualizar_equipamento_com_historico, editar_nota_com_historico};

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
                crate::modelo::EntradaHistorico {
                    versao: perdedor.versao,
                    valor: perdedor.valor,
                    atualizado_em: perdedor.atualizado_em,
                    atualizado_por: perdedor.atualizado_por,
                    motivo: MotivoHistorico::Conflito,
                },
            );
            vencedor.historico.truncate(3);
        }
    }
    vencedor
}

/// Merge determinístico e comutativo de uma lista de notas com marcas de exclusão (`T-025`, `T-026`, `T-050`).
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

                if vencedor.texto != perdedor.texto {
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
    lista.sort_by(|a, b| a.criada_em.cmp(&b.criada_em).then_with(|| a.id.cmp(&b.id)));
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

                // Une fotos sem perder nenhuma captura
                for f in &perdedor.fotos {
                    if !vencedor.fotos.contains(f) {
                        vencedor.fotos.push(f.clone());
                    }
                }
                vencedor.fotos.sort();

                if vencedor.marca != perdedor.marca || vencedor.modelo != perdedor.modelo {
                    let snap_vencedor = EquipamentoSnapshot {
                        categoria: vencedor.categoria.clone(),
                        rotulo: vencedor.rotulo.clone(),
                        marca: vencedor.marca.clone(),
                        modelo: vencedor.modelo.clone(),
                        referencia: vencedor.referencia.clone(),
                        instalacao: vencedor.instalacao.clone(),
                        origem: vencedor.origem,
                        medida_corte: vencedor.medida_corte.clone(),
                        observacao: vencedor.observacao.clone(),
                    };
                    vencedor.marca = perdedor.marca.clone();
                    vencedor.modelo = perdedor.modelo.clone();
                    atualizar_equipamento_com_historico(
                        &mut vencedor,
                        snap_vencedor,
                        &perdedor.atualizado_por,
                        &perdedor.atualizado_em,
                        MotivoHistorico::Conflito,
                    );
                    vencedor.versao = l.versao.max(r.versao);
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
        tecnico_agenda: merge_chave_config(&local.tecnico_agenda, &remoto.tecnico_agenda),
        planilhas: merge_chave_config(&local.planilhas, &remoto.planilhas),
        nome_raiz: merge_chave_config(&local.nome_raiz, &remoto.nome_raiz),
        // Listas do usuário: fica a mais recente; a que só existe de um lado não se perde.
        itens_checklist: merge_opcional(&local.itens_checklist, &remoto.itens_checklist),
        tecnicos: merge_opcional(&local.tecnicos, &remoto.tecnicos),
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
