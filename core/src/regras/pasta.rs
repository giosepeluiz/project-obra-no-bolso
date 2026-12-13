//! Regras de nomes de pastas, duplicados e exportação segura (`especificacao/01-PROJETO.md` §5.2, `07-SEGURANCA-PRIVACIDADE.md`).

use std::path::{Path, PathBuf};

const NOMES_RESERVADOS_WINDOWS: &[&str] = &[
    "CON", "PRN", "AUX", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8",
    "COM9", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
];

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct NomePastaNormalizado {
    pub nome: String,
    pub truncado: bool,
}

/// Normaliza o nome da pasta da obra seguindo:
/// - padrão `"FO <fo> - <cliente> - <dono>"` quando houver FO e cliente;
/// - sempre MAIÚSCULAS;
/// - caracteres proibidos no Windows (`\ / : * ? " < > |`) convertidos para `-`;
/// - remove caracteres de controle e protege contra nomes reservados (`CON`, `NUL`, etc.);
/// - limita a 120 caracteres.
pub fn normalizar_nome_pasta(
    fo: Option<&str>,
    cliente: Option<&str>,
    dono_ou_nome: &str,
) -> NomePastaNormalizado {
    let base = match (
        fo.map(str::trim).filter(|s| !s.is_empty()),
        cliente.map(str::trim).filter(|s| !s.is_empty()),
    ) {
        (Some(f), Some(c)) => format!("FO {f} - {c} - {}", dono_ou_nome.trim()),
        (Some(f), None) => format!("FO {f} - {}", dono_ou_nome.trim()),
        _ => dono_ou_nome.trim().to_string(),
    };

    let limpo: String = base
        .chars()
        .filter(|c| !c.is_control())
        .map(|c| match c {
            '\\' | '/' | ':' | '*' | '?' | '"' | '<' | '>' | '|' => '-',
            outro => outro,
        })
        .collect::<String>()
        .to_uppercase();

    let mut compacto = limpo.split_whitespace().collect::<Vec<_>>().join(" ");
    compacto = compacto.trim_matches('.').trim().to_string();
    if compacto.is_empty() {
        compacto = "OBRA SEM NOME".to_string();
    }

    if NOMES_RESERVADOS_WINDOWS.contains(&compacto.as_str()) {
        compacto = format!("OBRA-{compacto}");
    }

    let mut truncado = false;
    if compacto.chars().count() > 120 {
        compacto = compacto.chars().take(120).collect();
        truncado = true;
    }

    NomePastaNormalizado {
        nome: compacto,
        truncado,
    }
}

/// Sugere um sufixo `" (2)"`, `" (3)"` caso o nome já exista na lista de obras ativas.
pub fn resolver_nome_duplicado(nome_desejado: &str, existentes: &[String]) -> String {
    let eh_igual = |a: &str, b: &str| a.trim().eq_ignore_ascii_case(b.trim());
    if !existentes.iter().any(|e| eh_igual(e, nome_desejado)) {
        return nome_desejado.to_string();
    }
    let mut n = 2usize;
    loop {
        let candidato = format!("{nome_desejado} ({n})");
        if !existentes.iter().any(|e| eh_igual(e, &candidato)) {
            return candidato;
        }
        n += 1;
    }
}

/// Garante que a exportação local da obra jamais escape da pasta base escolhida pelo usuário (`T-134`).
pub fn caminho_exportacao_seguro(pasta_base: &Path, nome_obra: &str) -> PathBuf {
    let limpo = normalizar_nome_pasta(None, None, nome_obra).nome;
    // Remove qualquer sequência residual de ".."
    let seguro = limpo.replace("..", "-");
    pasta_base.join(seguro)
}
