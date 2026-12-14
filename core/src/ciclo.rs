//! Ciclo de vida de uma obra: tela principal → Arquivo → Lixeira.
use chrono::{DateTime, Duration};

pub const DIAS_NA_LISTA: i64 = 2;
pub const DIAS_NO_ARQUIVO: i64 = 15;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Etapa {
    Obras,
    Arquivo,
    Lixeira,
}

/// `inicio` é a criação ou a última restauração. Data ilegível nunca empurra a obra para fora.
pub fn etapa(inicio: &str, agora: &str) -> Etapa {
    let (Ok(inicio), Ok(agora)) = (DateTime::parse_from_rfc3339(inicio), DateTime::parse_from_rfc3339(agora)) else {
        return Etapa::Obras;
    };
    let idade = agora - inicio;
    if idade >= Duration::days(DIAS_NA_LISTA + DIAS_NO_ARQUIVO) {
        Etapa::Lixeira
    } else if idade >= Duration::days(DIAS_NA_LISTA) {
        Etapa::Arquivo
    } else {
        Etapa::Obras
    }
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn passa_pelas_tres_etapas() {
        let c = "2026-01-01T10:00:00Z";
        assert_eq!(etapa(c, "2026-01-03T09:59:59Z"), Etapa::Obras);
        assert_eq!(etapa(c, "2026-01-03T10:00:00Z"), Etapa::Arquivo);
        assert_eq!(etapa(c, "2026-01-18T09:59:59Z"), Etapa::Arquivo);
        assert_eq!(etapa(c, "2026-01-18T10:00:00Z"), Etapa::Lixeira);
        assert_eq!(etapa("", "2026-01-18T10:00:00Z"), Etapa::Obras);
        assert_eq!(etapa("2027-01-01T00:00:00Z", c), Etapa::Obras);
    }
}
