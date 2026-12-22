//! Nota escrita com formatação: aqui só se tira a formatação (exportações em texto).
//! O formato está descrito em `desktop/ui/src/data/richText.ts` e em `core/TextoRico.kt`.

/// Texto sem marcas; depois de um título fica uma linha em branco.
pub fn sem_formato(texto: &str) -> String {
    if !texto.contains('⟦') {
        return texto.to_string();
    }
    let linhas: Vec<(bool, String)> = texto.replace("\r\n", "\n").split('\n').map(linha_limpa).collect();
    let mut saida = String::new();
    for (i, (titulo, linha)) in linhas.iter().enumerate() {
        if i > 0 {
            saida.push('\n');
        }
        saida.push_str(linha);
        let segue_texto = linhas.get(i + 1).is_some_and(|(_, l)| !l.trim().is_empty());
        if *titulo && !linha.trim().is_empty() && segue_texto {
            saida.push('\n');
        }
    }
    saida
}

fn linha_limpa(linha: &str) -> (bool, String) {
    let (titulo, mut resto) = match (linha.strip_prefix("⟦T⟧"), linha.strip_prefix("⟦S⟧")) {
        (Some(r), _) => (true, r),
        (_, Some(r)) => (false, r),
        _ => (false, linha),
    };
    let mut limpa = String::new();
    while let Some(i) = resto.find('⟦') {
        limpa.push_str(&resto[..i]);
        resto = &resto[i + '⟦'.len_utf8()..];
        // "⟦códigos|": os códigos saem. Sem a barra não é marca nossa: sai só o colchete.
        if let Some(b) = resto.find(['|', '⟦', '⟧']).filter(|b| resto[*b..].starts_with('|')) {
            resto = &resto[b + 1..];
        }
    }
    limpa.push_str(resto);
    (titulo, limpa.replace('⟧', ""))
}

#[cfg(test)]
mod testes {
    use super::sem_formato;

    #[test]
    fn tira_a_formatacao_e_mantem_as_linhas() {
        assert_eq!(
            sem_formato("⟦T⟧Medidas\nBancada ⟦n;c:#B5594C|torta⟧ aqui\n\n- um\n1. dois"),
            "Medidas\n\nBancada torta aqui\n\n- um\n1. dois"
        );
        assert_eq!(sem_formato("antigo | normal"), "antigo | normal");
        assert_eq!(sem_formato("a ⟦n|cort"), "a cort");
        assert_eq!(sem_formato("⟦S⟧Ação\nx"), "Ação\nx");
        assert_eq!(sem_formato("⟦⟦n|a⟧⟧ | b"), "a | b");
    }
}
