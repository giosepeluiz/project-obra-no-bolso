//! Leitor de planilha Google Sheets estritamente somente leitura (`especificacao/06-PLANILHA.md`),
//! opcional nas Configurações, suportando múltiplas planilhas e extração segura de coordenadas `T-033`.

use std::collections::HashMap;
use std::time::Duration;

use regex::Regex;
use reqwest::Client;
use serde::{Deserialize, Serialize};
use thiserror::Error;
use url::Url;

use crate::regras::coordenadas::{extrair_coordenadas, ResultadoExtracao};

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
    "PREVISAO DE ENTREGA",
    "NOTA 1",
    "NOTA 2",
];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TipoNotaPlanilha {
    Nota,
    SolicitarCliente,
    Alerta,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct NotaPlanilha {
    pub tipo: TipoNotaPlanilha,
    pub texto: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LinhaObraPlanilha {
    pub aba: String,
    pub linha_numero: usize,
    pub dia_bloco: String,
    pub fo: String,
    pub cliente: String,
    pub hora_visita: Option<String>,
    pub orc: String,
    pub material: String,
    pub espessura: String,
    pub pormenores: String,
    pub link_pasta_planilha: Option<String>,
    pub placa_do_cliente: bool,
    pub lava_loica_do_cliente: bool,
    pub instalacao: String,
    pub medida_corte: String,
    pub tomada: String,
    pub tecnico: String,
    pub estado: String,
    pub telefone: String,
    pub contato: String,
    pub morada: String,
    pub apartamento_negrito: Option<String>,
    pub link_morada: Option<String>,
    pub lat_prevista: Option<f64>,
    pub lon_prevista: Option<f64>,
    pub previsao_entrega: String,
    pub notas: Vec<NotaPlanilha>,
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
        "CONTACTO TELEFONICO" | "CONTATO TELEFONICO" => "TELEFONE".to_string(),
        "MENSAGEM 1" => "NOTA 1".to_string(),
        "MENSAGEM 2" => "NOTA 2".to_string(),
        "OBS" => "PORMENORES".to_string(),
        "LAVA-LOICA" | "LAVA LOICA" | "LAVA LOICAS" => "LAVA-LOICAS".to_string(),
        _ => compact,
    }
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

    let re_hora = Regex::new(r"\((\d{1,2})H(\d{2})?\)").unwrap();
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

        let (cliente, hora_visita) = separar_cliente_e_hora(&cliente_bruto, &re_hora);
        let (telefone, contato) = separar_telefone_e_contato(&ler("TELEFONE"));

        let link_pasta_planilha = mapa
            .get("LINK")
            .and_then(|&i| row.values.get(i))
            .and_then(extrair_link_seguro);

        let morada_cell = mapa.get("MORADA").and_then(|&i| row.values.get(i));
        let morada = ler("MORADA");
        let link_morada = morada_cell.and_then(extrair_link_seguro);
        let (lat_prevista, lon_prevista) = link_morada
            .as_deref()
            .and_then(|l| match extrair_coordenadas(l) {
                Ok(ResultadoExtracao::Coordenadas { par, .. }) => Some((Some(par.lat), Some(par.lng))),
                _ => None,
            })
            .unwrap_or((None, None));
        let apartamento_negrito = morada_cell.and_then(extrair_trecho_negrito);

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
            pormenores: ler("PORMENORES"),
            link_pasta_planilha,
            placa_do_cliente: ler("PLACA").eq_ignore_ascii_case("OBRA"),
            lava_loica_do_cliente: ler("LAVA-LOICAS").eq_ignore_ascii_case("OBRA"),
            instalacao: ler("INSTALACAO"),
            medida_corte: ler("MEDIDA DE CORTE"),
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

fn separar_cliente_e_hora(bruto: &str, re_hora: &Regex) -> (String, Option<String>) {
    if let Some(cap) = re_hora.captures(bruto) {
        let h = &cap[1];
        let m = cap.get(2).map(|x| x.as_str()).unwrap_or("00");
        let hora = format!("{:02}:{m}", h.parse::<u8>().unwrap_or(0));
        let cliente = re_hora.replace_all(bruto, "").trim().to_string();
        return (cliente, Some(hora));
    }
    (bruto.trim().to_string(), None)
}

fn separar_telefone_e_contato(bruto: &str) -> (String, String) {
    let mut linhas = bruto.lines().map(str::trim).filter(|l| !l.is_empty());
    let tel = linhas.next().unwrap_or("").to_string();
    let contato = linhas.collect::<Vec<_>>().join(" ");
    (tel, contato)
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

    pub async fn ler_aba(
        &self,
        spreadsheet_id: &str,
        aba: &str,
        token: &str,
    ) -> Result<PlanilhaApiResp, ErroPlanilha> {
        let url = format!(
            "{}/spreadsheets/{spreadsheet_id}",
            self.base_url.trim_end_matches('/')
        );
        let resp = self
            .http
            .get(&url)
            .bearer_auth(token)
            .query(&[
                ("includeGridData", "true"),
                ("ranges", aba),
                (
                    "fields",
                    "sheets(properties.title,data.rowData.values(formattedValue,hyperlink,textFormatRuns,chipRuns,userEnteredFormat.textFormat))",
                ),
            ])
            .send()
            .await
            .map_err(|e| ErroPlanilha::Rede(e.to_string()))?;

        let status = resp.status().as_u16();
        if status == 403 || status == 404 {
            return Err(ErroPlanilha::SemAcesso);
        }
        if status >= 400 {
            return Err(ErroPlanilha::Rede(format!("HTTP {status}")));
        }
        resp.json::<PlanilhaApiResp>()
            .await
            .map_err(|e| ErroPlanilha::Rede(format!("JSON inválido: {e}")))
    }
}
