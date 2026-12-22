//! Que pasta é de que apartamento. A pessoa pode já ter as pastas com outro jeito de escrever
//! ("1 ESQUERDO", "APTO 1-ESQ", "BLOCO A/1º Esq."): comparam-se bloco, andar e lado, não o texto.
//! Na dúvida não se adivinha: cria-se uma pasta nova, em maiúsculas.
use std::collections::HashSet;

/// Pasta de um apartamento, a partir da pasta do prédio.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PastaApartamento {
    pub caminho: Vec<String>,
    pub existia: bool,
}

const LADOS: [&str; 3] = ["FRT", "ESQ", "DTO"];

fn lado(p: &str) -> Option<&'static str> {
    match p {
        "ESQ" | "ESQUERDO" | "ESQUERDA" => Some("ESQ"),
        "DTO" | "DIR" | "DRT" | "DIREITO" | "DIREITA" => Some("DTO"),
        "FRT" | "FT" | "FTE" | "FRENTE" => Some("FRT"),
        _ => None,
    }
}

fn numero(p: &str) -> bool {
    p.starts_with(|c: char| c.is_ascii_digit())
}
fn letra(p: &str) -> bool {
    p.len() == 1 && p.as_bytes()[0].is_ascii_alphabetic()
}

/// "Apto 1.º Esquerdo" → ["1", "ESQ"]; "BLOCO A 2B" → ["B:A", "2", "B"]; "R/C DTO" → ["RC", "DTO"].
fn partes(nome: &str) -> Vec<String> {
    let mut soltas: Vec<String> = Vec::new();
    let mut atual = String::new();
    let mut negativo = false;
    let mut anterior = ' ';
    for c in nome.chars().flat_map(char::to_uppercase).chain([' ']) {
        let c = match c {
            'Á' | 'À' | 'Â' | 'Ã' | 'Ä' => 'A',
            'É' | 'È' | 'Ê' | 'Ë' => 'E',
            'Í' | 'Ì' | 'Î' | 'Ï' => 'I',
            'Ó' | 'Ò' | 'Ô' | 'Õ' | 'Ö' => 'O',
            'Ú' | 'Ù' | 'Û' | 'Ü' => 'U',
            'Ç' => 'C',
            o => o,
        };
        // "1ESQ" são duas partes: muda de número para letra (ou o contrário).
        let quebra = !c.is_ascii_alphanumeric() || atual.chars().last().is_some_and(|u| u.is_ascii_digit() != c.is_ascii_digit());
        if quebra && !atual.is_empty() {
            let p = std::mem::take(&mut atual);
            if numero(&p) {
                let n = p.trim_start_matches('0');
                // Andar 0 é o rés do chão; -1 é a cave.
                soltas.push(match (negativo, n) {
                    (_, "") => "RC".into(),
                    (true, "1") => "CV".into(),
                    (true, n) => format!("CV{n}"),
                    (false, n) => n.into(),
                });
            } else {
                soltas.push(p);
            }
            negativo = false;
        }
        if c.is_ascii_alphanumeric() {
            if atual.is_empty() && c.is_ascii_digit() && anterior == '-' && soltas.is_empty() {
                negativo = true;
            }
            atual.push(c);
        }
        anterior = c;
    }

    let mut saida: Vec<String> = Vec::new();
    let mut i = 0;
    while i < soltas.len() {
        let p = soltas[i].as_str();
        let seguinte = soltas.get(i + 1).map(String::as_str);
        match p {
            "BLOCO" | "BL" | "BLOC" | "BLOQUE" | "BLOCK" if seguinte.is_some_and(|s| letra(s) || numero(s)) => {
                saida.push(format!("B:{}", soltas[i + 1]));
                i += 1;
            }
            "R" if seguinte == Some("C") => {
                saida.push("RC".into());
                i += 1;
            }
            "RES" if seguinte == Some("DO") && soltas.get(i + 2).is_some_and(|s| s == "CHAO") => {
                saida.push("RC".into());
                i += 2;
            }
            "TERREO" => saida.push("RC".into()),
            "CAVE" => saida.push("CV".into()),
            // "1o ESQ", com a letra "o" no lugar do "º".
            "O" if saida.last().is_some_and(|u| numero(u)) && seguinte.is_some_and(|s| lado(s).is_some()) => {}
            "APTO" | "APTOS" | "APT" | "AP" | "APARTAMENTO" | "APARTAMENTOS" | "FRACAO" | "FRACOES" | "ANDAR" | "ANDARES" | "PISO" | "PISOS" | "N" => {}
            _ => match (lado(p), saida.last_mut()) {
                // "Direito-Frente" e "Frente Direito" são o mesmo lado.
                (Some(l), Some(u)) if u != l && LADOS.contains(&u.as_str()) => {
                    *u = if l == "FRT" { format!("FRT-{u}") } else { format!("{u}-{l}") };
                }
                (Some(l), _) => saida.push(l.into()),
                (None, _) => saida.push(p.into()),
            },
        }
        i += 1;
    }
    saida
}

/// Pasta que só agrupa apartamentos ("BLOCO A", "1º ANDAR", "APARTAMENTOS"): vale a pena olhar dentro.
pub fn agrupa_apartamentos(nome: &str) -> bool {
    partes(nome).iter().all(|p| p.starts_with("B:") || p == "RC" || p.starts_with("CV") || numero(p))
}

/// Chave de uma pasta, com o que as pastas de fora dizem (bloco, andar).
fn chave_da_pasta(caminho: &[String]) -> Vec<String> {
    caminho.iter().fold(Vec::new(), |fora, nome| {
        let dentro = partes(nome);
        if dentro.starts_with(&fora) {
            return dentro;
        }
        // "BLOCO A/1º ANDAR/1º ESQ": o andar repetido conta uma vez.
        let repetidas = (0..fora.len()).find(|&i| dentro.starts_with(&fora[i..])).map_or(0, |i| fora.len() - i);
        fora.into_iter().chain(dentro.into_iter().skip(repetidas)).collect()
    })
}

/// "1D" só é "1º DTO" quando nenhum nome usa outra letra (1A, 1B…).
fn letra_por_lado(chave: &[String]) -> Vec<String> {
    let n = chave.len();
    chave
        .iter()
        .enumerate()
        .map(|(i, p)| match p.as_str() {
            _ if i == 0 || i + 1 != n => p.clone(),
            "E" => "ESQ".into(),
            "D" => "DTO".into(),
            "F" => "FRT".into(),
            _ => p.clone(),
        })
        .collect()
}

/// Nome da pasta nova: "BLOCO A 1º ESQ", "RC DTO", "2A", "101".
fn nome_novo(nome: &str, chave: &[String]) -> String {
    let eh_lado = |p: &String| LADOS.contains(&p.split('-').next().unwrap_or(""));
    let conhecido = |p: &String| p.starts_with("B:") || p == "RC" || p.starts_with("CV") || numero(p) || letra(p) || eh_lado(p);
    if chave.is_empty() || !chave.iter().all(conhecido) {
        let limpo: String = nome.to_uppercase().chars().map(|c| if c.is_control() || "\\/:*?\"<>|".contains(c) { '-' } else { c }).collect();
        let limpo = limpo.split_whitespace().collect::<Vec<_>>().join(" ");
        let limpo = limpo.trim_matches(|c| c == '.' || c == ' ');
        return if limpo.is_empty() { "APARTAMENTO".into() } else { limpo.into() };
    }
    let mut s = String::new();
    for (i, p) in chave.iter().enumerate() {
        let colado = letra(p) && i > 0 && numero(&chave[i - 1]);
        if !s.is_empty() && !colado {
            s.push(' ');
        }
        match p.strip_prefix("B:") {
            Some(b) => s.push_str(&format!("BLOCO {b}")),
            None => s.push_str(p),
        }
        let ordinal = chave.get(i + 1).map_or(nome.contains(['º', '°']), eh_lado);
        if numero(p) && ordinal {
            s.push('º');
        }
    }
    s
}

/// Pasta de cada apartamento, na ordem de `nomes`. `pastas` são as que já existem (caminho a partir da
/// pasta do prédio). Nunca dá a mesma pasta a dois apartamentos.
pub fn pastas_dos_apartamentos(nomes: &[String], pastas: &[Vec<String>]) -> Vec<PastaApartamento> {
    let aptos: Vec<Vec<String>> = nomes.iter().map(|n| partes(n)).collect();
    let chaves: Vec<Vec<String>> = pastas.iter().map(|p| chave_da_pasta(p)).collect();
    let mut escolha: Vec<Option<usize>> = vec![None; nomes.len()];
    let mut usadas: HashSet<usize> = HashSet::new();

    let por_chave = |escolha: &mut Vec<Option<usize>>, usadas: &mut HashSet<usize>, f: &dyn Fn(&[String]) -> Vec<String>| {
        for (a, apto) in aptos.iter().enumerate().filter(|(_, k)| !k.is_empty()) {
            if escolha[a].is_some() {
                continue;
            }
            let alvo = f(apto);
            let igual = |i: &usize| pastas[*i].last().is_some_and(|n| n.to_uppercase() == nomes[a].to_uppercase());
            escolha[a] = (0..pastas.len())
                .filter(|i| !usadas.contains(i) && f(&chaves[*i]) == alvo)
                .min_by_key(|i| (!igual(i), pastas[*i].len(), pastas[*i].clone()));
            usadas.extend(escolha[a]);
        }
    };
    por_chave(&mut escolha, &mut usadas, &|k| k.to_vec());
    let finais = || aptos.iter().chain(&chaves).filter(|k| k.len() > 1).filter_map(|k| k.last());
    let usa_lados = finais().any(|p| LADOS.contains(&p.split('-').next().unwrap_or("")));
    if usa_lados && finais().filter(|p| letra(p)).all(|p| matches!(p.as_str(), "E" | "D" | "F")) {
        por_chave(&mut escolha, &mut usadas, &letra_por_lado);
    }
    // "1º ESQ - SILVA": o nome do apartamento e mais palavras, só quando não há outra possibilidade.
    let com_sobra = |a: usize, i: usize| {
        let (apto, pasta) = (&aptos[a], &chaves[i]);
        !apto.is_empty() && pasta.len() > apto.len() && pasta.starts_with(apto) && pasta[apto.len()..].iter().all(|p| p.len() > 1 && !numero(p) && lado(p).is_none() && !p.starts_with("B:"))
            && !LADOS.contains(&pasta[apto.len()].split('-').next().unwrap_or(""))
    };
    for a in 0..nomes.len() {
        if escolha[a].is_none() {
            let mut livres = (0..pastas.len()).filter(|&i| !usadas.contains(&i) && com_sobra(a, i));
            if let (Some(i), None) = (livres.next(), livres.next()) {
                if (0..nomes.len()).filter(|&b| com_sobra(b, i)).count() == 1 {
                    escolha[a] = Some(i);
                    usadas.insert(i);
                }
            }
        }
    }

    // As que faltam: dentro da pasta do bloco (ou de "APARTAMENTOS"), se houver, sem repetir nomes.
    let mut ocupados: HashSet<String> = pastas.iter().map(|p| p.join("/").to_uppercase()).collect();
    (0..nomes.len())
        .map(|a| {
            if let Some(i) = escolha[a] {
                return PastaApartamento { caminho: pastas[i].clone(), existia: true };
            }
            let grupo = (0..pastas.len())
                .filter(|i| !usadas.contains(i) && chaves[*i].iter().all(|p| p.starts_with("B:")) && aptos[a].starts_with(&chaves[*i]) && chaves[*i].len() < aptos[a].len())
                .max_by_key(|i| (chaves[*i].len(), std::cmp::Reverse(pastas[*i].clone())));
            let fora = grupo.map_or(Vec::new(), |i| pastas[i].clone());
            let base = nome_novo(&nomes[a], &aptos[a][grupo.map_or(0, |i| chaves[i].len())..]);
            let caminho = (1..)
                .map(|n| {
                    let nome = if n == 1 { base.clone() } else { format!("{base} ({n})") };
                    fora.iter().cloned().chain([nome]).collect::<Vec<_>>()
                })
                .find(|c| ocupados.insert(c.join("/").to_uppercase()))
                .unwrap_or_default();
            PastaApartamento { caminho, existia: false }
        })
        .collect()
}

#[cfg(test)]
mod testes {
    use super::*;

    fn rodar(nomes: &[&str], pastas: &[&str]) -> Vec<String> {
        let nomes: Vec<String> = nomes.iter().map(|s| s.to_string()).collect();
        let pastas: Vec<Vec<String>> = pastas.iter().map(|p| p.split('/').map(String::from).collect()).collect();
        pastas_dos_apartamentos(&nomes, &pastas)
            .into_iter()
            .map(|p| format!("{}{}", if p.existia { "" } else { "+" }, p.caminho.join("/")))
            .collect()
    }

    #[test]
    fn reconhece_a_pasta_escrita_de_outro_jeito() {
        for (apto, pasta) in [
            ("1º ESQ", "1 ESQUERDO"), ("1º ESQ", "Apto 1.º Esq."), ("1º ESQ", "1ESQ"), ("1º ESQ", "01-ESQ"), ("1º ESQ", "1o esq"), ("1º ESQ", "1º ANDAR ESQUERDO"),
            ("R/C DTO", "RC DIREITO"), ("R/C DTO", "R-C DTO"), ("R/C DTO", "Rés do Chão Dto"), ("R/C DTO", "0 DTO"), ("CAVE ESQ", "-1 ESQ"),
            ("2A", "2º A"), ("2A", "2-A"), ("101", "Apartamento 101"), ("3º FRT-DTO", "3 Direito Frente"),
            ("BLOCO A 1º ESQ", "Bl. A - 1 Esq"), ("BLOCO A 1º ESQ", "BLOCO A/1 ESQ"), ("BLOCO A 1º ESQ", "BLOCO A/1º ANDAR/ESQ"), ("BLOCO A 1º ESQ", "BLOCO A/1º ANDAR/1º ESQ"),
            ("1º ESQ", "APARTAMENTOS/1 ESQ"), ("1º DTO", "1D"), ("1º ESQ", "1º ESQ - Família Silva"), ("LOJA", "Loja"),
        ] {
            assert_eq!(rodar(&[apto], &["OUTRA COISA", pasta]), [pasta], "{apto} x {pasta}");
        }
    }

    #[test]
    fn na_duvida_cria_em_vez_de_trocar() {
        // Pastas parecidas, mas de outro apartamento.
        for (apto, pasta, nova) in [
            ("1º ESQ", "11 ESQ", "+1º ESQ"), ("1º ESQ", "1 DTO", "+1º ESQ"), ("1º ESQ", "-1 ESQ", "+1º ESQ"), ("1º FRT", "1 FRT-ESQ", "+1º FRT"),
            ("BLOCO A 1º ESQ", "BLOCO B 1 ESQ", "+BLOCO A 1º ESQ"), ("BLOCO A 1º ESQ", "1 ESQ", "+BLOCO A 1º ESQ"), ("1º ESQ", "BLOCO A/1 ESQ", "+1º ESQ"),
            ("2A", "2B", "+2A"), ("1º", "1 ESQ", "+1º"), ("10", "101", "+10"), ("R/C esq", "FOTOS DE OBRA", "+RC ESQ"), ("Loja/2", "x", "+LOJA-2"), ("...", "x", "+APARTAMENTO"),
        ] {
            assert_eq!(rodar(&[apto], &[pasta]), [nova], "{apto} x {pasta}");
        }
        // Com letras A, B, C, D, o "1D" é a letra D e não o lado direito.
        assert_eq!(rodar(&["1º DTO", "1A"], &["1D", "1A"]), ["+1º DTO", "1A"]);
        // Duas pastas possíveis com nomes de cliente: não escolhe nenhuma.
        assert_eq!(rodar(&["1º ESQ"], &["1 ESQ SILVA", "1 ESQ COSTA"]), ["+1º ESQ"]);
    }

    #[test]
    fn cada_apartamento_fica_com_a_sua() {
        assert_eq!(rodar(&["1º ESQ", "1º DTO", "2º ESQ", "2º DTO"], &["2 DIREITO", "1 Esq", "1-DTO"]), ["1 Esq", "1-DTO", "+2º ESQ", "2 DIREITO"]);
        // A pasta com o nome igual vale mais; dois apartamentos nunca dividem uma pasta.
        assert_eq!(rodar(&["1º ESQ"], &["1 ESQ", "1º ESQ"]), ["1º ESQ"]);
        assert_eq!(rodar(&["1A", "1º A"], &["1-A"]), ["1-A", "+1A"]);
        assert_eq!(rodar(&["1A", "1 A"], &[]), ["+1A", "+1A (2)"]);
        // Nova pasta dentro do grupo que a pessoa já usa.
        assert_eq!(rodar(&["BLOCO A 1º ESQ", "BLOCO A 1º DTO"], &["BLOCO A", "BLOCO A/1 ESQ"]), ["BLOCO A/1 ESQ", "+BLOCO A/1º DTO"]);
        assert_eq!(rodar(&["1º ESQ"], &["Apartamentos"]), ["+Apartamentos/1º ESQ"]);
        assert!(agrupa_apartamentos("BLOCO A") && agrupa_apartamentos("1º ANDAR") && agrupa_apartamentos("Aptos") && !agrupa_apartamentos("FOTOS DE OBRA") && !agrupa_apartamentos("1 ESQ"));
    }
}
