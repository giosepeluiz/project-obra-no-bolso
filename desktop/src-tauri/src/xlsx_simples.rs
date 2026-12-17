//! Leitura e escrita simples de `.xlsx` (sem dependências além do `zip`):
//! - `ler_primeira_aba`: devolve as linhas de texto da primeira aba (importar base de equipamentos);
//! - `escrever`: monta pastas de trabalho de exemplo (base de equipamentos e planilha de retificações).

use std::io::{Cursor, Write};

use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipArchive, ZipWriter};

use crate::public_xlsx::{
    desescapar_xml, extrair_attr, extrair_tags_bloco, extrair_texto_t, indice_coluna_ref,
    ler_entrada_zip, parse_rels, parse_shared_strings, parse_workbook,
};

const MAX_LINHAS: usize = 60_000;
const MAX_COLUNAS: usize = 40;

/// Lê a primeira aba como matriz de textos (células vazias viram `""`).
pub fn ler_primeira_aba(bytes: &[u8]) -> Result<Vec<Vec<String>>, String> {
    let invalido = || "O arquivo Excel está inválido ou corrompido.".to_string();
    let mut zip = ZipArchive::new(Cursor::new(bytes)).map_err(|_| invalido())?;
    let mut acumulado = 0usize;
    let workbook = ler_entrada_zip(&mut zip, "xl/workbook.xml", &mut acumulado).ok_or_else(invalido)?;
    let rels = ler_entrada_zip(&mut zip, "xl/_rels/workbook.xml.rels", &mut acumulado)
        .map(|s| parse_rels(&s))
        .unwrap_or_default();
    let abas = parse_workbook(&workbook, &rels);
    let (_, caminho) = abas.first().ok_or_else(invalido)?;
    let compartilhadas = ler_entrada_zip(&mut zip, "xl/sharedStrings.xml", &mut acumulado)
        .map(|s| parse_shared_strings(&s))
        .unwrap_or_default();
    let xml = ler_entrada_zip(&mut zip, caminho, &mut acumulado).ok_or_else(invalido)?;

    let mut linhas: Vec<Vec<String>> = Vec::new();
    for linha in extrair_tags_bloco(&xml, "row") {
        if linhas.len() >= MAX_LINHAS {
            break;
        }
        let mut valores: Vec<String> = Vec::new();
        for celula in extrair_tags_bloco(linha, "c") {
            let cab_fim = celula.find('>').unwrap_or(celula.len());
            let cab = &celula[..=cab_fim.min(celula.len().saturating_sub(1))];
            let Some(coluna) = extrair_attr(cab, "r").and_then(|r| indice_coluna_ref(&r)) else { continue };
            if coluna >= MAX_COLUNAS {
                continue;
            }
            let tipo = extrair_attr(cab, "t").unwrap_or_default();
            let valor_v = extrair_tags_bloco(celula, "v")
                .first()
                .map(|v| desescapar_xml(v.trim_start_matches(|c| c != '>').trim_start_matches('>').trim_end_matches("</v>")))
                .unwrap_or_default();
            let texto = match tipo.as_str() {
                "s" => valor_v
                    .trim()
                    .parse::<usize>()
                    .ok()
                    .and_then(|i| compartilhadas.get(i))
                    .map(|e| e.texto.clone())
                    .unwrap_or_default(),
                "inlineStr" => extrair_texto_t(celula),
                _ => valor_v,
            };
            if valores.len() <= coluna {
                valores.resize(coluna + 1, String::new());
            }
            valores[coluna] = texto.trim().to_string();
        }
        linhas.push(valores);
    }
    Ok(linhas)
}

// ---------------------------------------------------------------- escrita

/// Estilos prontos do arquivo gerado.
#[derive(Clone, Copy, PartialEq, Eq)]
pub enum Estilo {
    Normal = 0,
    Cabecalho = 1,
    Titulo = 2,
    Borda = 3,
    Dia = 4,
}

pub struct Celula {
    pub texto: String,
    pub estilo: Estilo,
}

pub fn c(texto: impl Into<String>, estilo: Estilo) -> Celula {
    Celula { texto: texto.into(), estilo }
}

pub struct Aba {
    pub nome: String,
    pub linhas: Vec<Vec<Celula>>,
    pub larguras: Vec<f64>,
    /// Linhas congeladas no topo.
    pub congelar: u32,
    /// Imagem PNG (bytes) e célula inicial, p. ex. `A2`, com tamanho em pixels.
    pub imagem: Option<(Vec<u8>, u32, u32, u32, u32)>,
    pub ocultar_grade: bool,
}

fn esc(s: &str) -> String {
    s.chars()
        .filter(|c| !c.is_control() || matches!(c, '\n' | '\t'))
        .map(|c| match c {
            '&' => "&amp;".to_string(),
            '<' => "&lt;".to_string(),
            '>' => "&gt;".to_string(),
            '"' => "&quot;".to_string(),
            o => o.to_string(),
        })
        .collect()
}

fn letra_coluna(mut i: usize) -> String {
    let mut s = String::new();
    loop {
        s.insert(0, (b'A' + (i % 26) as u8) as char);
        if i < 26 {
            break;
        }
        i = i / 26 - 1;
    }
    s
}

fn nome_aba_valido(n: &str) -> String {
    let limpo: String = n.chars().filter(|c| !matches!(c, '[' | ']' | ':' | '*' | '?' | '/' | '\\')).take(31).collect();
    if limpo.trim().is_empty() { "Planilha".into() } else { limpo }
}

const ESTILOS: &str = r#"<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="4">
<font><sz val="11"/><name val="Calibri"/></font>
<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
<font><b/><sz val="16"/><color rgb="FF1F3A5F"/><name val="Calibri"/></font>
<font><b/><sz val="11"/><color rgb="FF1F3A5F"/><name val="Calibri"/></font>
</fonts>
<fills count="4">
<fill><patternFill patternType="none"/></fill>
<fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FF1F3A5F"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFE8EEF5"/><bgColor indexed="64"/></patternFill></fill>
</fills>
<borders count="2">
<border><left/><right/><top/><bottom/><diagonal/></border>
<border><left style="thin"><color rgb="FFB8C4D2"/></left><right style="thin"><color rgb="FFB8C4D2"/></right><top style="thin"><color rgb="FFB8C4D2"/></top><bottom style="thin"><color rgb="FFB8C4D2"/></bottom><diagonal/></border>
</borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="5">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
<xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment vertical="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
<xf numFmtId="0" fontId="3" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
</cellXfs>
<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
</styleSheet>"#;

fn xml_aba(a: &Aba, tem_desenho: bool) -> String {
    let mut x = String::from(
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">",
    );
    x.push_str("<sheetViews><sheetView workbookViewId=\"0\"");
    if a.ocultar_grade {
        x.push_str(" showGridLines=\"0\"");
    }
    x.push('>');
    if a.congelar > 0 {
        x.push_str(&format!(
            "<pane ySplit=\"{n}\" topLeftCell=\"A{m}\" activePane=\"bottomLeft\" state=\"frozen\"/>",
            n = a.congelar,
            m = a.congelar + 1
        ));
    }
    x.push_str("</sheetView></sheetViews><sheetFormatPr defaultRowHeight=\"15\"/>");
    if !a.larguras.is_empty() {
        x.push_str("<cols>");
        for (i, w) in a.larguras.iter().enumerate() {
            x.push_str(&format!("<col min=\"{n}\" max=\"{n}\" width=\"{w}\" customWidth=\"1\"/>", n = i + 1));
        }
        x.push_str("</cols>");
    }
    x.push_str("<sheetData>");
    for (r, linha) in a.linhas.iter().enumerate() {
        let alta = linha.iter().any(|c| c.estilo == Estilo::Titulo);
        x.push_str(&format!("<row r=\"{}\"{}>", r + 1, if alta { " ht=\"34\" customHeight=\"1\"" } else { "" }));
        for (col, cel) in linha.iter().enumerate() {
            let ref_ = format!("{}{}", letra_coluna(col), r + 1);
            let est = cel.estilo as u8;
            if cel.texto.is_empty() {
                if est != 0 {
                    x.push_str(&format!("<c r=\"{ref_}\" s=\"{est}\"/>"));
                }
            } else {
                x.push_str(&format!(
                    "<c r=\"{ref_}\" s=\"{est}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">{}</t></is></c>",
                    esc(&cel.texto)
                ));
            }
        }
        x.push_str("</row>");
    }
    x.push_str("</sheetData>");
    if tem_desenho {
        x.push_str("<drawing r:id=\"rId1\"/>");
    }
    x.push_str("</worksheet>");
    x
}

fn xml_desenho(col: u32, lin: u32, w: u32, h: u32) -> String {
    let emu = |px: u32| px as u64 * 9525;
    format!(
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<xdr:wsDr xmlns:xdr=\"http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><xdr:oneCellAnchor><xdr:from><xdr:col>{col}</xdr:col><xdr:colOff>38100</xdr:colOff><xdr:row>{lin}</xdr:row><xdr:rowOff>38100</xdr:rowOff></xdr:from><xdr:ext cx=\"{cx}\" cy=\"{cy}\"/><xdr:pic><xdr:nvPicPr><xdr:cNvPr id=\"2\" name=\"Logo\" descr=\"Obra no Bolso\"/><xdr:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></xdr:cNvPicPr></xdr:nvPicPr><xdr:blipFill><a:blip xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" r:embed=\"rId1\"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill><xdr:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"{cx}\" cy=\"{cy}\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></xdr:spPr></xdr:pic><xdr:clientData/></xdr:oneCellAnchor></xdr:wsDr>",
        cx = emu(w),
        cy = emu(h)
    )
}

/// Monta o `.xlsx` em memória.
pub fn escrever(abas: &[Aba]) -> Result<Vec<u8>, String> {
    let erro = |e: &dyn std::fmt::Display| format!("Não foi possível montar o arquivo Excel: {e}");
    let mut zip = ZipWriter::new(Cursor::new(Vec::new()));
    let opt = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);
    let mut put = |nome: &str, dados: &[u8]| -> Result<(), String> {
        zip.start_file(nome, opt).map_err(|e| erro(&e))?;
        zip.write_all(dados).map_err(|e| erro(&e))
    };

    let mut tipos = String::from(
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"png\" ContentType=\"image/png\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>",
    );
    let mut wb = String::from(
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>",
    );
    let mut wb_rels = String::from(
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">",
    );
    let mut desenhos = 0usize;
    let mut arquivos: Vec<(String, Vec<u8>)> = Vec::new();
    for (i, a) in abas.iter().enumerate() {
        let n = i + 1;
        tipos.push_str(&format!("<Override PartName=\"/xl/worksheets/sheet{n}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"));
        wb.push_str(&format!("<sheet name=\"{}\" sheetId=\"{n}\" r:id=\"rId{n}\"/>", esc(&nome_aba_valido(&a.nome))));
        wb_rels.push_str(&format!("<Relationship Id=\"rId{n}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet{n}.xml\"/>"));
        let tem = a.imagem.is_some();
        arquivos.push((format!("xl/worksheets/sheet{n}.xml"), xml_aba(a, tem).into_bytes()));
        if let Some((png, col, lin, w, h)) = &a.imagem {
            desenhos += 1;
            let d = desenhos;
            tipos.push_str(&format!("<Override PartName=\"/xl/drawings/drawing{d}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.drawing+xml\"/>"));
            arquivos.push((
                format!("xl/worksheets/_rels/sheet{n}.xml.rels"),
                format!("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing\" Target=\"../drawings/drawing{d}.xml\"/></Relationships>").into_bytes(),
            ));
            arquivos.push((format!("xl/drawings/drawing{d}.xml"), xml_desenho(*col, *lin, *w, *h).into_bytes()));
            arquivos.push((
                format!("xl/drawings/_rels/drawing{d}.xml.rels"),
                format!("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/image{d}.png\"/></Relationships>").into_bytes(),
            ));
            arquivos.push((format!("xl/media/image{d}.png"), png.clone()));
        }
    }
    let total = abas.len();
    wb_rels.push_str(&format!("<Relationship Id=\"rId{}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>", total + 1));
    wb.push_str("</sheets></workbook>");
    tipos.push_str("</Types>");

    put("[Content_Types].xml", tipos.as_bytes())?;
    put(
        "_rels/.rels",
        b"<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>",
    )?;
    put("xl/workbook.xml", wb.as_bytes())?;
    put("xl/_rels/workbook.xml.rels", wb_rels.as_bytes())?;
    put("xl/styles.xml", ESTILOS.as_bytes())?;
    for (nome, dados) in arquivos {
        put(&nome, &dados)?;
    }
    let cursor = zip.finish().map_err(|e| erro(&e))?;
    Ok(cursor.into_inner())
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn escreve_e_le_de_volta() {
        let aba = Aba {
            nome: "Teste".into(),
            linhas: vec![
                vec![c("Marca", Estilo::Cabecalho), c("Modelo", Estilo::Cabecalho)],
                vec![c("Bosch & Cia", Estilo::Borda), c("<PXE>", Estilo::Borda)],
                vec![c("", Estilo::Borda), c("só modelo", Estilo::Borda)],
            ],
            larguras: vec![14.0, 20.0],
            congelar: 1,
            imagem: None,
            ocultar_grade: false,
        };
        let bytes = escrever(&[aba]).unwrap();
        let linhas = ler_primeira_aba(&bytes).unwrap();
        assert_eq!(linhas[0], vec!["Marca", "Modelo"]);
        assert_eq!(linhas[1], vec!["Bosch & Cia", "<PXE>"]);
        assert_eq!(linhas[2], vec!["", "só modelo"]);
    }

    #[test]
    fn arquivo_invalido_e_recusado() {
        assert!(ler_primeira_aba(b"isto nao e um xlsx").is_err());
        assert!(ler_primeira_aba(&[]).is_err());
    }
}
