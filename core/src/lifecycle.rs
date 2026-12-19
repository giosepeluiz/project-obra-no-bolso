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

/// Opções de "ir para o Arquivo depois de" em dias (`0` = nunca). Sem escolha vale `DIAS_NA_LISTA`.
pub const OPCOES_DIAS_ARQUIVO: [u32; 6] = [0, 1, 2, 7, 15, 30];

/// `inicio` é a criação ou a última restauração. Data ilegível nunca empurra a obra para fora.
pub fn etapa(inicio: &str, agora: &str) -> Etapa {
    etapa_com(inicio, agora, Some(DIAS_NA_LISTA), None)
}

/// Etapa com o prazo escolhido em Personalizar (`None` = nunca vai sozinha para o Arquivo)
/// e a data em que a pessoa arquivou à mão, se arquivou. A Lixeira vem `DIAS_NO_ARQUIVO`
/// dias depois de a obra entrar no Arquivo, seja sozinha, seja à mão.
pub fn etapa_com(inicio: &str, agora: &str, dias_na_lista: Option<i64>, arquivada_em: Option<&str>) -> Etapa {
    let Ok(agora) = DateTime::parse_from_rfc3339(agora) else {
        return Etapa::Obras;
    };
    let entrada_no_arquivo = match arquivada_em.map(DateTime::parse_from_rfc3339) {
        Some(Ok(a)) => a,
        _ => {
            let (Some(dias), Ok(inicio)) = (dias_na_lista, DateTime::parse_from_rfc3339(inicio)) else {
                return Etapa::Obras;
            };
            inicio + Duration::days(dias)
        }
    };
    if agora < entrada_no_arquivo {
        Etapa::Obras
    } else if agora - entrada_no_arquivo >= Duration::days(DIAS_NO_ARQUIVO) {
        Etapa::Lixeira
    } else {
        Etapa::Arquivo
    }
}

/// Converte a escolha guardada na configuração (`0` = nunca, ausente = padrão) no prazo em dias.
pub fn dias_na_lista(escolha: Option<u32>) -> Option<i64> {
    match escolha {
        None => Some(DIAS_NA_LISTA),
        Some(0) => None,
        Some(d) => Some(i64::from(d)),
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

    #[test]
    fn prazo_escolhido_nunca_e_arquivo_manual() {
        let c = "2026-01-01T10:00:00Z";
        // Nunca: fica na lista para sempre, nem vai para a Lixeira.
        assert_eq!(etapa_com(c, "2030-01-01T00:00:00Z", None, None), Etapa::Obras);
        // 7 dias.
        assert_eq!(etapa_com(c, "2026-01-08T09:59:59Z", Some(7), None), Etapa::Obras);
        assert_eq!(etapa_com(c, "2026-01-08T10:00:00Z", Some(7), None), Etapa::Arquivo);
        assert_eq!(etapa_com(c, "2026-01-23T10:00:00Z", Some(7), None), Etapa::Lixeira);
        // Arquivada à mão vale mesmo com "nunca", e a Lixeira conta a partir dali.
        let a = "2026-03-01T00:00:00Z";
        assert_eq!(etapa_com(c, "2026-03-02T00:00:00Z", None, Some(a)), Etapa::Arquivo);
        assert_eq!(etapa_com(c, "2026-03-16T00:00:00Z", None, Some(a)), Etapa::Lixeira);
        // Data ilegível nunca empurra para fora.
        assert_eq!(etapa_com("xx", "2030-01-01T00:00:00Z", Some(1), Some("yy")), Etapa::Obras);
        assert_eq!(dias_na_lista(None), Some(2));
        assert_eq!(dias_na_lista(Some(0)), None);
        assert_eq!(dias_na_lista(Some(30)), Some(30));
    }
}
