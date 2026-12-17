//! Nome automático da retificação: "FO 123 – CLIENTE / DONO DA OBRA", em maiúsculas.

pub const MAX_FO: usize = 5;
pub const MAX_ROTULO_FO: usize = 16;

/// Só os algarismos do número da folha de obra, até 5.
pub fn limpar_fo(fo: &str) -> String {
    fo.chars().filter(char::is_ascii_digit).take(MAX_FO).collect()
}

/// Código livre da obra (letras, algarismos, `.`, `-`, `/`, `_`), até 12 caracteres. Os algarismos
/// continuam valendo para o padrão "FO"; quem muda o rótulo pode usar outros formatos.
pub const MAX_CODIGO_OBRA: usize = 12;

pub fn limpar_codigo_obra(codigo: &str) -> String {
    codigo
        .chars()
        .filter(|c| c.is_alphanumeric() || matches!(c, '.' | '-' | '/' | '_'))
        .take(MAX_CODIGO_OBRA)
        .collect()
}

/// Higieniza o identificador do código da obra (padrão "FO"; pode ser vazio).
pub fn limpar_rotulo_fo(rotulo: &str) -> String {
    rotulo
        .trim()
        .chars()
        .filter(|c| !c.is_control())
        .take(MAX_ROTULO_FO)
        .collect::<String>()
        .trim()
        .to_string()
}

/// Remove prefixo "FO" ou o próprio rótulo se já vier repetido no código.
pub fn formatar_codigo_obra(fo: &str, rotulo: &str) -> String {
    let bruto = fo.trim();
    if bruto.is_empty() {
        return String::new();
    }
    let rot = limpar_rotulo_fo(rotulo);
    let bruto_upper = bruto.to_uppercase();
    let sem_prefixo = if !rot.is_empty() && bruto_upper.starts_with(&rot.to_uppercase()) {
        bruto[rot.len()..].trim()
    } else if bruto_upper.starts_with("FO") {
        bruto[2..].trim()
    } else {
        bruto
    };
    if sem_prefixo.is_empty() {
        return String::new();
    }
    if rot.is_empty() {
        sem_prefixo.to_string()
    } else {
        format!("{rot} {sem_prefixo}")
    }
}

/// Partes vazias ficam de fora; sem nenhuma, devolve vazio. Respeita o rótulo escolhido (vazio omite prefixo).
pub fn nome_automatico_com_rotulo(fo: &str, cliente: &str, dono: &str, rotulo: &str) -> String {
    let codigo = formatar_codigo_obra(fo, rotulo);
    let pessoas = [cliente.trim(), dono.trim()]
        .into_iter()
        .filter(|p| !p.is_empty())
        .collect::<Vec<_>>()
        .join(" / ");
    let mut partes = Vec::new();
    if !codigo.is_empty() {
        partes.push(codigo);
    }
    if !pessoas.is_empty() {
        partes.push(pessoas);
    }
    partes.join(" – ").to_uppercase()
}

/// Mantém assinatura clássica usando "FO" como prefixo padrão.
pub fn nome_automatico(fo: &str, cliente: &str, dono: &str) -> String {
    nome_automatico_com_rotulo(fo, cliente, dono, "FO")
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
    fn monta_nome_com_rotulo_personalizado_ou_vazio() {
        assert_eq!(nome_automatico_com_rotulo("42", "João Sá", "", "OS"), "OS 42 – JOÃO SÁ");
        assert_eq!(nome_automatico_com_rotulo("OS 42", "João Sá", "", "OS"), "OS 42 – JOÃO SÁ");
        assert_eq!(nome_automatico_com_rotulo("42", "João Sá", "", ""), "42 – JOÃO SÁ");
        assert_eq!(nome_automatico_com_rotulo("FO 42", "João Sá", "", ""), "42 – JOÃO SÁ");
        assert_eq!(nome_automatico_com_rotulo("", "João Sá", "", ""), "JOÃO SÁ");
        assert_eq!(formatar_codigo_obra("123", ""), "123");
    }

    #[test]
    fn codigo_livre_aceita_letras_e_limita_tamanho() {
        assert_eq!(limpar_codigo_obra("OS-12/b <x>"), "OS-12/bx");
        assert_eq!(limpar_codigo_obra("1234567890123456"), "123456789012");
        assert_eq!(limpar_codigo_obra("12345"), "12345");
    }

    #[test]
    fn fo_so_algarismos_ate_cinco() {
        assert_eq!(limpar_fo("ab12-345 67"), "12345");
    }

    #[test]
    fn catalogo_de_materiais_igual_no_pc_e_no_android() {
        let pc = include_str!("../../../desktop/ui/src/data/materials.json");
        let android = include_str!("../../../android/app/src/main/res/raw/materials.json");
        assert_eq!(pc, android);
        assert!(serde_json::from_str::<std::collections::BTreeMap<String, Vec<String>>>(pc).is_ok());
    }
}
