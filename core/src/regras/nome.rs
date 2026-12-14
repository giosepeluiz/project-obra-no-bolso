//! Nome automático da retificação: "FO 123 – CLIENTE / DONO DA OBRA", em maiúsculas.

pub const MAX_FO: usize = 5;

/// Só os algarismos do número da folha de obra, até 5.
pub fn limpar_fo(fo: &str) -> String {
    fo.chars().filter(char::is_ascii_digit).take(MAX_FO).collect()
}

/// Partes vazias ficam de fora; sem nenhuma, devolve vazio.
pub fn nome_automatico(fo: &str, cliente: &str, dono: &str) -> String {
    let fo = fo.trim();
    // Obras antigas guardaram "FO 1280"; o prefixo não pode repetir.
    let numero = if fo.to_uppercase().starts_with("FO") { fo[2..].trim() } else { fo };
    let pessoas = [cliente.trim(), dono.trim()]
        .into_iter()
        .filter(|p| !p.is_empty())
        .collect::<Vec<_>>()
        .join(" / ");
    let mut partes = Vec::new();
    if !numero.is_empty() {
        partes.push(format!("FO {numero}"));
    }
    if !pessoas.is_empty() {
        partes.push(pessoas);
    }
    partes.join(" – ").to_uppercase()
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn monta_o_nome() {
        assert_eq!(nome_automatico("123", "João Sá", "Ana"), "FO 123 – JOÃO SÁ / ANA");
        assert_eq!(nome_automatico("", "cliente", ""), "CLIENTE");
        assert_eq!(nome_automatico("", "", "dono"), "DONO");
        assert_eq!(nome_automatico("7", " ", " "), "FO 7");
        assert_eq!(nome_automatico("FO 1280", "Marta", ""), "FO 1280 – MARTA");
        assert_eq!(nome_automatico("", "", ""), "");
    }

    #[test]
    fn fo_so_algarismos_ate_cinco() {
        assert_eq!(limpar_fo("ab12-345 67"), "12345");
    }

    #[test]
    fn catalogo_de_materiais_igual_no_pc_e_no_android() {
        let pc = include_str!("../../../desktop/ui/src/dados/materiais.json");
        let android = include_str!("../../../android/app/src/main/res/raw/materiais.json");
        assert_eq!(pc, android);
        assert!(serde_json::from_str::<std::collections::BTreeMap<String, Vec<String>>>(pc).is_ok());
    }
}
