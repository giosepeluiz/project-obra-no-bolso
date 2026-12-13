//! Verificador seguro de atualizações (`PADROES.md` §7):
//! impede downgrade de versão e exige conferência exata do hash SHA-256 antes de instalar.

use sha2::{Digest, Sha256};

#[derive(Debug, Clone, serde::Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct ResultadoValidacaoAtualizacao {
    pub pode_atualizar: bool,
    pub versao_atual: String,
    pub versao_candidata: String,
    pub sha256_calculado: String,
    pub motivo: String,
}

fn parse_semver_simples(v: &str) -> Option<(u64, u64, u64)> {
    let limpo = v.trim().trim_start_matches('v').split('-').next()?;
    let mut partes = limpo.split('.');
    let maior = partes.next()?.parse::<u64>().ok()?;
    let menor = partes.next()?.parse::<u64>().ok()?;
    let correcao = partes.next()?.parse::<u64>().ok()?;
    if partes.next().is_some() {
        return None;
    }
    Some((maior, menor, correcao))
}

/// Valida que a versão candidata é estritamente maior que a atual (anti-downgrade)
/// e que os bytes fornecidos batem exatamente com `sha256_esperado`.
pub fn validar_atualizacao_segura(
    versao_atual: &str,
    versao_candidata: &str,
    sha256_esperado: &str,
    bytes_pacote: &[u8],
) -> ResultadoValidacaoAtualizacao {
    let sha256_calculado: String = Sha256::digest(bytes_pacote)
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();

    let Some(atual) = parse_semver_simples(versao_atual) else {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Versão atual com formato inválido.".into(),
        };
    };

    let Some(cand) = parse_semver_simples(versao_candidata) else {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Versão candidata com formato inválido.".into(),
        };
    };

    if cand <= atual {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Downgrade bloqueado: a versão candidata não é mais nova que a instalada.".into(),
        };
    }

    let esperado = sha256_esperado.trim().to_ascii_lowercase();
    if esperado.len() != 64 || !esperado.eq_ignore_ascii_case(&sha256_calculado) {
        return ResultadoValidacaoAtualizacao {
            pode_atualizar: false,
            versao_atual: versao_atual.to_string(),
            versao_candidata: versao_candidata.to_string(),
            sha256_calculado,
            motivo: "Checksum SHA-256 divergente ou inválido.".into(),
        };
    }

    ResultadoValidacaoAtualizacao {
        pode_atualizar: true,
        versao_atual: versao_atual.to_string(),
        versao_candidata: versao_candidata.to_string(),
        sha256_calculado,
        motivo: "Atualização válida (versão superior e checksum SHA-256 conferido).".into(),
    }
}
