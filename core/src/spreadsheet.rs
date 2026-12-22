//! Leitor de planilha Google Sheets estritamente somente leitura,
//! opcional nas Configurações, suportando múltiplas planilhas e extração segura de coordenadas `T-033`.

use std::collections::HashMap;
use std::time::Duration;

use chrono::{Datelike, NaiveDate};
use regex::Regex;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use thiserror::Error;
use url::Url;

use crate::rules::coordinates::{extrair_coordenadas, ResultadoExtracao};

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroPlanilha {
    #[error("Esta planilha não tem o formato esperado (faltam as colunas: {0:?}).")]
    FormatoInvalido(Vec<String>),
    #[error("Escolha a planilha de novo em Configurações.")]
    SemAcesso,
    #[error("Erro HTTP ao ler planilha: {0}")]
    Rede(String),
}

pub const COLUNAS_CANONICAS: &[&str] = &[
    "FO",
    "CLIENTE",
    "ORC / FP",
    "MATERIAL",
    "ESP",
    "PORMENORES",
    "LINK",
    "PLACA",
    "LAVA-LOICAS",
    "INSTALACAO",
    "MEDIDA DE CORTE",
    "TOMADA",
    "TECNICO",
    "ESTADO",
    "TELEFONE",
    "MORADA",
    "LOCALIZACAO",
    "PREVISAO DE ENTREGA",
    "NOTA 1",
    "NOTA 2",
];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TipoNotaPlanilha {
    #[serde(rename = "note", alias = "Nota")]
    Nota,
    #[serde(rename = "request_client", alias = "SolicitarCliente")]
    SolicitarCliente,
    #[serde(rename = "alert", alias = "Alerta")]
    Alerta,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct NotaPlanilha {
    #[serde(rename = "type", alias = "tipo")]
    pub tipo: TipoNotaPlanilha,
    #[serde(rename = "text", alias = "texto")]
    pub texto: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LinhaObraPlanilha {
    #[serde(rename = "sheetName", alias = "aba")]
    pub aba: String,
    #[serde(rename = "rowNumber", alias = "linha_numero")]
    pub linha_numero: usize,
    #[serde(rename = "dayBlock", alias = "dia_bloco")]
    pub dia_bloco: String,
    pub fo: String,
    #[serde(rename = "client", alias = "cliente")]
    pub cliente: String,
    #[serde(rename = "visitTime", alias = "hora_visita")]
    pub hora_visita: Option<String>,
    #[serde(rename = "quote", alias = "orc")]
    pub orc: String,
    pub material: String,
    #[serde(rename = "thickness", alias = "espessura")]
    pub espessura: String,
    #[serde(rename = "details", alias = "pormenores")]
    pub pormenores: String,
    #[serde(rename = "sheetFolderLink", alias = "link_pasta_planilha")]
    pub link_pasta_planilha: Option<String>,
    #[serde(rename = "clientHob", alias = "placa_do_cliente")]
    pub placa_do_cliente: bool,
    #[serde(rename = "clientSink", alias = "lava_loica_do_cliente")]
    pub lava_loica_do_cliente: bool,
    #[serde(default, rename = "hobText", alias = "placa_texto")]
    pub placa_texto: String,
    #[serde(default, rename = "sinkText", alias = "lava_loica_texto")]
    pub lava_loica_texto: String,
    #[serde(rename = "installation", alias = "instalacao")]
    pub instalacao: String,
    #[serde(rename = "cutoutSize", alias = "medida_corte")]
    pub medida_corte: String,
    #[serde(rename = "socket", alias = "tomada")]
    pub tomada: String,
    #[serde(rename = "technician", alias = "tecnico")]
    pub tecnico: String,
    #[serde(rename = "status", alias = "estado")]
    pub estado: String,
    #[serde(rename = "phone", alias = "telefone")]
    pub telefone: String,
    #[serde(rename = "contact", alias = "contato")]
    pub contato: String,
    #[serde(rename = "address", alias = "morada")]
    pub morada: String,
    #[serde(rename = "boldApartment", alias = "apartamento_negrito")]
    pub apartamento_negrito: Option<String>,
    #[serde(rename = "addressLink", alias = "link_morada")]
    pub link_morada: Option<String>,
    #[serde(rename = "expectedLat", alias = "lat_prevista")]
    pub lat_prevista: Option<f64>,
    #[serde(rename = "expectedLon", alias = "lon_prevista")]
    pub lon_prevista: Option<f64>,
    #[serde(rename = "deliveryEstimate", alias = "previsao_entrega")]
    pub previsao_entrega: String,
    #[serde(rename = "notes", alias = "notas")]
    pub notas: Vec<NotaPlanilha>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct MetadadosPlanilha {
    #[serde(rename = "title", alias = "titulo")]
    pub titulo: String,
    #[serde(rename = "sheets", alias = "abas")]
    pub abas: Vec<String>,
}

#[derive(Debug, Deserialize)]
struct PlanilhaMetaApiResp {
    #[serde(default)]
    properties: Option<PlanilhaTitleApi>,
    #[serde(default)]
    sheets: Vec<AbaMetaApi>,
}

#[derive(Debug, Deserialize)]
struct PlanilhaTitleApi {
    #[serde(default)]
    title: String,
}

#[derive(Debug, Deserialize)]
struct AbaMetaApi {
    properties: AbaProps,
}

#[derive(Debug, Deserialize)]
pub struct PlanilhaApiResp {
    #[serde(default)]
    pub sheets: Vec<AbaApi>,
}

#[derive(Debug, Deserialize)]
pub struct AbaApi {
    pub properties: AbaProps,
    #[serde(default)]
    pub data: Vec<GridDataApi>,
}

#[derive(Debug, Deserialize)]
pub struct AbaProps {
    pub title: String,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GridDataApi {
    #[serde(default)]
    pub row_data: Vec<RowDataApi>,
}

#[derive(Debug, Deserialize)]
pub struct RowDataApi {
    #[serde(default)]
    pub values: Vec<CellDataApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CellDataApi {
    #[serde(default)]
    pub formatted_value: Option<String>,
    #[serde(default)]
    pub hyperlink: Option<String>,
    #[serde(default)]
    pub text_format_runs: Vec<TextFormatRunApi>,
    #[serde(default)]
    pub chip_runs: Vec<ChipRunApi>,
    #[serde(default)]
    pub user_entered_format: Option<CellFormatApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
pub struct TextFormatRunApi {
    #[serde(default)]
    pub start_index: Option<usize>,
    #[serde(default)]
    pub format: Option<TextFormatApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
pub struct TextFormatApi {
    #[serde(default)]
    pub bold: Option<bool>,
    #[serde(default)]
    pub link: Option<LinkApi>,
    #[serde(default)]
    pub foreground_color: Option<CorApi>,
    #[serde(default)]
    pub foreground_color_style: Option<CorStyleApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
pub struct LinkApi {
    #[serde(default)]
    pub uri: Option<String>,
}

#[derive(Debug, Default, Clone, Deserialize)]
pub struct ChipRunApi {
    #[serde(default)]
    pub chip: Option<ChipApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChipApi {
    #[serde(default)]
    pub rich_link_properties: Option<RichLinkPropsApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
pub struct RichLinkPropsApi {
    #[serde(default)]
    pub uri: Option<String>,
}

#[derive(Debug, Default, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CellFormatApi {
    #[serde(default)]
    pub text_format: Option<TextFormatApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CorStyleApi {
    #[serde(default)]
    pub rgb_color: Option<CorApi>,
}

#[derive(Debug, Default, Clone, Deserialize)]
pub struct CorApi {
    #[serde(default)]
    pub red: Option<f32>,
    #[serde(default)]
    pub green: Option<f32>,
    #[serde(default)]
    pub blue: Option<f32>,
}

pub fn normalizar_cabecalho(s: &str) -> String {
    let sem_acento: String = s
        .chars()
        .map(|c| match c {
            'Á' | 'À' | 'Â' | 'Ã' | 'á' | 'à' | 'â' | 'ã' => 'A',
            'É' | 'È' | 'Ê' | 'é' | 'è' | 'ê' => 'E',
            'Í' | 'Ì' | 'Î' | 'í' | 'ì' | 'î' => 'I',
            'Ó' | 'Ò' | 'Ô' | 'Õ' | 'ó' | 'ò' | 'ô' | 'õ' => 'O',
            'Ú' | 'Ù' | 'Û' | 'ú' | 'ù' | 'û' => 'U',
            'Ç' | 'ç' => 'C',
            outro => outro,
        })
        .collect();
    let up = sem_acento.to_uppercase();
    let compact = up.split_whitespace().collect::<Vec<_>>().join(" ");
    match compact.as_str() {
        "OBRA" => "FO".to_string(),
        "PEDRA" => "MATERIAL".to_string(),
        "ESPESSURA" => "ESP".to_string(),
        "CONTACTO TELEFONICO" | "CONTATO TELEFONICO" => "TELEFONE".to_string(),
        "ENDERECO" | "MORADA / LOCALIZACAO" => "MORADA".to_string(),
        "LOCALIZACAO GPS" | "GPS" | "MAPA" | "COORDENADAS" => "LOCALIZACAO".to_string(),
        "MENSAGEM 1" => "NOTA 1".to_string(),
        "MENSAGEM 2" => "NOTA 2".to_string(),
        "OBS" | "OBS." | "OBSERVACAO" | "OBSERVACOES" | "DETALHES" => "PORMENORES".to_string(),
        "PLACAS" | "FOGAO" => "PLACA".to_string(),
        "LAVA-LOICA" | "LAVA LOICA" | "LAVA LOICAS" | "CUBA" => "LAVA-LOICAS".to_string(),
        "MEDIDAS" | "MEDIDA CORTE" | "ENCASTRE" | "MEDIDA DE ENCASTRE" => "MEDIDA DE CORTE".to_string(),
        "TOMADAS" | "TOMADA DE BANCADA" => "TOMADA".to_string(),
        _ => compact,
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EquipamentoPlanilha {
    /// A célula menciona o equipamento (qualquer coisa que não seja "não", "-" ou vazio).
    pub presente: bool,
    /// Há dado de verdade (modelo ou medida de corte). "OBRA", "DO CLIENTE" etc. não contam:
    /// só com informação o equipamento entra no app.
    pub tem_informacao: bool,
    pub fornecido_empresa: bool,
    pub modelo: String,
    pub medida_corte: String,
    pub instalacao: String,
}

/// Converte variações de texto da planilha para os rótulos oficiais de instalação.
pub fn normalizar_instalacao_planilha(bruto: &str) -> String {
    let norm = normalizar_chave_texto(bruto);
    if norm.is_empty() {
        return String::new();
    }
    if norm.contains("BAIXO") || norm.contains("INFERIOR") || norm.contains("SUBMONT") || norm.contains("UNDERMOUNT") {
        return "INFERIOR".to_string();
    }
    if norm.contains("CIMA") || norm.contains("SUPERIOR") || norm.contains("SOBREPOST") || norm.contains("OVERMOUNT") {
        return "SUPERIOR".to_string();
    }
    if norm.contains("FACE") || norm.contains("FLUSH") || norm == "RAS" {
        return "À FACE".to_string();
    }
    if norm.contains("POUS") {
        return "POUSADO".to_string();
    }
    if norm.contains("PEDRA") {
        return "EM PEDRA".to_string();
    }
    String::new()
}

/// Interpreta célula de equipamento da planilha (Placa, Lava-loiça ou Tomada),
/// ignorando negativas, identificando fornecimento e extraindo modelo/medida/instalação.
pub fn interpretar_equipamento_planilha(
    valor: &str,
    instalacao_col: &str,
    medida_col: &str,
) -> EquipamentoPlanilha {
    let limpo = valor.trim();
    let norm = normalizar_chave_texto(limpo);
    let inst_final = {
        let da_celula = normalizar_instalacao_planilha(limpo);
        if da_celula.is_empty() {
            normalizar_instalacao_planilha(instalacao_col)
        } else {
            da_celula
        }
    };
    let negativos = ["", "-", "--", "NAO", "N/A", "NA", "NENHUM", "NENHUMA", "SEM", "0", "FALSE", "NO"];
    if negativos.contains(&norm.as_str()) {
        return EquipamentoPlanilha {
            presente: false,
            tem_informacao: false,
            fornecido_empresa: false,
            modelo: String::new(),
            medida_corte: String::new(),
            instalacao: inst_final,
        };
    }

    let tokens: Vec<&str> = norm
        .split(|c: char| !c.is_alphanumeric())
        .filter(|t| !t.is_empty())
        .collect();
    let fornecido_empresa = tokens.iter().any(|t| {
        matches!(
            *t,
            "NOSSA" | "NOSSO" | "EMPRESA" | "FORNECIDO" | "FORNECIDA" | "FABRICA" | "STOCK"
        )
    });

    let re_med = Regex::new(r"\b(\d{2,3}(?:[.,]\d{1,2})?)\s*[xX×]\s*(\d{2,3}(?:[.,]\d{1,2})?)\b").unwrap();
    let medida_da_celula = re_med.captures(limpo).map(|c| {
        format!("{}×{}", c[1].replace(',', "."), c[2].replace(',', "."))
    });
    let medida_corte = medida_da_celula.unwrap_or_else(|| {
        let m = medida_col.trim().replace(',', ".");
        if let Some(c) = re_med.captures(&m) {
            format!("{}×{}", &c[1], &c[2])
        } else {
            m
        }
    });

    // Palavras que só dizem "de quem é" ou "onde fica", sem identificar o equipamento.
    // Se a célula tiver só estas palavras (ex.: "OBRA", "DO CLIENTE", "NA OBRA, pousado"),
    // não há modelo.
    let palavras_genericas = [
        "OBRA", "SIM", "S", "X", "OK", "TRUE", "CLIENTE", "DO", "DA", "DE", "NO", "NA", "PELO",
        "PELA", "A", "E", "EM", "CARGO", "NOSSA", "NOSSO", "EMPRESA", "FORNECIDO", "FORNECIDA",
        "FORNECE", "FORNECER", "FABRICA", "STOCK", "BANCADA", "1", "2",
    ];
    let so_generico = tokens.iter().all(|t| {
        palavras_genericas.contains(t) || !normalizar_instalacao_planilha(t).is_empty()
    });
    let modelo = if so_generico { String::new() } else { limpo.to_string() };
    let tem_informacao = !modelo.is_empty() || !medida_corte.trim().is_empty();

    EquipamentoPlanilha {
        presente: true,
        tem_informacao,
        fornecido_empresa,
        modelo,
        medida_corte,
        instalacao: inst_final,
    }
}

fn extrair_link_ou_coord_no_texto(bruto: &str) -> (String, Option<String>) {
    let re_url = Regex::new(r"https?://\S+").unwrap();
    if let Some(m) = re_url.find(bruto) {
        let url = m.as_str().trim_end_matches([',', ';', ')']).to_string();
        if let Ok(parsed) = Url::parse(&url) {
            if parsed.scheme() == "https" || parsed.scheme() == "http" {
                let limpo = format!("{}{}", &bruto[..m.start()], &bruto[m.end()..])
                    .split_whitespace()
                    .collect::<Vec<_>>()
                    .join(" ");
                return (limpo, Some(parsed.to_string()));
            }
        }
    }
    let re_coord = Regex::new(r"(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})").unwrap();
    if let Some(c) = re_coord.captures(bruto) {
        let coord = format!("{},{}", &c[1], &c[2]);
        if let Ok(ResultadoExtracao::Coordenadas { par, .. }) = extrair_coordenadas(&coord) {
            let link_canonico = format!(
                "https://coordenadas.arqueirover.de/?c={:.6},{:.6}",
                par.lat, par.lng
            );
            let full = c.get(0).unwrap();
            let limpo = format!("{}{}", &bruto[..full.start()], &bruto[full.end()..])
                .split_whitespace()
                .collect::<Vec<_>>()
                .join(" ");
            return (limpo, Some(link_canonico));
        }
    }
    (bruto.trim().to_string(), None)
}

pub fn validar_formato_planilha(resp: &PlanilhaApiResp) -> Result<(), ErroPlanilha> {
    let mut menor_faltantes: Option<Vec<String>> = None;

    for aba in &resp.sheets {
        if aba.properties.title.trim().eq_ignore_ascii_case("MODELO") {
            continue;
        }
        let Some(grid) = aba.data.first() else {
            continue;
        };
        for row in &grid.row_data {
            let mapa = mapear_cabecalho(row);
            if mapa.len() >= 12 {
                return Ok(());
            }
            let faltantes: Vec<String> = COLUNAS_CANONICAS
                .iter()
                .filter(|c| !mapa.contains_key(**c))
                .map(|c| (*c).to_string())
                .collect();
            if menor_faltantes.as_ref().map(|m| faltantes.len() < m.len()).unwrap_or(true) {
                menor_faltantes = Some(faltantes);
            }
        }
    }

    Err(ErroPlanilha::FormatoInvalido(
        menor_faltantes.unwrap_or_else(|| COLUNAS_CANONICAS.iter().map(|s| (*s).to_string()).collect()),
    ))
}

fn mapear_cabecalho(row: &RowDataApi) -> HashMap<String, usize> {
    let mut mapa = HashMap::new();
    for (idx, cell) in row.values.iter().enumerate() {
        let txt = cell.formatted_value.as_deref().unwrap_or("");
        let norm = normalizar_cabecalho(txt);
        if COLUNAS_CANONICAS.contains(&norm.as_str()) {
            mapa.entry(norm).or_insert(idx);
        }
    }
    mapa
}

pub fn extrair_obras_da_aba(aba: &AbaApi) -> Vec<LinhaObraPlanilha> {
    if aba.properties.title.trim().eq_ignore_ascii_case("MODELO") {
        return Vec::new();
    }
    let Some(grid) = aba.data.first() else {
        return Vec::new();
    };

    let re_hora = Regex::new(r"\(\s*(\d{1,2})H(\d{2})?(?:\s*/[^)]*)?\)").unwrap();
    let mut mapa_atual: Option<HashMap<String, usize>> = None;
    let mut dia_atual = String::new();
    let mut resultado = Vec::new();

    for (row_idx, row) in grid.row_data.iter().enumerate() {
        let col_a = row.values.first().and_then(|c| c.formatted_value.as_deref()).unwrap_or("");
        let col_b = row.values.get(1).and_then(|c| c.formatted_value.as_deref()).unwrap_or("");

        if col_a.trim().eq_ignore_ascii_case("DIA:") {
            dia_atual = col_b.trim().to_string();
            continue;
        }

        let candidato_header = mapear_cabecalho(row);
        if candidato_header.len() >= 12 {
            mapa_atual = Some(candidato_header);
            continue;
        }

        let Some(ref mapa) = mapa_atual else {
            continue;
        };

        let ler = |nome: &str| -> String {
            mapa.get(nome)
                .and_then(|&i| row.values.get(i))
                .and_then(|c| c.formatted_value.as_deref())
                .map(limitar_e_sanitizar_texto)
                .unwrap_or_default()
        };

        let cliente_bruto = ler("CLIENTE");
        let fo = ler("FO");
        if cliente_bruto.is_empty() && fo.is_empty() {
            continue;
        }
        if cliente_bruto.eq_ignore_ascii_case("GIOSEPE")
            || cliente_bruto.eq_ignore_ascii_case("ALADINO")
            || cliente_bruto.starts_with("AGENDA -")
        {
            continue;
        }

        let cliente_cell = mapa.get("CLIENTE").and_then(|&i| row.values.get(i));
        let (cliente, hora_visita) = limpar_nome_cliente_planilha(cliente_cell, &cliente_bruto, &re_hora);
        let (telefone, contato) = separar_telefone_e_contato(&ler("TELEFONE"));

        let morada_cell = mapa.get("MORADA").and_then(|&i| row.values.get(i));
        let loc_cell = mapa.get("LOCALIZACAO").and_then(|&i| row.values.get(i));
        let morada_bruta = ler("MORADA");
        let loc_texto = ler("LOCALIZACAO");
        let (morada, link_no_texto_morada) = extrair_link_ou_coord_no_texto(&morada_bruta);
        let (_, link_no_texto_loc) = extrair_link_ou_coord_no_texto(&loc_texto);

        let link_pasta_planilha = mapa
            .get("LINK")
            .and_then(|&i| row.values.get(i))
            .and_then(extrair_link_seguro);
        let link_de_mapa_col_link = link_pasta_planilha.as_deref().and_then(|u| {
            matches!(extrair_coordenadas(u), Ok(ResultadoExtracao::Coordenadas { .. } | ResultadoExtracao::LinkCurtoPendente { .. }))
                .then(|| u.to_string())
        });

        let link_morada = loc_cell
            .and_then(extrair_link_seguro)
            .or_else(|| morada_cell.and_then(extrair_link_seguro))
            .or(link_no_texto_loc)
            .or(link_no_texto_morada)
            .or(link_de_mapa_col_link);
        let (lat_prevista, lon_prevista) = link_morada
            .as_deref()
            .and_then(|l| match extrair_coordenadas(l) {
                Ok(ResultadoExtracao::Coordenadas { par, .. }) => Some((Some(par.lat), Some(par.lng))),
                _ => None,
            })
            .unwrap_or((None, None));
        let apartamento_negrito = morada_cell.and_then(extrair_trecho_negrito);

        let pormenores = ler("PORMENORES");
        let mut notas = Vec::new();
        for col_nota in ["NOTA 1", "NOTA 2"] {
            if let Some(&i) = mapa.get(col_nota) {
                if let Some(cell) = row.values.get(i) {
                    if let Some(nota) = interpretar_nota(cell) {
                        notas.push(nota);
                    }
                }
            }
        }
        if !pormenores.is_empty() && !notas.iter().any(|n| n.texto.trim().eq_ignore_ascii_case(&pormenores)) {
            notas.push(NotaPlanilha {
                tipo: TipoNotaPlanilha::Nota,
                texto: pormenores.clone(),
            });
        }

        let instalacao_bruta = ler("INSTALACAO");
        let instalacao = {
            let norm = normalizar_instalacao_planilha(&instalacao_bruta);
            if norm.is_empty() { instalacao_bruta } else { norm }
        };
        let medida_corte = ler("MEDIDA DE CORTE");
        let placa_texto = ler("PLACA");
        let lava_loica_texto = ler("LAVA-LOICAS");
        let placa_info = interpretar_equipamento_planilha(&placa_texto, "", "");
        let lava_info = interpretar_equipamento_planilha(&lava_loica_texto, &instalacao, &medida_corte);

        resultado.push(LinhaObraPlanilha {
            aba: aba.properties.title.clone(),
            linha_numero: row_idx + 1,
            dia_bloco: dia_atual.clone(),
            fo,
            cliente,
            hora_visita,
            orc: ler("ORC / FP"),
            material: ler("MATERIAL"),
            espessura: ler("ESP"),
            pormenores,
            link_pasta_planilha,
            placa_do_cliente: placa_info.presente,
            lava_loica_do_cliente: lava_info.presente,
            placa_texto,
            lava_loica_texto,
            instalacao,
            medida_corte,
            tomada: ler("TOMADA"),
            tecnico: ler("TECNICO"),
            estado: ler("ESTADO"),
            telefone,
            contato,
            morada,
            apartamento_negrito,
            link_morada,
            lat_prevista,
            lon_prevista,
            previsao_entrega: ler("PREVISAO DE ENTREGA"),
            notas,
        });
    }

    resultado
}

fn limitar_e_sanitizar_texto(bruto: &str) -> String {
    bruto
        .chars()
        .filter(|&c| c == '\n' || !c.is_control())
        .take(10_000)
        .collect::<String>()
        .trim()
        .to_string()
}

/// Limpa observações em vermelho (parciais) e qualquer trecho entre parênteses do nome do cliente
/// na planilha (ex.: `(TARDE)`, `(9H/9H30)`, `(10H30)`), preservando a hora quando presente.
pub fn limpar_nome_cliente_planilha(
    cell: Option<&CellDataApi>,
    bruto: &str,
    re_hora: &Regex,
) -> (String, Option<String>) {
    let hora_visita = re_hora.captures(bruto).map(|cap| {
        let h = &cap[1];
        let m = cap.get(2).map(|x| x.as_str()).unwrap_or("00");
        format!("{:02}:{m}", h.parse::<u8>().unwrap_or(0))
    });

    let sem_vermelho = if let Some(c) = cell {
        let mut runs = c.text_format_runs.clone();
        runs.sort_by_key(|r| r.start_index.unwrap_or(0));
        let tem_vermelho = runs.iter().any(|r| {
            r.format
                .as_ref()
                .and_then(|tf| {
                    tf.foreground_color_style
                        .as_ref()
                        .and_then(|s| s.rgb_color.as_ref())
                        .or(tf.foreground_color.as_ref())
                })
                .is_some_and(eh_vermelho)
        });
        if tem_vermelho {
            let txt_ref = c.formatted_value.as_deref().unwrap_or(bruto);
            let chars: Vec<char> = txt_ref.chars().collect();
            let mut filtrado = String::with_capacity(txt_ref.len());
            for (idx, run) in runs.iter().enumerate() {
                let eh_verm = run
                    .format
                    .as_ref()
                    .and_then(|tf| {
                        tf.foreground_color_style
                            .as_ref()
                            .and_then(|s| s.rgb_color.as_ref())
                            .or(tf.foreground_color.as_ref())
                    })
                    .is_some_and(eh_vermelho);
                let ini = run.start_index.unwrap_or(0).min(chars.len());
                let fim = runs
                    .get(idx + 1)
                    .and_then(|r| r.start_index)
                    .unwrap_or(chars.len())
                    .min(chars.len())
                    .max(ini);
                if !eh_verm {
                    for ch in &chars[ini..fim] {
                        filtrado.push(*ch);
                    }
                }
            }
            if !filtrado.trim().is_empty() {
                filtrado
            } else {
                bruto.to_string()
            }
        } else {
            bruto.to_string()
        }
    } else {
        bruto.to_string()
    };

    let re_parens = Regex::new(r"\([^)]*\)").unwrap();
    let sem_parens = re_parens.replace_all(&sem_vermelho, " ");
    let cliente = sem_parens.split_whitespace().collect::<Vec<_>>().join(" ");
    (cliente, hora_visita)
}

fn separar_telefone_e_contato(bruto: &str) -> (String, String) {
    let mut linhas = bruto.lines().map(str::trim).filter(|l| !l.is_empty());
    let tel = linhas.next().unwrap_or("").to_string();
    let contato = linhas.collect::<Vec<_>>().join(" ");
    (tel, contato)
}

/// Aceita só um link https do Google Drive (pasta da obra na coluna LINK); o resto é ignorado.
pub fn link_pasta_drive(url: &str) -> Option<String> {
    let u = Url::parse(url.trim()).ok()?;
    let host = u.host_str()?;
    (u.scheme() == "https" && (host == "drive.google.com" || host == "docs.google.com") && u.username().is_empty() && u.password().is_none())
        .then(|| u.to_string())
}

pub fn extrair_link_seguro(cell: &CellDataApi) -> Option<String> {
    let candidatos = cell
        .hyperlink
        .iter()
        .chain(
            cell.text_format_runs
                .iter()
                .filter_map(|r| r.format.as_ref()?.link.as_ref()?.uri.as_ref()),
        )
        .chain(
            cell.chip_runs
                .iter()
                .filter_map(|c| c.chip.as_ref()?.rich_link_properties.as_ref()?.uri.as_ref()),
        );

    for uri in candidatos {
        if let Ok(parsed) = Url::parse(uri.trim()) {
            if parsed.scheme() == "https" || parsed.scheme() == "http" {
                return Some(parsed.to_string());
            }
        }
    }
    None
}

fn extrair_trecho_negrito(cell: &CellDataApi) -> Option<String> {
    let txt = cell.formatted_value.as_deref()?;
    let chars: Vec<char> = txt.chars().collect();
    for (idx, run) in cell.text_format_runs.iter().enumerate() {
        let eh_negrito = run.format.as_ref().and_then(|f| f.bold).unwrap_or(false);
        if !eh_negrito {
            continue;
        }
        let ini = run.start_index.unwrap_or(0).min(chars.len());
        let fim = cell
            .text_format_runs
            .get(idx + 1)
            .and_then(|r| r.start_index)
            .unwrap_or(chars.len())
            .min(chars.len());
        let trecho: String = chars[ini..fim].iter().collect();
        let limpo = trecho.trim();
        if !limpo.is_empty() {
            return Some(limpo.to_string());
        }
    }
    None
}

fn eh_vermelho(cor: &CorApi) -> bool {
    let r = cor.red.unwrap_or(0.0);
    let g = cor.green.unwrap_or(0.0);
    let b = cor.blue.unwrap_or(0.0);
    r > 0.65 && g < 0.35 && b < 0.35
}

fn interpretar_nota(cell: &CellDataApi) -> Option<NotaPlanilha> {
    let texto = limitar_e_sanitizar_texto(cell.formatted_value.as_deref()?);
    if texto.is_empty() {
        return None;
    }
    let cor_celula = cell
        .user_entered_format
        .as_ref()
        .and_then(|u| u.text_format.as_ref())
        .and_then(|tf| {
            tf.foreground_color_style
                .as_ref()
                .and_then(|s| s.rgb_color.as_ref())
                .or(tf.foreground_color.as_ref())
        })
        .map(eh_vermelho)
        .unwrap_or(false);

    let cor_run = cell.text_format_runs.iter().any(|r| {
        r.format
            .as_ref()
            .and_then(|tf| {
                tf.foreground_color_style
                    .as_ref()
                    .and_then(|s| s.rgb_color.as_ref())
                    .or(tf.foreground_color.as_ref())
            })
            .map(eh_vermelho)
            .unwrap_or(false)
    });

    let tipo = if cor_celula || cor_run {
        TipoNotaPlanilha::Alerta
    } else if texto.to_lowercase().contains("solicitar ao cliente") {
        TipoNotaPlanilha::SolicitarCliente
    } else {
        TipoNotaPlanilha::Nota
    };

    Some(NotaPlanilha { tipo, texto })
}

pub struct ClientePlanilhaSomenteLeitura {
    http: Client,
    base_url: String,
}

impl ClientePlanilhaSomenteLeitura {
    pub fn new(base_url: impl Into<String>) -> Self {
        Self {
            http: Client::builder()
                .timeout(Duration::from_secs(30))
                .build()
                .expect("Cliente HTTP"),
            base_url: base_url.into(),
        }
    }

    pub async fn obter_metadados(
        &self,
        spreadsheet_id: &str,
        token: &str,
    ) -> Result<MetadadosPlanilha, ErroPlanilha> {
        let url = format!(
            "{}/spreadsheets/{spreadsheet_id}",
            self.base_url.trim_end_matches('/')
        );
        let resp = self
            .http
            .get(&url)
            .bearer_auth(token)
            .query(&[("fields", "properties.title,sheets.properties.title")])
            .send()
            .await
            .map_err(|e| ErroPlanilha::Rede(e.to_string()))?;

        let status = resp.status().as_u16();
        if status == 403 || status == 404 {
            return Err(ErroPlanilha::SemAcesso);
        }
        if status >= 400 {
            let detalhe = resp.text().await.unwrap_or_default();
            let curto: String = detalhe.chars().take(240).collect();
            return Err(ErroPlanilha::Rede(format!("HTTP {status}: {curto}")));
        }
        let parsed = resp
            .json::<PlanilhaMetaApiResp>()
            .await
            .map_err(|e| ErroPlanilha::Rede(format!("JSON inválido: {e}")))?;
        Ok(MetadadosPlanilha {
            titulo: parsed
                .properties
                .map(|p| p.title)
                .unwrap_or_else(|| spreadsheet_id.to_string()),
            abas: parsed.sheets.into_iter().map(|s| s.properties.title).collect(),
        })
    }

    pub async fn ler_aba(
        &self,
        spreadsheet_id: &str,
        aba: &str,
        token: &str,
    ) -> Result<PlanilhaApiResp, ErroPlanilha> {
        self.ler_abas(spreadsheet_id, &[aba.to_string()], token).await
    }

    pub async fn ler_abas(
        &self,
        spreadsheet_id: &str,
        abas: &[String],
        token: &str,
    ) -> Result<PlanilhaApiResp, ErroPlanilha> {
        if abas.is_empty() {
            return Ok(PlanilhaApiResp { sheets: Vec::new() });
        }
        let url = format!(
            "{}/spreadsheets/{spreadsheet_id}",
            self.base_url.trim_end_matches('/')
        );
        let mut params: Vec<(&str, &str)> = vec![
            ("includeGridData", "true"),
            (
                "fields",
                "sheets(properties.title,data.rowData.values(formattedValue,hyperlink,textFormatRuns,chipRuns,userEnteredFormat.textFormat))",
            ),
        ];
        for aba in abas {
            params.push(("ranges", aba.as_str()));
        }
        let resp = self
            .http
            .get(&url)
            .bearer_auth(token)
            .query(&params)
            .send()
            .await
            .map_err(|e| ErroPlanilha::Rede(e.to_string()))?;

        let status = resp.status().as_u16();
        if status == 403 || status == 404 {
            return Err(ErroPlanilha::SemAcesso);
        }
        if status >= 400 {
            let detalhe = resp.text().await.unwrap_or_default();
            let curto: String = detalhe.chars().take(240).collect();
            return Err(ErroPlanilha::Rede(format!("HTTP {status}: {curto}")));
        }
        resp.json::<PlanilhaApiResp>()
            .await
            .map_err(|e| ErroPlanilha::Rede(format!("JSON inválido: {e}")))
    }
}

fn remover_acentos_maiusculo(s: &str) -> String {
    let clean: String = s
        .chars()
        .map(|c| match c {
            'Á' | 'À' | 'Â' | 'Ã' | 'Ä' | 'á' | 'à' | 'â' | 'ã' | 'ä' => 'A',
            'É' | 'È' | 'Ê' | 'Ë' | 'é' | 'è' | 'ê' | 'ë' => 'E',
            'Í' | 'Ì' | 'Î' | 'Ï' | 'í' | 'ì' | 'î' | 'ï' => 'I',
            'Ó' | 'Ò' | 'Ô' | 'Õ' | 'Ö' | 'ó' | 'ò' | 'ô' | 'õ' | 'ö' => 'O',
            'Ú' | 'Ù' | 'Û' | 'Ü' | 'ú' | 'ù' | 'û' | 'ü' => 'U',
            'Ç' | 'ç' => 'C',
            outro => outro,
        })
        .collect();
    clean.to_uppercase().split_whitespace().collect::<Vec<_>>().join(" ")
}

/// Interpreta a data do bloco `DIA:` (ex.: `"13-12-2027 - 2ª FEIRA"`, `"16/12/2026"`, `"16.12"`).
pub fn interpretar_data_dia_bloco(dia_bloco: &str, ano_padrao: i32) -> Option<NaiveDate> {
    let txt = dia_bloco.trim();
    if txt.is_empty() {
        return None;
    }
    let re_iso = Regex::new(r"\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b").unwrap();
    if let Some(cap) = re_iso.captures(txt) {
        let a = cap[1].parse::<i32>().ok()?;
        let m = cap[2].parse::<u32>().ok()?;
        let d = cap[3].parse::<u32>().ok()?;
        if let Some(data) = NaiveDate::from_ymd_opt(a, m, d) {
            return Some(data);
        }
    }
    let re_dmy = Regex::new(r"\b(\d{1,2})[-/.](\d{1,2})[-/.](20\d{2}|\d{2})\b").unwrap();
    if let Some(cap) = re_dmy.captures(txt) {
        let d = cap[1].parse::<u32>().ok()?;
        let m = cap[2].parse::<u32>().ok()?;
        let bruto_ano = cap[3].parse::<i32>().ok()?;
        let a = if bruto_ano < 100 { 2000 + bruto_ano } else { bruto_ano };
        if let Some(data) = NaiveDate::from_ymd_opt(a, m, d) {
            return Some(data);
        }
    }
    let re_dm = Regex::new(r"\b(\d{1,2})[./-](\d{1,2})\b").unwrap();
    if let Some(cap) = re_dm.captures(txt) {
        let d = cap[1].parse::<u32>().ok()?;
        let m = cap[2].parse::<u32>().ok()?;
        return NaiveDate::from_ymd_opt(ano_padrao, m, d);
    }
    None
}

/// Infere o ano principal de um título como `"RECTIFICAÇÃO DE MEDIDAS 2027"`.
pub fn inferir_ano_planilha(titulo_planilha: &str, hoje: NaiveDate) -> i32 {
    let re_ano = Regex::new(r"\b(20\d{2})\b").unwrap();
    re_ano
        .captures(titulo_planilha)
        .and_then(|c| c[1].parse::<i32>().ok())
        .unwrap_or(hoje.year())
}

/// Seleciona apenas abas semanais atuais ou futuras (`data_fim >= hoje`), ignorando `MODELO`.
pub fn selecionar_abas_atuais_e_futuras(
    abas: &[String],
    titulo_planilha: &str,
    hoje: NaiveDate,
) -> Vec<String> {
    let ano_base = inferir_ano_planilha(titulo_planilha, hoje);
    let re_intervalo = Regex::new(r"(\d{1,2})[./](\d{1,2})\s*[Aa\-–]\s*(\d{1,2})[./](\d{1,2})").unwrap();

    let mut candidatas_validas = Vec::new();
    let mut reconheceu_algum_intervalo = false;

    for aba in abas {
        if aba.trim().eq_ignore_ascii_case("MODELO") {
            continue;
        }
        if let Some(cap) = re_intervalo.captures(aba) {
            reconheceu_algum_intervalo = true;
            let (Ok(d1), Ok(m1), Ok(d2), Ok(m2)) = (
                cap[1].parse::<u32>(),
                cap[2].parse::<u32>(),
                cap[3].parse::<u32>(),
                cap[4].parse::<u32>(),
            ) else {
                continue;
            };
            let ano_fim = if m2 < m1 || (m2 == m1 && d2 < d1) {
                ano_base + 1
            } else {
                ano_base
            };
            if let Some(fim) = NaiveDate::from_ymd_opt(ano_fim, m2, d2) {
                if fim >= hoje {
                    candidatas_validas.push(aba.clone());
                }
            }
        }
    }

    if reconheceu_algum_intervalo {
        candidatas_validas.truncate(6);
        return candidatas_validas;
    }

    abas.iter()
        .filter(|a| !a.trim().eq_ignore_ascii_case("MODELO"))
        .take(3)
        .cloned()
        .collect()
}

/// Estados permitidos para importação de agenda pela planilha.
pub fn estado_agenda_permitido(estado: &str) -> bool {
    matches!(
        remover_acentos_maiusculo(estado).as_str(),
        "AGENDADO COM O CLIENTE"
            | "AGENDADA COM O CLIENTE"
            | "POR AGENDAR COM O CLIENTE"
            | "AGENDADO C/ CLIENTE"
            | "POR AGENDAR C/ CLIENTE"
            | "AGENDADO C/ O CLIENTE"
            | "POR AGENDAR C/ O CLIENTE"
    )
}

/// Verifica se o técnico da linha corresponde exatamente ou por palavra inteira ao técnico escolhido em Opções.
pub fn tecnico_corresponde(tecnico_linha: &str, tecnico_filtro: &str) -> bool {
    let filtro_norm = remover_acentos_maiusculo(tecnico_filtro);
    if filtro_norm.is_empty() {
        return false;
    }
    let linha_norm = remover_acentos_maiusculo(tecnico_linha);
    if linha_norm.is_empty() {
        return false;
    }
    if linha_norm == filtro_norm {
        return true;
    }
    let sep = |c: char| {
        c.is_whitespace() || matches!(c, '/' | '-' | ',' | ';' | '&' | '+' | '(' | ')')
    };
    let tokens_linha: Vec<&str> = linha_norm.split(sep).filter(|t| !t.is_empty()).collect();
    let tokens_filtro: Vec<&str> = filtro_norm.split(sep).filter(|t| !t.is_empty()).collect();
    !tokens_filtro.is_empty() && tokens_filtro.iter().all(|tf| tokens_linha.contains(tf))
}

/// Filtra somente obras de hoje em diante (`data >= hoje`), do técnico escolhido e em estado de agendamento.
pub fn filtrar_linhas_agenda(
    linhas: &[LinhaObraPlanilha],
    hoje: NaiveDate,
    tecnico_filtro: &str,
    ano_padrao: i32,
) -> Vec<LinhaObraPlanilha> {
    if tecnico_filtro.trim().is_empty() {
        return Vec::new();
    }
    linhas
        .iter()
        .filter(|l| {
            let Some(data) = interpretar_data_dia_bloco(&l.dia_bloco, ano_padrao) else {
                return false;
            };
            data >= hoje
                && tecnico_corresponde(&l.tecnico, tecnico_filtro)
                && estado_agenda_permitido(&l.estado)
        })
        .cloned()
        .collect()
}

fn decodificar_percentual_utf8(bruto: &str) -> String {
    let bytes = bruto.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let Ok(hex) = std::str::from_utf8(&bytes[i + 1..i + 3]) {
                if let Ok(b) = u8::from_str_radix(hex, 16) {
                    out.push(b);
                    i += 3;
                    continue;
                }
            }
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).to_string()
}

fn extrair_nome_content_disposition(header: Option<&str>) -> Option<String> {
    let raw = header?;
    if let Some((_, resto)) = raw.split_once("filename*=") {
        let val = resto.split(';').next().unwrap_or("").trim().trim_matches('"');
        let sem_enc = val.split_once("''").map(|(_, r)| r).unwrap_or(val);
        let dec = decodificar_percentual_utf8(sem_enc);
        let limpo = dec.trim().strip_suffix(".xlsx").unwrap_or(dec.trim()).trim().to_string();
        if !limpo.is_empty() {
            return Some(limpo);
        }
    }
    if let Some((_, resto)) = raw.split_once("filename=") {
        let val = resto.split(';').next().unwrap_or("").trim().trim_matches('"').trim();
        let limpo = val.strip_suffix(".xlsx").unwrap_or(val).trim().to_string();
        if !limpo.is_empty() {
            return Some(limpo);
        }
    }
    None
}

/// Baixa uma planilha Google Sheets compartilhada com "Qualquer pessoa com o link" em formato XLSX
/// (somente leitura, sem cookies, sem cabeçalho `Authorization`, máx. 5 redirecionamentos HTTPS e 25 MB).
pub async fn baixar_xlsx_publico(spreadsheet_id: &str) -> Result<(Option<String>, Vec<u8>), ErroPlanilha> {
    const LIMITE_BYTES: usize = 25 * 1024 * 1024;
    let id_limpo = spreadsheet_id.trim();
    if id_limpo.len() < 10
        || !id_limpo
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_')
    {
        return Err(ErroPlanilha::Rede("ID de planilha inválido.".into()));
    }

    let url = format!("https://docs.google.com/spreadsheets/d/{id_limpo}/export?format=xlsx");
    let http = Client::builder()
        .redirect(reqwest::redirect::Policy::limited(5))
        .timeout(Duration::from_secs(30))
        .build()
        .map_err(|e| ErroPlanilha::Rede(e.to_string()))?;

    let resp = http
        .get(&url)
        .send()
        .await
        .map_err(|e| ErroPlanilha::Rede(e.to_string()))?;

    if resp.url().scheme() != "https" {
        return Err(ErroPlanilha::SemAcesso);
    }
    if resp
        .url()
        .host_str()
        .is_some_and(|h| h.eq_ignore_ascii_case("accounts.google.com"))
    {
        return Err(ErroPlanilha::SemAcesso);
    }

    let status = resp.status().as_u16();
    if matches!(status, 401 | 403 | 404) {
        return Err(ErroPlanilha::SemAcesso);
    }
    if status >= 400 {
        return Err(ErroPlanilha::Rede(format!("HTTP {status} ao exportar planilha.")));
    }

    if let Some(len) = resp.content_length() {
        if len as usize > LIMITE_BYTES {
            return Err(ErroPlanilha::Rede("Planilha excede o limite máximo de 25 MB.".into()));
        }
    }

    let titulo = extrair_nome_content_disposition(
        resp.headers()
            .get(reqwest::header::CONTENT_DISPOSITION)
            .and_then(|v| v.to_str().ok()),
    );
    let bytes = resp
        .bytes()
        .await
        .map_err(|e| ErroPlanilha::Rede(e.to_string()))?;

    if bytes.len() > LIMITE_BYTES {
        return Err(ErroPlanilha::Rede("Planilha excede o limite máximo de 25 MB.".into()));
    }
    if bytes.len() < 4 || &bytes[0..4] != b"PK\x03\x04" {
        return Err(ErroPlanilha::SemAcesso);
    }
    Ok((titulo, bytes.to_vec()))
}

fn normalizar_chave_texto(s: &str) -> String {
    let sem_acento: String = s
        .trim()
        .chars()
        .map(|c| match c {
            'Á' | 'À' | 'Â' | 'Ã' | 'Ä' | 'á' | 'à' | 'â' | 'ã' | 'ä' => 'A',
            'É' | 'È' | 'Ê' | 'Ë' | 'é' | 'è' | 'ê' | 'ë' => 'E',
            'Í' | 'Ì' | 'Î' | 'Ï' | 'í' | 'ì' | 'î' | 'ï' => 'I',
            'Ó' | 'Ò' | 'Ô' | 'Õ' | 'Ö' | 'ó' | 'ò' | 'ô' | 'õ' | 'ö' => 'O',
            'Ú' | 'Ù' | 'Û' | 'Ü' | 'ú' | 'ù' | 'û' | 'ü' => 'U',
            'Ç' | 'ç' => 'C',
            outro => outro,
        })
        .collect();
    sem_acento
        .to_uppercase()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

/// Chave canônica para deduplicar uma obra importada de planilha entre PC e Android.
/// Espelha `SpreadsheetReader.chaveCanonicaPlanilha` no Android.
pub fn chave_canonica_planilha(
    spreadsheet_id: &str,
    fo: &str,
    cliente: &str,
    data_visita: &str,
) -> String {
    let sp = spreadsheet_id.trim();
    let fo_n = normalizar_chave_texto(fo);
    let cli_n = normalizar_chave_texto(cliente);
    if !fo_n.is_empty() {
        format!("{sp}|{fo_n}|{cli_n}")
    } else {
        let data_n = normalizar_chave_texto(data_visita);
        format!("{sp}||{cli_n}|{data_n}")
    }
}

/// ID determinístico (`sheet-<24 hex SHA-256>`) para que qualquer aparelho reconheça
/// que uma obra importada da planilha é a mesma obra ao sincronizar no Google Drive.
pub fn id_deterministico_planilha(
    spreadsheet_id: &str,
    fo: &str,
    cliente: &str,
    data_visita: &str,
) -> String {
    let chave = chave_canonica_planilha(spreadsheet_id, fo, cliente, data_visita);
    let hash = Sha256::digest(chave.as_bytes());
    let hex: String = hash.iter().take(12).map(|b| format!("{b:02x}")).collect();
    format!("sheet-{hex}")
}

#[cfg(test)]
mod testes_link_pasta {
    use super::link_pasta_drive;

    #[test]
    fn aceita_so_pasta_do_google_drive_em_https() {
        let ok = "https://drive.google.com/drive/folders/1AbC_dEf-123?usp=sharing";
        assert_eq!(link_pasta_drive(ok).as_deref(), Some(ok));
        assert!(link_pasta_drive("  https://drive.google.com/drive/folders/x  ").is_some());
        assert!(link_pasta_drive("https://docs.google.com/document/d/abc").is_some());
    }

    #[test]
    fn recusa_link_estranho_de_proposito() {
        for ruim in [
            "",
            "   ",
            "http://drive.google.com/drive/folders/x",
            "https://drive.google.com.exemplo.net/drive/folders/x",
            "https://exemplo.net/drive.google.com",
            "https://usuario:senha@drive.google.com/drive/folders/x",
            "javascript:alert(1)",
            "file:///C:/Windows",
            "drive.google.com/drive/folders/x",
            "https://maps.google.com/?q=38.7,-9.1",
        ] {
            assert_eq!(link_pasta_drive(ruim), None, "{ruim}");
        }
    }
}
