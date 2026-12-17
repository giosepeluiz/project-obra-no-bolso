//! Leitor de arquivo `.xlsx` (somente leitura) para fallback de planilhas públicas
//! compartilhadas com "Qualquer pessoa com o link", compatível com `obra_core::spreadsheet`.

use std::collections::HashMap;
use std::io::{Cursor, Read};

use chrono::{Duration, NaiveDate};
use obra_core::spreadsheet::{
    selecionar_abas_atuais_e_futuras, AbaApi, AbaProps, CellDataApi, CellFormatApi, CorApi,
    ErroPlanilha, GridDataApi, MetadadosPlanilha, PlanilhaApiResp, RowDataApi,
    TextFormatApi, TextFormatRunApi,
};
use zip::ZipArchive;

const LIMITE_TOTAL_DESCOMPACTADO: usize = 50 * 1024 * 1024;
const LIMITE_ENTRADA_DESCOMPACTADA: usize = 20 * 1024 * 1024;

#[derive(Debug, Default, Clone)]
pub(crate) struct SharedStringEntrada {
    pub(crate) texto: String,
    pub(crate) runs: Vec<TextFormatRunApi>,
}

#[derive(Debug, Default, Clone)]
struct EstiloFonte {
    negrito: bool,
    vermelho: bool,
}

#[derive(Debug, Default, Clone)]
struct EstiloXf {
    font_id: usize,
    eh_data: bool,
}

pub(crate) fn ler_entrada_zip(
    archive: &mut ZipArchive<Cursor<&[u8]>>,
    caminho: &str,
    acumulado: &mut usize,
) -> Option<String> {
    let mut file = archive.by_name(caminho).ok()?;
    if file.size() as usize > LIMITE_ENTRADA_DESCOMPACTADA {
        return None;
    }
    let mut out = String::new();
    let mut buf = [0u8; 8192];
    let mut lido_arquivo = 0usize;
    let mut raw = Vec::new();
    while let Ok(n) = file.read(&mut buf) {
        if n == 0 {
            break;
        }
        lido_arquivo += n;
        *acumulado += n;
        if lido_arquivo > LIMITE_ENTRADA_DESCOMPACTADA || *acumulado > LIMITE_TOTAL_DESCOMPACTADO {
            return None;
        }
        raw.extend_from_slice(&buf[..n]);
    }
    out.push_str(&String::from_utf8_lossy(&raw));
    Some(out)
}

pub(crate) fn desescapar_xml(s: &str) -> String {
    if !s.contains('&') {
        return s.to_string();
    }
    let mut out = String::with_capacity(s.len());
    let mut i = 0;
    let bytes = s.as_bytes();
    while i < bytes.len() {
        if bytes[i] == b'&' {
            if let Some(rel) = s[i..].find(';') {
                let ent = &s[i + 1..i + rel];
                let ch_opt = match ent {
                    "amp" => Some('&'),
                    "lt" => Some('<'),
                    "gt" => Some('>'),
                    "quot" => Some('"'),
                    "apos" => Some('\''),
                    _ if ent.starts_with("#x") || ent.starts_with("#X") => {
                        u32::from_str_radix(&ent[2..], 16).ok().and_then(char::from_u32)
                    }
                    _ if ent.starts_with('#') => ent[1..].parse::<u32>().ok().and_then(char::from_u32),
                    _ => None,
                };
                if let Some(c) = ch_opt {
                    out.push(c);
                    i += rel + 1;
                    continue;
                }
            }
        }
        let ch = s[i..].chars().next().unwrap();
        out.push(ch);
        i += ch.len_utf8();
    }
    out
}

pub(crate) fn extrair_attr(tag: &str, nome: &str) -> Option<String> {
    let mut pos = 0;
    while let Some(rel) = tag[pos..].find(nome) {
        let idx = pos + rel;
        let antes_ok = idx == 0
            || tag.as_bytes()[idx - 1].is_ascii_whitespace()
            || tag.as_bytes()[idx - 1] == b':';
        let after = &tag[idx + nome.len()..];
        let trimmed = after.trim_start();
        if antes_ok && trimmed.starts_with('=') {
            let after_eq = trimmed[1..].trim_start();
            let q = after_eq.as_bytes().first().copied()?;
            if q == b'"' || q == b'\'' {
                let resto = &after_eq[1..];
                if let Some(fim) = resto.find(q as char) {
                    return Some(desescapar_xml(&resto[..fim]));
                }
            }
        }
        pos = idx + nome.len();
    }
    None
}

pub(crate) fn nome_tag(bruta: &str) -> &str {
    let sem_lt = bruta.trim_start_matches('<').trim_start_matches('/').trim();
    let base = sem_lt
        .split(|c: char| c.is_ascii_whitespace() || c == '/' || c == '>')
        .next()
        .unwrap_or("");
    base.split(':').next_back().unwrap_or(base)
}

fn rgb_eh_vermelho(rgb: &str) -> bool {
    let limpo = rgb.trim().trim_start_matches('#');
    let hex = if limpo.len() == 8 {
        &limpo[2..]
    } else if limpo.len() == 6 {
        limpo
    } else {
        return false;
    };
    let Ok(r) = u8::from_str_radix(&hex[0..2], 16) else { return false };
    let Ok(g) = u8::from_str_radix(&hex[2..4], 16) else { return false };
    let Ok(b) = u8::from_str_radix(&hex[4..6], 16) else { return false };
    r > 165 && g < 90 && b < 90
}

pub(crate) fn extrair_tags_bloco<'a>(xml: &'a str, tag_local: &str) -> Vec<&'a str> {
    let mut out = Vec::new();
    let mut cursor = 0usize;
    while let Some(rel) = xml[cursor..].find('<') {
        let ini = cursor + rel;
        let Some(fim_rel) = xml[ini..].find('>') else { break };
        let fim_ab = ini + fim_rel + 1;
        let cab = &xml[ini..fim_ab];
        if cab.starts_with("</") || cab.starts_with("<?") || cab.starts_with("<!") {
            cursor = fim_ab;
            continue;
        }
        if nome_tag(cab) == tag_local {
            if cab.ends_with("/>") {
                out.push(&xml[ini..fim_ab]);
                cursor = fim_ab;
                continue;
            }
            // Procura fechamento compatível </tag> ou </ns:tag>
            let mut busca = fim_ab;
            let mut prof = 1usize;
            while prof > 0 {
                let Some(next_lt_rel) = xml[busca..].find('<') else { break };
                let p = busca + next_lt_rel;
                let Some(next_gt_rel) = xml[p..].find('>') else { break };
                let f = p + next_gt_rel + 1;
                let tg = &xml[p..f];
                if nome_tag(tg) == tag_local {
                    if tg.starts_with("</") {
                        prof -= 1;
                        if prof == 0 {
                            out.push(&xml[ini..f]);
                            busca = f;
                            break;
                        }
                    } else if !tg.ends_with("/>") {
                        prof += 1;
                    }
                }
                busca = f;
            }
            cursor = busca;
        } else {
            cursor = fim_ab;
        }
    }
    out
}

pub(crate) fn extrair_texto_t(bloco: &str) -> String {
    let mut saida = String::new();
    let mut pos = 0;
    while let Some(rel) = bloco[pos..].find('<') {
        let ini = pos + rel;
        let Some(fim_rel) = bloco[ini..].find('>') else { break };
        let fim_ab = ini + fim_rel + 1;
        let cab = &bloco[ini..fim_ab];
        if !cab.starts_with("</") && !cab.ends_with("/>") && nome_tag(cab) == "t" {
            if let Some(close_rel) = bloco[fim_ab..].find("</") {
                let conteudo = &bloco[fim_ab..fim_ab + close_rel];
                saida.push_str(&desescapar_xml(conteudo));
                pos = fim_ab + close_rel;
                continue;
            }
        }
        pos = fim_ab;
    }
    saida
}

pub(crate) fn parse_rels(xml: &str) -> HashMap<String, String> {
    let mut mapa = HashMap::new();
    let mut pos = 0;
    while let Some(rel) = xml[pos..].find('<') {
        let ini = pos + rel;
        let Some(fim_rel) = xml[ini..].find('>') else { break };
        let fim = ini + fim_rel + 1;
        let tag = &xml[ini..fim];
        if !tag.starts_with("</") && nome_tag(tag) == "Relationship" {
            if let (Some(id), Some(target)) = (extrair_attr(tag, "Id"), extrair_attr(tag, "Target")) {
                mapa.insert(id, target);
            }
        }
        pos = fim;
    }
    mapa
}

pub(crate) fn parse_workbook(xml: &str, rels: &HashMap<String, String>) -> Vec<(String, String)> {
    let mut abas = Vec::new();
    let mut pos = 0;
    while let Some(rel) = xml[pos..].find('<') {
        let ini = pos + rel;
        let Some(fim_rel) = xml[ini..].find('>') else { break };
        let fim = ini + fim_rel + 1;
        let tag = &xml[ini..fim];
        if !tag.starts_with("</") && nome_tag(tag) == "sheet" {
            if let (Some(nome), Some(rid)) = (extrair_attr(tag, "name"), extrair_attr(tag, "id")) {
                if let Some(target) = rels.get(&rid) {
                    let limpo = target.trim_start_matches('/');
                    let caminho = if limpo.starts_with("xl/") {
                        limpo.to_string()
                    } else {
                        format!("xl/{limpo}")
                    };
                    abas.push((nome, caminho));
                }
            }
        }
        pos = fim;
    }
    abas
}

fn bloco_tem_negrito(rpr: &str) -> bool {
    let mut pos = 0;
    while let Some(rel) = rpr[pos..].find('<') {
        let ini = pos + rel;
        let Some(fim_rel) = rpr[ini..].find('>') else { break };
        let fim = ini + fim_rel + 1;
        let tag = &rpr[ini..fim];
        if !tag.starts_with("</") && nome_tag(tag) == "b" {
            let val = extrair_attr(tag, "val").unwrap_or_default();
            if val != "0" && !val.eq_ignore_ascii_case("false") {
                return true;
            }
        }
        pos = fim;
    }
    false
}

fn bloco_tem_vermelho(rpr: &str) -> bool {
    let mut pos = 0;
    while let Some(rel) = rpr[pos..].find('<') {
        let ini = pos + rel;
        let Some(fim_rel) = rpr[ini..].find('>') else { break };
        let fim = ini + fim_rel + 1;
        let tag = &rpr[ini..fim];
        if !tag.starts_with("</") && nome_tag(tag) == "color" {
            if let Some(rgb) = extrair_attr(tag, "rgb") {
                if rgb_eh_vermelho(&rgb) {
                    return true;
                }
            }
        }
        pos = fim;
    }
    false
}

pub(crate) fn parse_shared_strings(xml: &str) -> Vec<SharedStringEntrada> {
    let mut saida = Vec::new();
    for si in extrair_tags_bloco(xml, "si") {
        let rs = extrair_tags_bloco(si, "r");
        if rs.is_empty() {
            saida.push(SharedStringEntrada {
                texto: extrair_texto_t(si),
                runs: Vec::new(),
            });
            continue;
        }
        let mut texto = String::new();
        let mut runs = Vec::new();
        let mut char_pos = 0usize;
        for r in rs {
            let part = extrair_texto_t(r);
            let rpr = extrair_tags_bloco(r, "rPr").into_iter().next().unwrap_or("");
            let negrito = bloco_tem_negrito(rpr);
            let vermelho = bloco_tem_vermelho(rpr);
            if negrito || vermelho {
                runs.push(TextFormatRunApi {
                    start_index: Some(char_pos),
                    format: Some(TextFormatApi {
                        bold: if negrito { Some(true) } else { None },
                        foreground_color: if vermelho {
                            Some(CorApi {
                                red: Some(1.0),
                                green: Some(0.0),
                                blue: Some(0.0),
                            })
                        } else {
                            None
                        },
                        ..Default::default()
                    }),
                });
            }
            char_pos += part.chars().count();
            texto.push_str(&part);
        }
        saida.push(SharedStringEntrada { texto, runs });
    }
    saida
}

fn num_fmt_eh_data(id: u32, code: Option<&str>) -> bool {
    if matches!(id, 14..=22 | 45..=47) {
        return true;
    }
    if let Some(c) = code {
        let low = c.to_ascii_lowercase();
        return (low.contains("dd") || low.contains("yy")) && !low.contains("red");
    }
    false
}

fn parse_styles(xml: &str) -> (Vec<EstiloFonte>, Vec<EstiloXf>) {
    let mut custom_fmts: HashMap<u32, String> = HashMap::new();
    for numfmt in extrair_tags_bloco(xml, "numFmt") {
        if let (Some(id_s), Some(code)) = (extrair_attr(numfmt, "numFmtId"), extrair_attr(numfmt, "formatCode")) {
            if let Ok(id) = id_s.parse::<u32>() {
                custom_fmts.insert(id, code);
            }
        }
    }

    let mut fontes = Vec::new();
    if let Some(fonts_blk) = extrair_tags_bloco(xml, "fonts").into_iter().next() {
        for f in extrair_tags_bloco(fonts_blk, "font") {
            fontes.push(EstiloFonte {
                negrito: bloco_tem_negrito(f),
                vermelho: bloco_tem_vermelho(f),
            });
        }
    }

    let mut xfs = Vec::new();
    if let Some(cell_xfs) = extrair_tags_bloco(xml, "cellXfs").into_iter().next() {
        for xf in extrair_tags_bloco(cell_xfs, "xf") {
            let font_id = extrair_attr(xf, "fontId").and_then(|s| s.parse::<usize>().ok()).unwrap_or(0);
            let num_fmt_id = extrair_attr(xf, "numFmtId").and_then(|s| s.parse::<u32>().ok()).unwrap_or(0);
            let eh_data = num_fmt_eh_data(num_fmt_id, custom_fmts.get(&num_fmt_id).map(String::as_str));
            xfs.push(EstiloXf { font_id, eh_data });
        }
    }
    (fontes, xfs)
}

pub(crate) fn indice_coluna_ref(r: &str) -> Option<usize> {
    let letras: String = r.chars().take_while(|c| c.is_ascii_alphabetic()).collect();
    if letras.is_empty() {
        return None;
    }
    let mut col = 0usize;
    for b in letras.to_ascii_uppercase().bytes() {
        col = col * 26 + ((b - b'A') as usize + 1);
    }
    col.checked_sub(1)
}

fn formatar_serial_data_excel(v: f64) -> Option<String> {
    if !v.is_finite() || v < 1.0 || v > 100_000.0 {
        return None;
    }
    let base = NaiveDate::from_ymd_opt(1899, 12, 30)?;
    let d = base + Duration::days(v.floor() as i64);
    Some(d.format("%d-%m-%Y").to_string())
}

fn parse_hyperlinks_sheet(xml: &str, rels: &HashMap<String, String>) -> HashMap<String, String> {
    let mut mapa = HashMap::new();
    let mut pos = 0;
    while let Some(rel) = xml[pos..].find('<') {
        let ini = pos + rel;
        let Some(fim_rel) = xml[ini..].find('>') else { break };
        let fim = ini + fim_rel + 1;
        let tag = &xml[ini..fim];
        if !tag.starts_with("</") && nome_tag(tag) == "hyperlink" {
            if let Some(cell_ref) = extrair_attr(tag, "ref") {
                if let Some(rid) = extrair_attr(tag, "id") {
                    if let Some(url) = rels.get(&rid) {
                        if url.starts_with("http://") || url.starts_with("https://") {
                            mapa.insert(cell_ref, url.clone());
                        }
                    }
                } else if let Some(loc) = extrair_attr(tag, "location") {
                    if loc.starts_with("http://") || loc.starts_with("https://") {
                        mapa.insert(cell_ref, loc);
                    }
                }
            }
        }
        pos = fim;
    }
    mapa
}

fn parse_worksheet(
    xml: &str,
    shared: &[SharedStringEntrada],
    fontes: &[EstiloFonte],
    xfs: &[EstiloXf],
    hyperlinks: &HashMap<String, String>,
) -> GridDataApi {
    let mut rows = Vec::new();
    for row_blk in extrair_tags_bloco(xml, "row") {
        let mut cells: Vec<CellDataApi> = Vec::new();
        for c_blk in extrair_tags_bloco(row_blk, "c") {
            let cab = c_blk.split('>').next().unwrap_or("");
            let r_ref = extrair_attr(cab, "r").unwrap_or_default();
            let col_idx = indice_coluna_ref(&r_ref).unwrap_or(cells.len()).min(80);
            while cells.len() <= col_idx {
                cells.push(CellDataApi::default());
            }

            let tipo = extrair_attr(cab, "t").unwrap_or_default();
            let style_idx = extrair_attr(cab, "s").and_then(|s| s.parse::<usize>().ok());
            let xf = style_idx.and_then(|i| xfs.get(i));
            let fonte = xf.and_then(|x| fontes.get(x.font_id));

            let mut texto = String::new();
            let mut runs = Vec::new();

            if tipo == "inlineStr" {
                texto = extrair_texto_t(c_blk);
            } else if let Some(v_blk) = extrair_tags_bloco(c_blk, "v").into_iter().next() {
                let raw_v = v_blk
                    .split_once('>')
                    .and_then(|(_, rest)| rest.rsplit_once("</"))
                    .map(|(mid, _)| desescapar_xml(mid))
                    .unwrap_or_default();
                if tipo == "s" {
                    if let Ok(idx) = raw_v.trim().parse::<usize>() {
                        if let Some(ent) = shared.get(idx) {
                            texto = ent.texto.clone();
                            runs = ent.runs.clone();
                        }
                    }
                } else if tipo == "b" {
                    texto = if raw_v.trim() == "1" { "TRUE".into() } else { "FALSE".into() };
                } else if xf.is_some_and(|x| x.eh_data) {
                    if let Ok(num) = raw_v.trim().parse::<f64>() {
                        texto = formatar_serial_data_excel(num).unwrap_or(raw_v);
                    } else {
                        texto = raw_v;
                    }
                } else {
                    texto = raw_v;
                }
            }

            let negrito_celula = fonte.is_some_and(|f| f.negrito);
            let vermelho_celula = fonte.is_some_and(|f| f.vermelho);
            if runs.is_empty() && negrito_celula && !texto.trim().is_empty() {
                runs.push(TextFormatRunApi {
                    start_index: Some(0),
                    format: Some(TextFormatApi {
                        bold: Some(true),
                        ..Default::default()
                    }),
                });
            }

            let link = hyperlinks.get(&r_ref).cloned();
            runs.sort_by_key(|r| r.start_index.unwrap_or(0));

            cells[col_idx] = CellDataApi {
                formatted_value: if texto.is_empty() { None } else { Some(texto) },
                hyperlink: link,
                text_format_runs: runs,
                chip_runs: Vec::new(),
                user_entered_format: if vermelho_celula || negrito_celula {
                    Some(CellFormatApi {
                        text_format: Some(TextFormatApi {
                            bold: if negrito_celula { Some(true) } else { None },
                            foreground_color: if vermelho_celula {
                                Some(CorApi {
                                    red: Some(1.0),
                                    green: Some(0.0),
                                    blue: Some(0.0),
                                })
                            } else {
                                None
                            },
                            ..Default::default()
                        }),
                    })
                } else {
                    None
                },
            };
        }
        rows.push(RowDataApi { values: cells });
    }
    GridDataApi { row_data: rows }
}

/// Faz parsing somente leitura de bytes `.xlsx` selecionando apenas as abas atuais/futuras.
pub fn ler_xlsx_para_planilha(
    bytes: &[u8],
    titulo_sugerido: Option<&str>,
    spreadsheet_id: &str,
    hoje: NaiveDate,
) -> Result<(MetadadosPlanilha, PlanilhaApiResp), ErroPlanilha> {
    let mut archive = ZipArchive::new(Cursor::new(bytes))
        .map_err(|e| ErroPlanilha::Rede(format!("Arquivo XLSX inválido: {e}")))?;
    let mut acumulado = 0usize;

    let workbook_xml = ler_entrada_zip(&mut archive, "xl/workbook.xml", &mut acumulado)
        .ok_or_else(|| ErroPlanilha::Rede("XLSX sem xl/workbook.xml.".into()))?;
    let wb_rels = ler_entrada_zip(&mut archive, "xl/_rels/workbook.xml.rels", &mut acumulado)
        .map(|s| parse_rels(&s))
        .unwrap_or_default();

    let abas_paths = parse_workbook(&workbook_xml, &wb_rels);
    let titulo = titulo_sugerido
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or(spreadsheet_id)
        .to_string();
    let nomes_abas: Vec<String> = abas_paths.iter().map(|(n, _)| n.clone()).collect();

    let mut alvo_nomes = selecionar_abas_atuais_e_futuras(&nomes_abas, &titulo, hoje);
    if alvo_nomes.is_empty() {
        alvo_nomes = nomes_abas
            .iter()
            .filter(|a| !a.trim().eq_ignore_ascii_case("MODELO"))
            .take(2)
            .cloned()
            .collect();
    }

    let shared = ler_entrada_zip(&mut archive, "xl/sharedStrings.xml", &mut acumulado)
        .map(|s| parse_shared_strings(&s))
        .unwrap_or_default();
    let (fontes, xfs) = ler_entrada_zip(&mut archive, "xl/styles.xml", &mut acumulado)
        .map(|s| parse_styles(&s))
        .unwrap_or_default();

    let mut sheets = Vec::new();
    for (nome, caminho) in &abas_paths {
        if !alvo_nomes.contains(nome) {
            continue;
        }
        let Some(sheet_xml) = ler_entrada_zip(&mut archive, caminho, &mut acumulado) else {
            continue;
        };
        let rel_path = match caminho.rsplit_once('/') {
            Some((dir, file)) => format!("{dir}/_rels/{file}.rels"),
            None => format!("_rels/{caminho}.rels"),
        };
        let sheet_rels = ler_entrada_zip(&mut archive, &rel_path, &mut acumulado)
            .map(|s| parse_rels(&s))
            .unwrap_or_default();
        let hyperlinks = parse_hyperlinks_sheet(&sheet_xml, &sheet_rels);
        let grid = parse_worksheet(&sheet_xml, &shared, &fontes, &xfs, &hyperlinks);
        sheets.push(AbaApi {
            properties: AbaProps { title: nome.clone() },
            data: vec![grid],
        });
    }

    Ok((
        MetadadosPlanilha {
            titulo,
            abas: nomes_abas,
        },
        PlanilhaApiResp { sheets },
    ))
}

#[cfg(test)]
mod testes {
    use super::*;
    use obra_core::spreadsheet::{
        extrair_obras_da_aba, filtrar_linhas_agenda, validar_formato_planilha, TipoNotaPlanilha,
    };
    use std::io::Write;
    use zip::write::SimpleFileOptions;
    use zip::ZipWriter;

    fn criar_xlsx_teste() -> Vec<u8> {
        let buf = Vec::new();
        let mut zw = ZipWriter::new(Cursor::new(buf));
        let opts = SimpleFileOptions::default();

        zw.start_file("xl/workbook.xml", opts).unwrap();
        zw.write_all(
            br#"<?xml version="1.0" encoding="UTF-8"?>
<workbook xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="SEMANA 50 &#8226; 14.12 A 19.12" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"#,
        )
        .unwrap();

        zw.start_file("xl/_rels/workbook.xml.rels", opts).unwrap();
        zw.write_all(
            br#"<?xml version="1.0" encoding="UTF-8"?>
<Relationships>
  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
</Relationships>"#,
        )
        .unwrap();

        zw.start_file("xl/styles.xml", opts).unwrap();
        zw.write_all(
            br#"<?xml version="1.0" encoding="UTF-8"?>
<styleSheet>
  <fonts count="2">
    <font><sz val="11"/></font>
    <font><b/><color rgb="FFFF0000"/></font>
  </fonts>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0"/>
    <xf numFmtId="0" fontId="1"/>
  </cellXfs>
</styleSheet>"#,
        )
        .unwrap();

        zw.start_file("xl/sharedStrings.xml", opts).unwrap();
        zw.write_all(
            br#"<?xml version="1.0" encoding="UTF-8"?>
<sst>
  <si><t>DIA:</t></si>
  <si><t>18-12-2026 - 6&#170; FEIRA</t></si>
  <si><t>FO</t></si>
  <si><t>CLIENTE</t></si>
  <si><t>ORC / FP</t></si>
  <si><t>MATERIAL</t></si>
  <si><t>ESP</t></si>
  <si><t>PORMENORES</t></si>
  <si><t>PLACA</t></si>
  <si><t>LAVA-LOICAS</t></si>
  <si><t>INSTALACAO</t></si>
  <si><t>MEDIDA DE CORTE</t></si>
  <si><t>TECNICO</t></si>
  <si><t>ESTADO</t></si>
  <si><t>MORADA</t></si>
  <si><t>NOTA 1</t></si>
  <si><t>FO 900</t></si>
  <si><t>CARLOS MENDES (10H30)</t></si>
  <si><t>ORC 77</t></si>
  <si><t>Silestone</t></si>
  <si><t>2 cm</t></si>
  <si><t>Ilha</t></si>
  <si><t>OBRA</t></si>
  <si><t>Inferior</t></si>
  <si><t>60x40</t></si>
  <si><t>GIOSEPE</t></si>
  <si><t>Agendado com o Cliente</t></si>
  <si><r><t>Rua Nova 5, </t></r><r><rPr><b/></rPr><t>Apt 4B</t></r></si>
  <si><t>Confirmar esquadro</t></si>
</sst>"#,
        )
        .unwrap();

        zw.start_file("xl/worksheets/_rels/sheet1.xml.rels", opts).unwrap();
        zw.write_all(
            br#"<?xml version="1.0" encoding="UTF-8"?>
<Relationships>
  <Relationship Id="rLink1" Target="https://coordenadas.arqueirover.de/?c=38.768120,-9.165940"/>
</Relationships>"#,
        )
        .unwrap();

        zw.start_file("xl/worksheets/sheet1.xml", opts).unwrap();
        zw.write_all(
            br#"<?xml version="1.0" encoding="UTF-8"?>
<worksheet xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheetData>
    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
    <row r="2">
      <c r="A2" t="s"><v>2</v></c><c r="B2" t="s"><v>3</v></c><c r="C2" t="s"><v>4</v></c>
      <c r="D2" t="s"><v>5</v></c><c r="E2" t="s"><v>6</v></c><c r="F2" t="s"><v>7</v></c>
      <c r="G2" t="s"><v>8</v></c><c r="H2" t="s"><v>9</v></c><c r="I2" t="s"><v>10</v></c>
      <c r="J2" t="s"><v>11</v></c><c r="K2" t="s"><v>12</v></c><c r="L2" t="s"><v>13</v></c>
      <c r="M2" t="s"><v>14</v></c><c r="N2" t="s"><v>15</v></c>
    </row>
    <row r="3">
      <c r="A3" t="s"><v>16</v></c><c r="B3" t="s"><v>17</v></c><c r="C3" t="s"><v>18</v></c>
      <c r="D3" t="s"><v>19</v></c><c r="E3" t="s"><v>20</v></c><c r="F3" t="s"><v>21</v></c>
      <c r="G3" t="s"><v>22</v></c><c r="H3" t="s"><v>22</v></c><c r="I3" t="s"><v>23</v></c>
      <c r="J3" t="s"><v>24</v></c><c r="K3" t="s"><v>25</v></c><c r="L3" t="s"><v>26</v></c>
      <c r="M3" t="s"><v>27</v></c><c r="N3" t="s" s="1"><v>28</v></c>
    </row>
  </sheetData>
  <hyperlinks>
    <hyperlink ref="M3" r:id="rLink1"/>
  </hyperlinks>
</worksheet>"#,
        )
        .unwrap();

        zw.finish().unwrap().into_inner()
    }

    #[test]
    fn parseia_xlsx_publico_com_hiperlink_negrito_e_alerta_vermelho() {
        let bytes = criar_xlsx_teste();
        let hoje = NaiveDate::from_ymd_opt(2026, 12, 16).unwrap();
        let (meta, resp) =
            ler_xlsx_para_planilha(&bytes, Some("RECTIFICAÇÃO DE MEDIDAS 2026"), "id-1", hoje).unwrap();
        assert_eq!(meta.titulo, "RECTIFICAÇÃO DE MEDIDAS 2026");
        validar_formato_planilha(&resp).unwrap();

        let linhas = extrair_obras_da_aba(&resp.sheets[0]);
        let filtradas = filtrar_linhas_agenda(&linhas, hoje, "giosepe", 2026);
        assert_eq!(filtradas.len(), 1);
        let obra = &filtradas[0];
        assert_eq!(obra.fo, "FO 900");
        assert_eq!(obra.cliente, "CARLOS MENDES");
        assert_eq!(obra.apartamento_negrito.as_deref(), Some("Apt 4B"));
        assert_eq!(
            obra.link_morada.as_deref(),
            Some("https://coordenadas.arqueirover.de/?c=38.768120,-9.165940")
        );
        assert_eq!(obra.notas.len(), 2);
        assert_eq!(obra.notas[0].tipo, TipoNotaPlanilha::Alerta);
        assert_eq!(obra.notas[0].texto, "Confirmar esquadro");
        assert_eq!(obra.notas[1].tipo, TipoNotaPlanilha::Nota);
        assert_eq!(obra.notas[1].texto, "Ilha");
    }
}
