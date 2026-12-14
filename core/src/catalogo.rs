//! Catálogo de equipamentos: leitura da lista fornecida, sugestões e reconhecimento
//! do modelo num texto lido de foto. A lista vem hoje de um arquivo; uma API futura só
//! precisa entregar o mesmo formato. Espelhado em `Catalogo.kt` no Android.

use serde::{Deserialize, Serialize};

pub const MAX_BYTES: usize = 5 * 1024 * 1024;
const MAX_ITENS: usize = 50_000;
const MAX_CAMPO: usize = 120;
/// Marcas reconhecidas mesmo com o catálogo vazio.
const MARCAS: [&str; 16] = [
    "Bosch", "Siemens", "Neff", "Balay", "Teka", "Franke", "Blanco", "Smeg", "AEG", "Electrolux",
    "Whirlpool", "Miele", "Samsung", "Elica", "Faber", "Grohe",
];

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct ItemCatalogo {
    pub marca: String,
    pub modelo: String,
}

impl ItemCatalogo {
    pub fn nome(&self) -> String {
        format!("{} {}", self.marca, self.modelo).trim().to_string()
    }
}

/// Aceita JSON (`[{"marca","modelo"}]`) ou CSV `marca;modelo` (ou só o modelo por linha).
pub fn ler(texto: &str) -> Result<Vec<ItemCatalogo>, String> {
    if texto.len() > MAX_BYTES {
        return Err("A lista é grande demais (máximo 5 MB).".into());
    }
    let texto = texto.trim_start_matches('\u{feff}').trim();
    let mut itens: Vec<ItemCatalogo> = if texto.starts_with('[') {
        serde_json::from_str(texto).map_err(|_| "O JSON da lista está mal formado.".to_string())?
    } else {
        texto.lines().filter_map(linha_csv).collect()
    };
    for item in &mut itens {
        item.marca = item.marca.trim().chars().take(MAX_CAMPO).collect();
        item.modelo = item.modelo.trim().chars().take(MAX_CAMPO).collect();
    }
    itens.retain(|i| !i.modelo.is_empty());
    itens.truncate(MAX_ITENS);
    if itens.is_empty() {
        return Err("Nenhum equipamento encontrado. Use uma linha por equipamento: marca;modelo.".into());
    }
    Ok(itens)
}

fn linha_csv(linha: &str) -> Option<ItemCatalogo> {
    let separador = if linha.contains(';') { ';' } else { ',' };
    let mut partes = linha.split(separador).map(|p| p.trim().trim_matches('"'));
    let primeiro = partes.next()?;
    let (marca, modelo) = match partes.next() {
        Some(segundo) => (primeiro, segundo),
        None => ("", primeiro),
    };
    // Linha de cabeçalho.
    if modelo.eq_ignore_ascii_case("modelo") || modelo.is_empty() {
        return None;
    }
    Some(ItemCatalogo { marca: marca.into(), modelo: modelo.into() })
}

fn so_letras_e_numeros(s: &str) -> String {
    s.chars().filter(|c| c.is_alphanumeric()).flat_map(char::to_uppercase).collect()
}

/// O OCR troca O por 0 e I ou L por 1; na comparação com o catálogo contam como iguais.
fn sem_confusoes(s: &str) -> String {
    so_letras_e_numeros(s)
        .chars()
        .map(|c| match c {
            'O' => '0',
            'I' | 'L' => '1',
            outro => outro,
        })
        .collect()
}

/// Itens cujo nome contém todas as palavras digitadas.
pub fn sugerir(lista: &[ItemCatalogo], consulta: &str, limite: usize) -> Vec<ItemCatalogo> {
    let palavras: Vec<String> =
        consulta.split_whitespace().map(so_letras_e_numeros).filter(|p| !p.is_empty()).collect();
    if palavras.is_empty() {
        return Vec::new();
    }
    lista
        .iter()
        .filter(|i| {
            let nome = so_letras_e_numeros(&i.nome());
            palavras.iter().all(|p| nome.contains(p.as_str()))
        })
        .take(limite)
        .cloned()
        .collect()
}

/// Um código de modelo mistura letras e números e não é uma medida elétrica.
fn parece_modelo(t: &str) -> bool {
    let limpo = so_letras_e_numeros(t);
    let unidade = ["V", "HZ", "W", "KW", "A", "MM", "CM", "KG"].iter().any(|u| {
        limpo.strip_suffix(u).is_some_and(|n| !n.is_empty() && n.chars().all(|c| c.is_ascii_digit()))
    });
    (5..=20).contains(&limpo.chars().count())
        && limpo.chars().any(|c| c.is_ascii_digit())
        && limpo.chars().any(char::is_alphabetic)
        && !unidade
}

/// Tenta dizer qual é o equipamento a partir do texto lido. Primeiro pelo catálogo; sem
/// correspondência, pela marca e por um código de modelo. Sem código, não adivinha.
pub fn reconhecer(lista: &[ItemCatalogo], texto: &str) -> Option<ItemCatalogo> {
    let tudo = sem_confusoes(texto);
    let no_catalogo = lista
        .iter()
        .map(|i| (sem_confusoes(&i.modelo), i))
        .filter(|(m, _)| m.len() >= 4 && tudo.contains(m.as_str()))
        .max_by_key(|(m, _)| m.len());
    if let Some((_, item)) = no_catalogo {
        return Some(item.clone());
    }

    let palavras: Vec<&str> = texto
        .split_whitespace()
        .map(|p| p.trim_matches(|c: char| !c.is_alphanumeric()))
        .filter(|p| !p.is_empty())
        .collect();
    // O que vem depois de "E-Nr", "Modelo" ou "Ref" na placa tem prioridade.
    let rotulado = palavras.windows(2).find_map(|par| {
        let rotulo = so_letras_e_numeros(par[0]);
        (["ENR", "MOD", "MODEL", "MODELO", "REF", "TYPE"].contains(&rotulo.as_str()) && parece_modelo(par[1]))
            .then(|| par[1])
    });
    let modelo = rotulado.or_else(|| palavras.iter().copied().find(|p| parece_modelo(p)))?;
    let marca = lista
        .iter()
        .map(|i| i.marca.as_str())
        .filter(|m| !m.is_empty())
        .chain(MARCAS)
        .find(|m| palavras.iter().any(|p| p.eq_ignore_ascii_case(m)))
        .unwrap_or("");
    Some(ItemCatalogo { marca: marca.into(), modelo: modelo.into() })
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn le_csv_e_json_e_recusa_lixo() {
        let csv = ler("\u{feff}marca;modelo\nBosch;PXE651FC1E\n\"Teka\";\"IZ 6320\"\nSO-MODELO-9\n;\n").unwrap();
        assert_eq!(csv.len(), 3);
        assert_eq!(csv[2].marca, "");
        assert_eq!(ler(r#"[{"marca":"Bosch","modelo":"X1234","extra":1}]"#).unwrap()[0].nome(), "Bosch X1234");
        assert!(ler("[{").is_err());
        assert!(ler("\n\n").is_err());
    }

    #[test]
    fn sugere_e_reconhece() {
        let lista = ler("Bosch;PXE651FC1E\nBosch;PXE651\nTeka;IZ 6320").unwrap();
        assert_eq!(sugerir(&lista, "bosch 651", 8).len(), 2);
        assert!(sugerir(&lista, "  ", 8).is_empty());
        assert_eq!(reconhecer(&lista, "E-Nr PXE651FC1E/01 230V").unwrap().modelo, "PXE651FC1E");
        assert_eq!(reconhecer(&lista, "placa iz-6320 teka").unwrap().modelo, "IZ 6320");
        assert_eq!(reconhecer(&lista, "E-Nr PXE651 FCI E/OI").unwrap().modelo, "PXE651FC1E");
        let fora = reconhecer(&lista, "SIEMENS 220-240V 50/60Hz 7400W E-Nr: EH875FFB1E FD 9912").unwrap();
        assert_eq!((fora.marca.as_str(), fora.modelo.as_str()), ("Siemens", "EH875FFB1E"));
        assert!(reconhecer(&lista, "Feito na Alemanha 230V 2024").is_none());
    }
}
