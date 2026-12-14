//! Nome com que uma foto sai do app: obra (ou cliente), data e hora locais.

use std::collections::HashMap;

use chrono::{DateTime, Local};

use crate::modelo::Obra;

fn limpar(texto: &str) -> String {
    let sem_proibidos: String = texto
        .chars()
        .map(|c| if c.is_control() || "\\/:*?\"<>|".contains(c) { ' ' } else { c })
        .collect();
    let junto = sem_proibidos.split_whitespace().collect::<Vec<_>>().join(" ");
    junto.trim_matches(|c| c == ' ' || c == '.').chars().take(60).collect::<String>().trim_end().to_string()
}

/// "Nome_2026-12-13_22-39-05", sem caracteres proibidos em nomes de arquivo.
pub fn nome_base_foto(obra: &str, cliente: &str, capturada_em: &str) -> String {
    let origem = if obra.trim().is_empty() { cliente } else { obra };
    let mut nome = limpar(origem);
    if nome.is_empty() {
        nome = "Obra".into();
    }
    let quando = DateTime::parse_from_rfc3339(capturada_em)
        .map(|d| d.with_timezone(&Local).format("%Y-%m-%d_%H-%M-%S").to_string())
        .unwrap_or_else(|_| "sem-data".into());
    format!("{nome}_{quando}")
}

/// Nome (sem extensão) de cada foto da obra; repetidas no mesmo segundo ganham (2), (3)…
pub fn nomes_das_fotos(obra: &Obra) -> HashMap<String, String> {
    let mut fotos: Vec<_> = obra.fotos.iter().collect();
    fotos.sort_by(|a, b| (&a.capturada_em, &a.id).cmp(&(&b.capturada_em, &b.id)));
    let mut usados: HashMap<String, usize> = HashMap::new();
    fotos
        .into_iter()
        .map(|f| {
            let base = nome_base_foto(&obra.dados.nome.valor, &obra.dados.cliente.valor, &f.capturada_em);
            let n = usados.entry(base.clone()).and_modify(|n| *n += 1).or_insert(1);
            let nome = if *n == 1 { base } else { format!("{base} ({n})") };
            (f.id.clone(), nome)
        })
        .collect()
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn usa_cliente_quando_nao_ha_nome_e_remove_caracteres_de_caminho() {
        assert!(nome_base_foto("", "Maria/Silva", "2026-12-13T12:00:00Z").starts_with("Maria Silva_2026-12-13_"));
        assert!(nome_base_foto("..\\..\\x", "", "2026-12-13T12:00:00Z").starts_with("x_"));
        assert_eq!(nome_base_foto("", "", "ontem"), "Obra_sem-data");
    }
}
