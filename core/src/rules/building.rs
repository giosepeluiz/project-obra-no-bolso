//! Prédio e apartamentos: cada apartamento é uma obra completa (`Obra::predio_id`) que herda do
//! prédio tudo o que não foi marcado como diferente.
//!
//! - Dados: campo vazio no apartamento = igual ao prédio.
//! - Checklist: item sem resposta no apartamento = resposta do prédio.
//! - Equipamentos: valem os do prédio, menos os retirados neste apartamento
//!   (`equipamentos_ocultos`) e os trocados por um próprio (`Equipamento::substitui_id`).
//!
//! Nada herdado é gravado no apartamento: por isso uma mudança no prédio chega a todos.

use thiserror::Error;

use crate::model::{
    novo_id_v7, CampoVersionado, DadosObra, Equipamento, Obra, OrigemNota, TipoObra,
};
use crate::rules::job::criar_obra;

pub const MAX_NOME_APARTAMENTO: usize = 60;
pub const MAX_APARTAMENTOS_POR_VEZ: usize = 200;

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroPredio {
    #[error("Informe o nome de pelo menos um apartamento.")]
    SemNome,
    #[error("O nome do apartamento pode ter até {MAX_NOME_APARTAMENTO} letras.")]
    NomeLongo,
    #[error("Adicione no máximo {MAX_APARTAMENTOS_POR_VEZ} apartamentos de cada vez.")]
    Demais,
    #[error("Já existe neste prédio: {0}.")]
    Repetido(String),
    #[error("Equipamento do prédio não encontrado.")]
    EquipamentoNaoEncontrado,
}

/// Como um equipamento do prédio vale num apartamento.
#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize, serde::Deserialize)]
pub enum EquipamentoNoApartamento {
    /// Igual ao prédio (padrão).
    #[serde(rename = "same")]
    Igual,
    /// Um próprio deste apartamento, no lugar do que vem do prédio.
    #[serde(rename = "different")]
    Diferente,
    /// Este apartamento não tem este equipamento.
    #[serde(rename = "none")]
    SemEle,
}

/// Limpa e confere os nomes pedidos; `existentes` são os apartamentos ativos do prédio.
/// Um nome errado recusa o pedido inteiro, para nunca criar só metade.
pub fn validar_nomes(pedidos: &[String], existentes: &[String]) -> Result<Vec<String>, ErroPredio> {
    let nomes: Vec<String> = pedidos
        .iter()
        .map(|n| n.split_whitespace().collect::<Vec<_>>().join(" "))
        .filter(|n| !n.is_empty())
        .collect();
    if nomes.is_empty() {
        return Err(ErroPredio::SemNome);
    }
    if nomes.len() > MAX_APARTAMENTOS_POR_VEZ {
        return Err(ErroPredio::Demais);
    }
    if nomes.iter().any(|n| n.chars().count() > MAX_NOME_APARTAMENTO) {
        return Err(ErroPredio::NomeLongo);
    }
    let mut vistos: Vec<String> = existentes.iter().map(|n| n.trim().to_uppercase()).collect();
    for n in &nomes {
        let chave = n.to_uppercase();
        if vistos.contains(&chave) {
            return Err(ErroPredio::Repetido(n.clone()));
        }
        vistos.push(chave);
    }
    Ok(nomes)
}

/// Apartamento novo: uma obra sem nada próprio, ou seja, toda igual ao prédio.
pub fn novo_apartamento(predio_id: &str, nome: &str, plataforma: &str, aparelho_id: &str, agora: &str) -> Obra {
    let mut apto = criar_obra(nome, TipoObra::Obra, plataforma, aparelho_id, agora);
    apto.predio_id = Some(predio_id.to_string());
    apto
}

/// Equipamentos que valem no apartamento: os próprios e os herdados do prédio.
pub fn equipamentos_do_apartamento(apto: &Obra, predio: &Obra) -> Vec<Equipamento> {
    let proprios: Vec<&Equipamento> = apto.equipamentos.iter().filter(|e| e.excluido_em.is_none()).collect();
    let ocultos = apto.equipamentos_ocultos.as_deref().unwrap_or_default();
    predio
        .equipamentos
        .iter()
        .filter(|e| e.excluido_em.is_none() && !ocultos.contains(&e.id))
        .filter(|e| !proprios.iter().any(|p| p.substitui_id.as_deref() == Some(e.id.as_str())))
        .chain(proprios.iter().copied())
        .cloned()
        .collect()
}

/// O apartamento como ele é de verdade, com o que vem do prédio. Só para mostrar e exportar:
/// nunca gravar, senão o herdado viraria próprio.
pub fn obra_efetiva(apto: &Obra, predio: &Obra) -> Obra {
    let mut o = apto.clone();
    o.equipamentos = equipamentos_do_apartamento(apto, predio);
    for (d, p) in campos_herdaveis_mut(&mut o.dados).into_iter().zip(campos_herdaveis(&predio.dados)) {
        if d.valor.trim().is_empty() {
            d.valor.clone_from(&p.valor);
        }
    }
    for (id, r) in &predio.itens.respostas {
        o.itens.respostas.entry(id.clone()).or_insert_with(|| r.clone());
    }
    if o.localizacao.capturada.is_none() && o.localizacao.prevista.is_none() {
        o.localizacao = predio.localizacao.clone();
    }
    if o.link_pasta_planilha.is_none() {
        o.link_pasta_planilha.clone_from(&predio.link_pasta_planilha);
    }
    o
}

/// Todos os campos de dados que o apartamento herda (o nome é sempre dele).
pub fn campos_herdaveis(d: &DadosObra) -> [&CampoVersionado<String>; 15] {
    [
        &d.fo, &d.orc, &d.cliente, &d.dono_da_obra, &d.telefone, &d.telefone_dono, &d.contato, &d.material,
        &d.espessura, &d.frentes, &d.instalacao, &d.pormenores, &d.data_visita, &d.tecnico, &d.morada,
    ]
}

fn campos_herdaveis_mut(d: &mut DadosObra) -> [&mut CampoVersionado<String>; 15] {
    [
        &mut d.fo, &mut d.orc, &mut d.cliente, &mut d.dono_da_obra, &mut d.telefone, &mut d.telefone_dono,
        &mut d.contato, &mut d.material, &mut d.espessura, &mut d.frentes, &mut d.instalacao, &mut d.pormenores,
        &mut d.data_visita, &mut d.tecnico, &mut d.morada,
    ]
}

/// Valor a gravar no apartamento: o mesmo do prédio grava-se vazio, para continuar a segui-lo.
pub fn valor_proprio(novo: &str, do_predio: &str) -> String {
    let novo = novo.trim();
    if novo == do_predio.trim() { String::new() } else { novo.to_string() }
}

/// Marca como um equipamento do prédio vale neste apartamento.
/// "Diferente" cria um próprio já preenchido com os dados do prédio, pronto para editar.
pub fn marcar_equipamento(
    apto: &mut Obra,
    predio: &Obra,
    equipamento_id: &str,
    modo: EquipamentoNoApartamento,
    aparelho_id: &str,
    agora: &str,
) -> Result<(), ErroPredio> {
    let original = predio
        .equipamentos
        .iter()
        .find(|e| e.id == equipamento_id && e.excluido_em.is_none())
        .ok_or(ErroPredio::EquipamentoNaoEncontrado)?;
    let mut ocultos = apto.equipamentos_ocultos.take().unwrap_or_default();
    ocultos.retain(|id| id != equipamento_id);
    if modo == EquipamentoNoApartamento::SemEle {
        ocultos.push(equipamento_id.to_string());
    }
    apto.equipamentos_ocultos = Some(ocultos);

    let substitui = |e: &Equipamento| e.excluido_em.is_none() && e.substitui_id.as_deref() == Some(equipamento_id);
    if modo == EquipamentoNoApartamento::Diferente {
        if !apto.equipamentos.iter().any(substitui) {
            apto.equipamentos.push(Equipamento {
                id: novo_id_v7(),
                substitui_id: Some(equipamento_id.to_string()),
                // Fotos e nota são do equipamento do prédio; o deste apartamento terá as suas.
                fotos: Vec::new(),
                nota_id: None,
                vinculo_de: None,
                criado_em: agora.to_string(),
                atualizado_em: agora.to_string(),
                atualizado_por: aparelho_id.to_string(),
                versao: 1,
                sincronizada_versao: 0,
                historico: Vec::new(),
                excluido_em: None,
                ..original.clone()
            });
        }
        return Ok(());
    }
    for e in apto.equipamentos.iter_mut().filter(|e| substitui(e)) {
        excluir_equipamento(e, aparelho_id, agora);
    }
    Ok(())
}

/// Exclusão marcada (e não apagada), para que chegue aos outros aparelhos na sincronização.
pub fn excluir_equipamento(e: &mut Equipamento, aparelho_id: &str, agora: &str) {
    e.excluido_em = Some(agora.to_string());
    e.atualizado_em = agora.to_string();
    e.atualizado_por = aparelho_id.to_string();
    e.versao += 1;
}

/// Apartamentos do formato antigo (só uma lista de nomes dentro do prédio) viram obras completas.
/// O id é mantido: dois aparelhos que convertam ao mesmo tempo chegam à mesma obra.
pub fn retirar_apartamentos_antigos(predio: &mut Obra, aparelho_id: &str, agora: &str) -> Vec<Obra> {
    let (predio_id, origem) = (predio.id.clone(), predio.origem.clone());
    let Some(dados) = predio.predio.as_mut().filter(|p| !p.apartamentos.is_empty()) else {
        return Vec::new();
    };
    let antigos = std::mem::take(&mut dados.apartamentos);
    predio.atualizado_em = agora.to_string();
    predio.atualizado_por = aparelho_id.to_string();
    predio.versao += 1;
    antigos
        .iter()
        .filter(|a| a.excluido_em.is_none())
        .map(|a| {
            let mut o = novo_apartamento(&predio_id, &a.nome, &origem, aparelho_id, &a.criado_em);
            o.id.clone_from(&a.id);
            o.atualizado_em.clone_from(&a.atualizado_em);
            o.fotos.clone_from(&a.fotos);
            o.notas.clone_from(&a.notas);
            o.acesso_nota_ids =
                a.notas.iter().filter(|n| n.origem == OrigemNota::AcessoObra).map(|n| n.id.clone()).collect();
            o.conferencia = a.conferencia.clone();
            // Equipamento ligado a outro apartamento passa a cópia própria: os dados do original.
            o.equipamentos = a
                .equipamentos
                .iter()
                .map(|e| {
                    let mut e = e.clone();
                    if let Some(orig) = e.vinculo_de.take().and_then(|v| {
                        antigos
                            .iter()
                            .find(|x| x.id == v.apartamento_id)
                            .and_then(|x| x.equipamentos.iter().find(|y| y.id == v.equipamento_id))
                    }) {
                        e = Equipamento {
                            id: e.id, fotos: Vec::new(), nota_id: None, vinculo_de: None,
                            criado_em: e.criado_em, atualizado_em: e.atualizado_em, atualizado_por: e.atualizado_por,
                            versao: e.versao, sincronizada_versao: 0, historico: e.historico,
                            excluido_em: e.excluido_em, ..orig.clone()
                        };
                    }
                    e
                })
                .collect();
            o
        })
        .collect()
}

/// Nome sem acentos nem sinais, com números e letras separados: "1ºEsq." → "1 ESQ".
fn normalizar_apartamento(nome: &str) -> String {
    let mut s = String::new();
    for c in nome.chars().flat_map(char::to_uppercase) {
        let c = match c {
            'Á' | 'À' | 'Â' | 'Ã' | 'Ä' => 'A',
            'É' | 'È' | 'Ê' | 'Ë' => 'E',
            'Í' | 'Ì' | 'Î' | 'Ï' => 'I',
            'Ó' | 'Ò' | 'Ô' | 'Õ' | 'Ö' => 'O',
            'Ú' | 'Ù' | 'Û' | 'Ü' => 'U',
            'Ç' => 'C',
            c if c.is_ascii_alphanumeric() || c == '-' => c,
            _ => ' ',
        };
        let muda = s.chars().last().is_some_and(|u| (u.is_ascii_digit() && c.is_ascii_alphabetic()) || (u.is_ascii_alphabetic() && c.is_ascii_digit()));
        if muda || (c == ' ' && !s.ends_with(' ')) {
            s.push(' ');
        }
        if c != ' ' {
            s.push(c);
        }
    }
    s.trim().to_string()
}

/// Expressão já compilada (ordenar um prédio grande faz milhares de comparações).
fn re(padrao: &'static str) -> regex::Regex {
    use std::{cell::RefCell, collections::HashMap};
    thread_local!(static CACHE: RefCell<HashMap<&'static str, regex::Regex>> = RefCell::new(HashMap::new()));
    CACHE.with(|c| c.borrow_mut().entry(padrao).or_insert_with(|| regex::Regex::new(padrao).unwrap()).clone())
}

/// Números comparados como números, e antes das letras.
fn pedacos(s: &str) -> Vec<(u8, u64, String)> {
    re(r"[0-9]+|[^0-9]+")
        .find_iter(s)
        .map(|m| m.as_str().trim_matches([' ', '-']))
        .filter(|p| !p.is_empty())
        .map(|p| match p.parse::<u64>() {
            Ok(n) => (0, n, String::new()),
            Err(_) => (1, 0, p.to_string()),
        })
        .collect()
}

/// Bloco, andar e lado, escritos de qualquer jeito ("1º ESQ", "1 Esquerdo", "Apto 1-ESQ").
fn chave_apartamento(nome: &str) -> (Vec<(u8, u64, String)>, i64, u8, Vec<(u8, u64, String)>) {
    let norma = normalizar_apartamento(nome);
    let mut resto = norma.clone();
    let mut bloco = String::new();
    if let Some(c) = re(r"\bBL(?:OCO|OC|OQUE)?\b[ -]*([A-Z]+|[0-9]+)").captures(&norma) {
        bloco = c[1].to_string();
        let m = c.get(0).unwrap();
        resto = format!("{}{}", &norma[..m.start()], re(r"^(-\s*|\s+-\s+)").replace(&norma[m.end()..], ""));
    }
    resto = re(r"\b(?:APTO|APT|AP|APARTAMENTO|FRACAO|ANDAR|PISO)\b-?").replace_all(&resto, "").to_string();
    let tem = |p: &'static str| re(p).is_match(&resto);
    let frente = tem(r"\b(?:FRT|FTE|FRENTE)\b");
    let lado = if tem(r"\b(?:ESQ|ESQUERD[OA])\b") {
        if frente { 2 } else { 1 }
    } else if tem(r"\b(?:DTO|DRT|DIR|DIREIT[OA])\b") {
        if frente { 4 } else { 5 }
    } else if frente {
        3
    } else {
        6
    };
    let resto = re(r"\b(?:FRT|FTE|FRENTE|ESQ|ESQUERD[OA]|DTO|DRT|DIR|DIREIT[OA])\b-?").replace_all(&resto, "").trim().to_string();
    let numero = |t: &str| t.parse::<i64>().unwrap_or(0);
    let andar = if re(r"^(?:R ?-? ?C|RES DO CHAO|TERREO)\b").is_match(&resto) {
        0
    } else if let Some(c) = re(r"^(?:CAVE|CV)\b[ -]*([0-9]{0,9})").captures(&resto) {
        -numero(&c[1]).max(1)
    } else if let Some(c) = re(r"^(-?[0-9]{1,9})").captures(&resto) {
        numero(&c[1])
    } else {
        i64::MAX
    };
    (pedacos(&bloco), andar, lado, pedacos(&norma))
}

/// Ordem crescente: bloco, andar, lado e, no resto, os números como números (2A antes de 10A).
/// A mesma regra está em `data/building.ts` (PC) e `BuildingRules.kt` (Android).
pub fn comparar_apartamentos(a: &str, b: &str) -> std::cmp::Ordering {
    chave_apartamento(a).cmp(&chave_apartamento(b)).then_with(|| a.cmp(b))
}

#[cfg(test)]
mod testes {
    use super::*;
    use crate::items::Resposta;
    use crate::model::{Apartamento, OrigemEquipamento, VinculoEquipamento};
    use crate::sync::merge_obra;

    const T0: &str = "2026-12-22T10:00:00Z";
    const T1: &str = "2026-12-22T11:00:00Z";

    fn eq(id: &str, modelo: &str) -> Equipamento {
        Equipamento {
            id: id.into(), categoria: "cuba".into(), rotulo: "Cuba".into(), marca: "Teka".into(), modelo: modelo.into(),
            referencia: String::new(), instalacao: String::new(), origem: OrigemEquipamento::Cliente,
            medida_corte: "48.0".into(), observacao: String::new(), fotos: vec!["f1".into()], nota_id: Some("n1".into()),
            vinculo_de: None, substitui_id: None, criado_em: T0.into(), atualizado_em: T0.into(), atualizado_por: "pc".into(),
            versao: 1, sincronizada_versao: 1, historico: vec![], excluido_em: None,
        }
    }

    fn predio() -> Obra {
        let mut p = criar_obra("PREDIO", TipoObra::Predio, "pc", "pc", T0);
        p.dados.material.valor = "Granito".into();
        p.equipamentos = vec![eq("cuba", "Be Linea"), eq("ll", "LL 60")];
        p.itens.responder("rodatampos", Resposta { tem: Some(true), ..Default::default() }).unwrap();
        p
    }

    fn modelos(apto: &Obra, p: &Obra) -> Vec<String> {
        equipamentos_do_apartamento(apto, p).into_iter().map(|e| e.modelo).collect()
    }

    #[test]
    fn apartamento_segue_o_predio_ate_ser_marcado_diferente() {
        let mut p = predio();
        let mut a = novo_apartamento(&p.id, "1º ESQ", "pc", "pc", T0);
        let b = novo_apartamento(&p.id, "1º DTO", "pc", "pc", T0);
        assert_eq!(modelos(&a, &p), ["Be Linea", "LL 60"]);
        assert_eq!(obra_efetiva(&a, &p).dados.material.valor, "Granito");
        assert_eq!(obra_efetiva(&a, &p).itens.respostas["rodatampos"].tem, Some(true));

        marcar_equipamento(&mut a, &p, "cuba", EquipamentoNoApartamento::Diferente, "pc", T1).unwrap();
        marcar_equipamento(&mut a, &p, "cuba", EquipamentoNoApartamento::Diferente, "pc", T1).unwrap();
        assert_eq!(a.equipamentos.len(), 1, "marcar duas vezes não duplica");
        assert!(a.equipamentos[0].fotos.is_empty() && a.equipamentos[0].nota_id.is_none());
        a.equipamentos[0].modelo = "Outra".into();
        a.dados.material.valor = "Quartzo".into();
        a.itens.responder("rodatampos", Resposta { tem: Some(false), ..Default::default() }).unwrap();

        // O prédio muda: B acompanha tudo, A só o que não foi marcado.
        p.equipamentos[0].modelo = "Nova".into();
        p.equipamentos[1].modelo = "LL 45".into();
        p.dados.material.valor = "Mármore".into();
        assert_eq!(modelos(&b, &p), ["Nova", "LL 45"]);
        assert_eq!(modelos(&a, &p), ["LL 45", "Outra"]);
        assert_eq!(obra_efetiva(&a, &p).dados.material.valor, "Quartzo");
        assert_eq!(obra_efetiva(&b, &p).dados.material.valor, "Mármore");
        assert_eq!(obra_efetiva(&a, &p).itens.respostas["rodatampos"].tem, Some(false));

        marcar_equipamento(&mut a, &p, "ll", EquipamentoNoApartamento::SemEle, "pc", T1).unwrap();
        assert_eq!(modelos(&a, &p), ["Outra"]);
        for id in ["ll", "cuba"] {
            marcar_equipamento(&mut a, &p, id, EquipamentoNoApartamento::Igual, "pc", T1).unwrap();
        }
        assert_eq!(modelos(&a, &p), ["Nova", "LL 45"]);
        assert!(a.equipamentos[0].excluido_em.is_some(), "o próprio fica marcado, não some");
        assert_eq!(
            marcar_equipamento(&mut a, &p, "inexistente", EquipamentoNoApartamento::Igual, "pc", T1),
            Err(ErroPredio::EquipamentoNaoEncontrado)
        );
    }

    #[test]
    fn equipamento_apagado_no_predio_nao_apaga_o_diferente() {
        let mut p = predio();
        let mut a = novo_apartamento(&p.id, "2A", "pc", "pc", T0);
        marcar_equipamento(&mut a, &p, "cuba", EquipamentoNoApartamento::Diferente, "pc", T1).unwrap();
        excluir_equipamento(&mut p.equipamentos[0], "pc", T1);
        assert_eq!(modelos(&a, &p), ["LL 60", "Be Linea"]);
    }

    #[test]
    fn nomes_errados_recusam_o_pedido_inteiro() {
        let s = |v: &[&str]| v.iter().map(|x| x.to_string()).collect::<Vec<_>>();
        assert_eq!(validar_nomes(&s(&[" 1º  ESQ ", "", "1º DTO"]), &[]).unwrap(), ["1º ESQ", "1º DTO"]);
        assert_eq!(validar_nomes(&s(&["  ", ""]), &[]), Err(ErroPredio::SemNome));
        assert_eq!(validar_nomes(&s(&["2A", "1a"]), &s(&["1A"])), Err(ErroPredio::Repetido("1a".into())));
        assert_eq!(validar_nomes(&s(&["2A", "2a"]), &[]), Err(ErroPredio::Repetido("2a".into())));
        assert_eq!(validar_nomes(&["x".repeat(61)], &[]), Err(ErroPredio::NomeLongo));
        assert_eq!(validar_nomes(&(0..201).map(|n| n.to_string()).collect::<Vec<_>>(), &[]), Err(ErroPredio::Demais));
    }

    #[test]
    fn ordem_natural_com_40_apartamentos() {
        let mut nomes: Vec<String> = (1..=20).rev().flat_map(|n| [format!("{n}B"), format!("{n}A")]).collect();
        nomes.sort_by(|a, b| comparar_apartamentos(a, b));
        assert_eq!(nomes[..4], ["1A", "1B", "2A", "2B"]);
        assert_eq!(nomes[38..], ["20A", "20B"]);
        let mut pt = ["10º DTO", "2º ESQ", "R/C DTO", "1º DTO", "1º ESQ", "CAVE"];
        pt.sort_by(|a, b| comparar_apartamentos(a, b));
        let mut blocos = ["BLOCO 10 1A", "BLOCO 2 1A"];
        blocos.sort_by(|a, b| comparar_apartamentos(a, b));
        assert_eq!(blocos[0], "BLOCO 2 1A");
        assert_eq!(pt, ["CAVE", "R/C DTO", "1º ESQ", "1º DTO", "2º ESQ", "10º DTO"]);
    }

    #[test]
    fn ordem_crescente_escrita_de_qualquer_jeito() {
        let casos: [&[&str]; 5] = [
            &["CAVE 2", "-1 ESQ", "R/C ESQ", "rc dto", "1 ESQ", "1º FRT-ESQ", "1º Frente", "1º DTO", "Apto 2 Esquerdo", "2.º Dto", "3ESQ", "10 ESQ", "11º DTO"],
            &["1A", "1 B", "2º A", "2B", "10A", "10-B"],
            &["101", "102", "Apto 201", "1001"],
            &["1º ESQ", "BLOCO 2 1A", "BLOCO 10 1A", "BLOCO A 2º DTO", "Bl. A - 10 ESQ", "BLOCO B 1º ESQ", "BLOCO B-2 ESQ"],
            &["1º ESQ", "9º DTO", "LOJA 1", "LOJA 2", "LOJA 10", "PORTARIA"],
        ];
        for certa in casos {
            // Medidos ao contrário e aos saltos: a ordem é sempre a mesma.
            let mut a: Vec<&str> = certa.iter().rev().copied().collect();
            a.sort_by(|x, y| comparar_apartamentos(x, y));
            assert_eq!(a, certa);
            let mut b: Vec<&str> = certa.iter().skip(1).step_by(2).chain(certa.iter().step_by(2)).copied().collect();
            b.sort_by(|x, y| comparar_apartamentos(x, y));
            assert_eq!(b, certa);
        }
    }

    #[test]
    fn formato_antigo_vira_obra_sem_perder_nada() {
        let mut p = predio();
        let apto = |id: &str, nome: &str, eqs: Vec<Equipamento>, fora: bool| Apartamento {
            id: id.into(), nome: nome.into(), ordem: nome.into(), pasta_id: None, fotos: vec![], notas: vec![],
            conferencia: Default::default(), equipamentos: eqs, criado_em: T0.into(), atualizado_em: T0.into(),
            excluido_em: fora.then(|| T0.to_string()),
        };
        let ligado = Equipamento {
            modelo: "velho".into(),
            vinculo_de: Some(VinculoEquipamento { apartamento_id: "a1".into(), equipamento_id: "e1".into() }),
            ..eq("e2", "")
        };
        p.predio.as_mut().unwrap().apartamentos =
            vec![apto("a1", "1A", vec![eq("e1", "Original")], false), apto("a2", "1B", vec![ligado], false), apto("a3", "1C", vec![], true)];
        let v = p.versao;
        let novos = retirar_apartamentos_antigos(&mut p, "pc", T1);
        assert_eq!(novos.iter().map(|o| (o.id.as_str(), o.dados.nome.valor.as_str())).collect::<Vec<_>>(), [("a1", "1A"), ("a2", "1B")]);
        assert!(novos.iter().all(|o| o.predio_id.as_deref() == Some(p.id.as_str())));
        assert_eq!((novos[1].equipamentos[0].id.as_str(), novos[1].equipamentos[0].modelo.as_str()), ("e2", "Original"));
        assert!(p.predio.as_ref().unwrap().apartamentos.is_empty() && p.versao == v + 1);
        assert!(retirar_apartamentos_antigos(&mut p, "pc", T1).is_empty());
        assert_eq!(p.versao, v + 1, "sem nada a converter, não mexe na obra");
    }

    #[test]
    fn sincronizar_guarda_o_vinculo_e_leva_o_voltar_ao_predio() {
        let p = predio();
        let mut pc = novo_apartamento(&p.id, "1A", "pc", "pc", T0);
        marcar_equipamento(&mut pc, &p, "cuba", EquipamentoNoApartamento::Diferente, "pc", T0).unwrap();
        marcar_equipamento(&mut pc, &p, "ll", EquipamentoNoApartamento::SemEle, "pc", T0).unwrap();
        pc.itens.responder("rodatampos", Resposta { tem: Some(false), ..Default::default() }).unwrap();
        pc.sincronizada_versao = pc.versao;
        // Um app antigo regravou a obra sem conhecer os campos novos.
        let mut antigo = pc.clone();
        antigo.versao += 1;
        antigo.predio_id = None;
        antigo.equipamentos_ocultos = None;
        antigo.equipamentos[0].substitui_id = None;
        antigo.equipamentos[0].versao += 1;
        let m = merge_obra(&pc, &antigo);
        assert_eq!(m.predio_id, pc.predio_id);
        assert_eq!(modelos(&m, &p), ["Be Linea"], "a cuba própria continua no lugar da do prédio");

        // Volta tudo ao prédio num aparelho; a cópia do Drive ainda é a antiga.
        let remoto = pc.clone();
        let mut local = pc.clone();
        for id in ["cuba", "ll"] {
            marcar_equipamento(&mut local, &p, id, EquipamentoNoApartamento::Igual, "pc", T1).unwrap();
        }
        local.itens.responder("rodatampos", Resposta::default()).unwrap();
        local.versao += 1;
        local.atualizado_em = T1.into();
        for (l, r) in [(&local, &remoto), (&remoto, &local)] {
            let m = merge_obra(l, r);
            assert_eq!(modelos(&m, &p), ["Be Linea", "LL 60"]);
            assert!(m.itens.respostas.is_empty(), "a resposta retirada não volta");
        }
    }
}
