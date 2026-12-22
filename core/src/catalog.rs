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
    #[serde(rename = "brand", alias = "marca")]
    pub marca: String,
    #[serde(rename = "model", alias = "modelo")]
    pub modelo: String,
    #[serde(rename = "reference", alias = "referencia")]
    pub referencia: String,
    /** Categoria da base: hobs, sinks… */
    #[serde(rename = "category", alias = "categoria")]
    pub categoria: String,
    /** Medida de corte em cm; nos inferiores sem cota oficial, a interna. */
    #[serde(rename = "cutout", alias = "medida", alias = "medidaCorte", alias = "cutoutSize")]
    pub medida: String,
    /** superior, inferior, encastre… */
    #[serde(rename = "type", alias = "tipo", alias = "instalacao", alias = "installation")]
    pub tipo: String,
    #[serde(rename = "info", alias = "notes", alias = "observacao", alias = "observacoes")]
    pub info: String,
}

/// Endereço da API de encastres (Apps Script, só leitura) com a chave na consulta.
/// A URL e a chave vêm do build (`config/google.local.toml`), nunca do código.
/// Só aceita HTTPS em `script.google.com`; a chave é codificada (pode ter `#`, `&`…).
pub fn url_api(url: &str, chave: &str) -> Result<String, String> {
    let mut u = url::Url::parse(url.trim()).map_err(|_| "Endereço da base de encastres inválido.".to_string())?;
    if u.scheme() != "https" || u.host_str() != Some("script.google.com") || !u.path().ends_with("/exec") {
        return Err("Endereço da base de encastres fora do permitido.".into());
    }
    if chave.trim().is_empty() {
        return Err("Chave da base de encastres em falta.".into());
    }
    u.query_pairs_mut().clear().append_pair("key", chave.trim());
    Ok(u.into())
}
const MAX_INFO: usize = 1000;

/// Resposta de erro da API (`{"error":"unauthorized"}`), que vem com HTTP 200.
#[derive(Deserialize)]
struct ErroApi {
    error: String,
}

#[derive(Deserialize)]
struct Base {
    categories: std::collections::BTreeMap<String, std::collections::BTreeMap<String, Vec<ModeloBase>>>,
}

#[derive(Deserialize)]
struct ModeloBase {
    model: String,
    reference: Option<String>,
    internal_dimensions: Option<String>,
    cutout: Option<String>,
    r#type: Option<String>,
    info: Option<String>,
}

fn curto(s: &str, max: usize) -> String {
    s.trim().chars().filter(|c| !c.is_control()).take(max).collect()
}

/// Lê o JSON `categories → categoria → marca → [modelos]`. Tudo é limitado em tamanho.
pub fn ler_base(texto: &str) -> Result<Vec<ItemCatalogo>, String> {
    if texto.len() > MAX_BYTES {
        return Err("A base é grande demais (máximo 5 MB).".into());
    }
    let limpo = texto.trim_start_matches('\u{feff}');
    if let Ok(e) = serde_json::from_str::<ErroApi>(limpo) {
        return Err(if e.error == "unauthorized" {
            "A base de encastres recusou o acesso (chave inválida).".into()
        } else {
            format!("A base de encastres respondeu com erro: {}", curto(&e.error, 80))
        });
    }
    let base: Base = serde_json::from_str(limpo).map_err(|_| "A base de encastres está mal formada.".to_string())?;
    let mut itens = Vec::new();
    for (categoria, marcas) in base.categories {
        for (marca, modelos) in marcas {
            for m in modelos {
                let tipo = curto(m.r#type.as_deref().unwrap_or(""), MAX_CAMPO);
                let interna = m.internal_dimensions.filter(|_| tipo == "inferior");
                let medida = m.cutout.filter(|c| !c.trim().is_empty()).or(interna);
                itens.push(ItemCatalogo {
                    marca: curto(&marca, MAX_CAMPO),
                    modelo: curto(&m.model, MAX_CAMPO),
                    referencia: curto(m.reference.as_deref().unwrap_or(""), MAX_CAMPO),
                    categoria: curto(&categoria, MAX_CAMPO),
                    medida: curto(medida.as_deref().unwrap_or(""), MAX_CAMPO),
                    tipo,
                    info: curto(m.info.as_deref().unwrap_or(""), MAX_INFO),
                });
            }
        }
    }
    itens.retain(|i| !i.modelo.is_empty());
    itens.truncate(MAX_ITENS);
    if itens.is_empty() {
        return Err("A base de encastres veio vazia.".into());
    }
    Ok(itens)
}

/// Descarrega a base por HTTPS, só de endereços do Google e com limite de tamanho.
pub async fn descarregar(url: &str) -> Result<String, String> {
    let falha = |_| "Não foi possível descarregar a base. Verifique a internet.".to_string();
    let cliente = reqwest::Client::builder()
        .https_only(true)
        .timeout(std::time::Duration::from_secs(30))
        .redirect(reqwest::redirect::Policy::custom(|t| {
            let google = t.url().host_str().is_some_and(|h| h.ends_with(".google.com") || h.ends_with(".googleusercontent.com"));
            if google && t.previous().len() < 5 { t.follow() } else { t.stop() }
        }))
        .build()
        .map_err(falha)?;
    let mut resposta = cliente.get(url).send().await.and_then(|r| r.error_for_status()).map_err(falha)?;
    let mut bytes = Vec::new();
    while let Some(parte) = resposta.chunk().await.map_err(falha)? {
        bytes.extend_from_slice(&parte);
        if bytes.len() > MAX_BYTES {
            return Err("A base é grande demais (máximo 5 MB).".into());
        }
    }
    String::from_utf8(bytes).map_err(|_| "A base não é um texto válido.".to_string())
}

impl ItemCatalogo {
    pub fn nome(&self) -> String {
        format!("{} {}", self.marca, self.modelo).trim().to_string()
    }
}

/// Normaliza categorias vindas em qualquer um dos 4 idiomas para as categorias canônicas do catálogo.
pub fn normalizar_categoria_catalogo(cat: &str) -> String {
    let limpo = cat.trim().to_lowercase();
    match limpo.as_str() {
        "" => String::new(),
        "hobs" | "placa" | "placas" | "placa / fogão" | "hob" | "cooktop" | "vitrocerámica" => "hobs".into(),
        "sinks" | "lava-loica" | "lava-loiça" | "lava-loicas" | "lava-loiças" | "pia" | "fregadero" | "sink" | "lava_loica" => "sinks".into(),
        "laundry_sinks" | "tanque" | "tanques" | "laundry sink" | "lavadero" => "laundry_sinks".into(),
        "washbasins" | "lavatorio-wc" | "lavatório" | "lavatório wc" | "washbasin" | "lavabo" | "cuba" => "washbasins".into(),
        "fireplaces" | "lareira" | "lareiras" | "fireplace" | "chimenea" => "fireplaces".into(),
        "sockets" | "tomada-bancada" | "tomada" | "tomadas" | "tomada de bancada" | "socket" | "enchufe" => "sockets".into(),
        "faucets" | "torneira" | "torneiras" | "faucet" | "tap" | "taps" | "grifo" | "grifos" => "faucets".into(),
        _ => curto(&limpo, MAX_CAMPO),
    }
}

/// Normaliza cada campo e preenche categoria/medida/tipo com segurança.
pub fn higienizar_item_catalogo(item: ItemCatalogo) -> ItemCatalogo {
    ItemCatalogo {
        marca: curto(&item.marca, MAX_CAMPO),
        modelo: curto(&item.modelo, MAX_CAMPO),
        referencia: curto(&item.referencia, MAX_CAMPO),
        categoria: normalizar_categoria_catalogo(&item.categoria),
        medida: curto(&item.medida, MAX_CAMPO),
        tipo: curto(&item.tipo, MAX_CAMPO).to_lowercase(),
        info: curto(&item.info, MAX_INFO),
    }
}

/// Soma dois catálogos sem apagar o oficial; em colisão `(categoria, marca, modelo)`, mantém a versão mais rica/personalizada.
pub fn mesclar_catalogos(oficial: &[ItemCatalogo], personalizado: &[ItemCatalogo]) -> Vec<ItemCatalogo> {
    let mut mapa: std::collections::HashMap<(String, String, String), usize> = std::collections::HashMap::new();
    let mut saida = Vec::with_capacity(oficial.len() + personalizado.len());
    let chave = |i: &ItemCatalogo| {
        (
            i.categoria.trim().to_lowercase(),
            i.marca.trim().to_lowercase(),
            i.modelo.trim().to_lowercase(),
        )
    };
    for item in oficial {
        if item.modelo.trim().is_empty() {
            continue;
        }
        let k = chave(item);
        if let std::collections::hash_map::Entry::Vacant(v) = mapa.entry(k) {
            v.insert(saida.len());
            saida.push(item.clone());
        }
    }
    for item in personalizado {
        if item.modelo.trim().is_empty() {
            continue;
        }
        let k = chave(item);
        if let Some(&idx) = mapa.get(&k) {
            saida[idx] = item.clone();
        } else {
            mapa.insert(k, saida.len());
            saida.push(item.clone());
        }
    }
    saida.truncate(MAX_ITENS);
    saida
}

/// Cabeçalhos do modelo de equipamentos no idioma escolhido (`category, brand, model, reference, cutout, type, info`).
pub fn cabecalhos_exemplo_catalogo(idioma: &str) -> [&'static str; 7] {
    match idioma {
        "en-GB" | "en" => ["Category", "Brand", "Model", "Reference", "Cutout (cm)", "Installation", "Notes"],
        "es-ES" | "es" => ["Categoría", "Marca", "Modelo", "Referencia", "Corte (cm)", "Instalación", "Notas"],
        "pt-PT" => ["Categoria", "Marca", "Modelo", "Referência", "Corte (cm)", "Instalação", "Notas"],
        _ => ["Categoria", "Marca", "Modelo", "Referência", "Medida de corte (cm)", "Instalação", "Observações"],
    }
}

/// Linhas de exemplo no idioma da aplicação (usadas nos arquivos modelo JSON e Excel).
pub fn itens_exemplo_catalogo(idioma: &str) -> Vec<ItemCatalogo> {
    match idioma {
        "en-GB" | "en" => vec![
            ItemCatalogo {
                categoria: "hobs".into(),
                marca: "Bosch".into(),
                modelo: "PIE631FB1E".into(),
                referencia: "EX-001".into(),
                medida: "56x49".into(),
                tipo: "superior".into(),
                info: "Induction hob example (dimensions in cm)".into(),
            },
            ItemCatalogo {
                categoria: "sinks".into(),
                marca: "Franke".into(),
                modelo: "MRX 210-50".into(),
                referencia: "EX-002".into(),
                medida: "50x40".into(),
                tipo: "inferior".into(),
                info: "Undermount sink example".into(),
            },
            ItemCatalogo {
                categoria: "sockets".into(),
                marca: "Evoline".into(),
                modelo: "BackFlip USB-C".into(),
                referencia: "EX-003".into(),
                medida: "21.5x8.8".into(),
                tipo: "à face".into(),
                info: "Flush worktop socket example".into(),
            },
        ],
        "es-ES" | "es" => vec![
            ItemCatalogo {
                categoria: "hobs".into(),
                marca: "Bosch".into(),
                modelo: "PIE631FB1E".into(),
                referencia: "EJ-001".into(),
                medida: "56x49".into(),
                tipo: "superior".into(),
                info: "Ejemplo de placa de inducción (medidas en cm)".into(),
            },
            ItemCatalogo {
                categoria: "sinks".into(),
                marca: "Franke".into(),
                modelo: "MRX 210-50".into(),
                referencia: "EJ-002".into(),
                medida: "50x40".into(),
                tipo: "inferior".into(),
                info: "Ejemplo de fregadero bajo encimera".into(),
            },
            ItemCatalogo {
                categoria: "sockets".into(),
                marca: "Evoline".into(),
                modelo: "BackFlip USB-C".into(),
                referencia: "EJ-003".into(),
                medida: "21.5x8.8".into(),
                tipo: "à face".into(),
                info: "Ejemplo de enchufe enrasado de encimera".into(),
            },
        ],
        "pt-PT" => vec![
            ItemCatalogo {
                categoria: "hobs".into(),
                marca: "Bosch".into(),
                modelo: "PIE631FB1E".into(),
                referencia: "EX-001".into(),
                medida: "56x49".into(),
                tipo: "superior".into(),
                info: "Exemplo de placa de indução (medidas em cm)".into(),
            },
            ItemCatalogo {
                categoria: "sinks".into(),
                marca: "Franke".into(),
                modelo: "MRX 210-50".into(),
                referencia: "EX-002".into(),
                medida: "50x40".into(),
                tipo: "inferior".into(),
                info: "Exemplo de lava-loiça inferior".into(),
            },
            ItemCatalogo {
                categoria: "sockets".into(),
                marca: "Evoline".into(),
                modelo: "BackFlip USB-C".into(),
                referencia: "EX-003".into(),
                medida: "21.5x8.8".into(),
                tipo: "à face".into(),
                info: "Exemplo de tomada à face".into(),
            },
        ],
        _ => vec![
            ItemCatalogo {
                categoria: "hobs".into(),
                marca: "Bosch".into(),
                modelo: "PIE631FB1E".into(),
                referencia: "EX-001".into(),
                medida: "56x49".into(),
                tipo: "superior".into(),
                info: "Exemplo de placa/cooktop (medidas em cm)".into(),
            },
            ItemCatalogo {
                categoria: "sinks".into(),
                marca: "Franke".into(),
                modelo: "MRX 210-50".into(),
                referencia: "EX-002".into(),
                medida: "50x40".into(),
                tipo: "inferior".into(),
                info: "Exemplo de cuba/lava-louça embutida".into(),
            },
            ItemCatalogo {
                categoria: "sockets".into(),
                marca: "Evoline".into(),
                modelo: "BackFlip USB-C".into(),
                referencia: "EX-003".into(),
                medida: "21.5x8.8".into(),
                tipo: "à face".into(),
                info: "Exemplo de tomada de bancada à face".into(),
            },
        ],
    }
}

/// Gera arquivo JSON de exemplo no idioma atual (com chaves localizadas reconhecidas pela importação).
pub fn gerar_exemplo_json(idioma: &str) -> String {
    let exemplos = itens_exemplo_catalogo(idioma);
    let objetos: Vec<serde_json::Value> = exemplos
        .into_iter()
        .map(|i| match idioma {
            "en-GB" | "en" => serde_json::json!({
                "category": i.categoria,
                "brand": i.marca,
                "model": i.modelo,
                "reference": i.referencia,
                "cutout": i.medida,
                "type": i.tipo,
                "info": i.info,
            }),
            "es-ES" | "es" => serde_json::json!({
                "categoria": i.categoria,
                "marca": i.marca,
                "modelo": i.modelo,
                "referencia": i.referencia,
                "medida": i.medida,
                "instalacao": i.tipo,
                "observacao": i.info,
            }),
            _ => serde_json::json!({
                "categoria": i.categoria,
                "marca": i.marca,
                "modelo": i.modelo,
                "referencia": i.referencia,
                "medidaCorte": i.medida,
                "instalacao": i.tipo,
                "observacao": i.info,
            }),
        })
        .collect();
    serde_json::to_string_pretty(&objetos).unwrap_or_else(|_| "[]".into())
}

fn sem_acentos_minusculo(s: &str) -> String {
    s.chars()
        .flat_map(char::to_lowercase)
        .map(|c| match c {
            'á' | 'à' | 'â' | 'ã' | 'ä' => 'a',
            'é' | 'è' | 'ê' | 'ë' => 'e',
            'í' | 'ì' | 'î' | 'ï' => 'i',
            'ó' | 'ò' | 'ô' | 'õ' | 'ö' => 'o',
            'ú' | 'ù' | 'û' | 'ü' => 'u',
            'ç' => 'c',
            'ñ' => 'n',
            o => o,
        })
        .filter(|c| c.is_alphanumeric())
        .collect()
}

/// Converte uma tabela (linhas do Excel) em itens. A primeira linha precisa ter os cabeçalhos
/// do arquivo de exemplo, em qualquer um dos 4 idiomas; só `Modelo` é obrigatório.
pub fn itens_de_tabela(linhas: &[Vec<String>]) -> Result<Vec<ItemCatalogo>, String> {
    let cabecalho = linhas.first().ok_or_else(|| "A planilha está vazia.".to_string())?;
    let mut colunas: [Option<usize>; 7] = [None; 7];
    for (i, titulo) in cabecalho.iter().enumerate() {
        let chave = sem_acentos_minusculo(titulo);
        let alvo = match chave.as_str() {
            "category" | "categoria" => 0,
            "brand" | "marca" => 1,
            "model" | "modelo" => 2,
            "reference" | "referencia" | "ref" => 3,
            "cutout" | "cutoutcm" | "medida" | "medidadecorte" | "medidadecortecm" | "corte" | "cortecm" => 4,
            "type" | "tipo" | "installation" | "instalacao" | "instalacion" => 5,
            "info" | "notes" | "notas" | "observacoes" | "observacao" | "observaciones" => 6,
            _ => continue,
        };
        colunas[alvo].get_or_insert(i);
    }
    let Some(col_modelo) = colunas[2] else {
        return Err("Não achei a coluna Modelo (Model) na primeira linha. Baixe o arquivo de exemplo e use os mesmos cabeçalhos.".into());
    };
    let pega = |linha: &Vec<String>, k: usize| -> String {
        colunas[k].and_then(|c| linha.get(c)).cloned().unwrap_or_default()
    };
    let mut itens: Vec<ItemCatalogo> = linhas
        .iter()
        .skip(1)
        .filter(|l| l.get(col_modelo).is_some_and(|m| !m.trim().is_empty()))
        .map(|l| {
            higienizar_item_catalogo(ItemCatalogo {
                categoria: pega(l, 0),
                marca: pega(l, 1),
                modelo: pega(l, 2),
                referencia: pega(l, 3),
                medida: pega(l, 4),
                tipo: pega(l, 5),
                info: pega(l, 6),
            })
        })
        .collect();
    itens.truncate(MAX_ITENS);
    if itens.is_empty() {
        return Err("Nenhum equipamento encontrado. Preencha ao menos a coluna Modelo.".into());
    }
    Ok(itens)
}

/// Aceita JSON (`{"categories": ...}` ou lista de objetos em inglês/português/espanhol) ou CSV `marca;modelo`.
pub fn ler(texto: &str) -> Result<Vec<ItemCatalogo>, String> {
    if texto.len() > MAX_BYTES {
        return Err("A lista é grande demais (máximo 5 MB).".into());
    }
    let texto = texto.trim_start_matches('\u{feff}').trim();
    if texto.starts_with('{') {
        return ler_base(texto);
    }
    let mut itens: Vec<ItemCatalogo> = if texto.starts_with('[') {
        let bruto: Vec<serde_json::Value> =
            serde_json::from_str(texto).map_err(|_| "O JSON da lista está mal formado.".to_string())?;
        let mut parsed = Vec::with_capacity(bruto.len());
        for val in bruto {
            let Some(obj) = val.as_object() else {
                return Err("O JSON da lista está mal formado.".into());
            };
            let pick = |chaves: &[&str]| -> String {
                chaves
                    .iter()
                    .find_map(|k| obj.get(*k).and_then(|v| v.as_str()))
                    .unwrap_or("")
                    .to_string()
            };
            parsed.push(ItemCatalogo {
                categoria: pick(&["category", "categoria", "Category", "Categoria", "Categoría"]),
                marca: pick(&["brand", "marca", "Brand", "Marca"]),
                modelo: pick(&["model", "modelo", "Model", "Modelo"]),
                referencia: pick(&["reference", "referencia", "Reference", "Referência", "Referencia"]),
                medida: pick(&["cutout", "medida", "medidaCorte", "cutoutSize", "Cutout (cm)", "Medida de corte (cm)", "Corte (cm)"]),
                tipo: pick(&["type", "tipo", "instalacao", "installation", "Installation", "Instalação", "Instalación"]),
                info: pick(&["info", "notes", "observacao", "observacoes", "Notes", "Notas", "Observações"]),
            });
        }
        parsed
    } else {
        texto.lines().filter_map(linha_csv).collect()
    };
    itens = itens.into_iter().map(higienizar_item_catalogo).collect();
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
    Some(ItemCatalogo { marca: marca.into(), modelo: modelo.into(), ..Default::default() })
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
            let nome = so_letras_e_numeros(&format!("{} {}", i.nome(), i.referencia));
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
    Some(ItemCatalogo { marca: marca.into(), modelo: modelo.into(), ..Default::default() })
}

/// Equipamento da lista que está escrito na etiqueta, para preencher sem perguntar. Por isso é
/// mais exigente que [`reconhecer`]: o modelo ou a referência tem de aparecer inteiro numa linha,
/// e um código curto ou só de letras (ou de números) só vale com a marca também escrita.
/// Havendo dois equipamentos possíveis, não escolhe. Espelha `Etiqueta` em `core/Catalog.kt`.
pub fn na_lista(lista: &[ItemCatalogo], texto: &str) -> Option<ItemCatalogo> {
    const MAX_PALAVRAS: usize = 6;
    let mut escritos = std::collections::HashSet::new();
    for linha in texto.lines() {
        let partes: Vec<String> = linha.split(|c: char| !c.is_alphanumeric()).filter(|p| !p.is_empty()).map(sem_confusoes).collect();
        for i in 0..partes.len() {
            let mut junto = String::new();
            for p in partes[i..].iter().take(MAX_PALAVRAS) {
                junto.push_str(p);
                escritos.insert(junto.clone());
            }
        }
    }
    let mut melhor: Option<((bool, usize), &ItemCatalogo)> = None;
    let mut empate = false;
    for item in lista {
        let marca = sem_confusoes(&item.marca);
        let com_marca = !marca.is_empty() && escritos.contains(&marca);
        let vale = |codigo: &str, minimo: usize, so_numeros: bool| {
            let k = sem_confusoes(codigo);
            let puro = so_letras_e_numeros(codigo);
            let numero = puro.chars().any(|c| c.is_ascii_digit());
            let letra = puro.chars().any(|c| c.is_alphabetic());
            let forte = k.len() >= minimo && numero && (letra || so_numeros);
            (k.len() >= 3 && escritos.contains(&k) && (forte || com_marca)).then_some(k.len())
        };
        let Some(tamanho) = vale(&item.modelo, 5, false).max(vale(&item.referencia, 7, true)) else { continue };
        let nota = (com_marca, tamanho);
        match &melhor {
            Some((m, _)) if nota < *m => {}
            Some((m, atual)) if nota == *m => empate |= sem_confusoes(&atual.nome()) != sem_confusoes(&item.nome()),
            _ => {
                melhor = Some((nota, item));
                empate = false;
            }
        }
    }
    melhor.filter(|_| !empate).map(|(_, i)| i.clone())
}

#[cfg(test)]
mod testes {
    use super::*;

    #[test]
    fn etiqueta_so_preenche_sozinha_quando_nao_ha_duvida() {
        let i = |marca: &str, modelo: &str, referencia: &str| ItemCatalogo { marca: marca.into(), modelo: modelo.into(), referencia: referencia.into(), ..Default::default() };
        let l = [
            i("Bosch", "PXE651FC1E", ""), i("Teka", "IZC 64", ""), i("Teka", "IZC 64630 MST", "112510019"),
            i("Franke", "Maris", ""), i("Smeg", "S60", ""), i("Fagor", "AB1234", ""), i("Edesa", "AB1234", ""),
        ];
        let acha = |t: &str| na_lista(&l, t).map(|x| x.modelo);
        assert_eq!(acha("BOSCH\nE-Nr. PXE651FC1E/01 FD 9812").as_deref(), Some("PXE651FC1E"));
        // O por 0 e I por 1, como o leitor costuma trocar.
        assert_eq!(acha("E-Nr PXE65IFC1E").as_deref(), Some("PXE651FC1E"));
        assert_eq!(acha("TEKA\nMod: IZC 64630 MST 7400 W").as_deref(), Some("IZC 64630 MST"));
        assert_eq!(acha("Code 112510019").as_deref(), Some("IZC 64630 MST"));
        assert_eq!(acha("Franke\nMaris").as_deref(), Some("Maris"));
        for nada in ["a serra do maris azul", "S60 220V", "XPXE651FC1E9", "PXE651\nFC1E", "AB1234", "", "220-240V 50Hz"] {
            assert_eq!(acha(nada), None, "{nada}");
        }
        assert_eq!(na_lista(&l, "EDESA AB1234").unwrap().marca, "Edesa");
    }

    #[test]
    fn api_de_encastres_monta_url_e_recusa_erros() {
        let u = url_api("https://script.google.com/macros/s/ABC/exec", "#a&b c#").unwrap();
        assert_eq!(u, "https://script.google.com/macros/s/ABC/exec?key=%23a%26b+c%23");
        for mau in ["http://script.google.com/macros/s/ABC/exec", "https://evil.com/macros/s/ABC/exec", "https://script.google.com/macros/s/ABC/dev", "lixo"] {
            assert!(url_api(mau, "k").is_err(), "{mau}");
        }
        assert!(url_api("https://script.google.com/macros/s/ABC/exec", "  ").is_err());
        assert!(ler_base(r#"{"error":"unauthorized"}"#).unwrap_err().contains("chave"));
        assert!(ler_base(r#"{"error":"<b>x</b>"}"#).is_err());
        let com_torneira = r#"{"metadata":{"unit":"cm"},"categories":{"faucets":{"Alkanatur":[{"model":"Grifo","reference":"ACC_005","cutout":"Ø2.5","type":"superior","info":null}]}},"not_found":[]}"#;
        let itens = ler_base(com_torneira).unwrap();
        assert_eq!((itens[0].categoria.as_str(), itens[0].medida.as_str()), ("faucets", "Ø2.5"));
        assert_eq!(normalizar_categoria_catalogo("Torneira"), "faucets");
    }

    #[test]
    fn le_a_base_de_encastres() {
        let json = r#"{"categories":{"sinks":{"IKEA":[
            {"model":"A","reference":"404.946.98","internal_dimensions":"50×40","cutout":"52×42","type":"inferior","info":null},
            {"model":"B","reference":null,"internal_dimensions":"40×40","cutout":null,"type":"inferior","info":"x"},
            {"model":"C","reference":null,"internal_dimensions":"30×30","cutout":null,"type":"superior","info":null}]}}}"#;
        let l = ler(json).unwrap();
        assert_eq!(l.iter().map(|i| i.medida.as_str()).collect::<Vec<_>>(), ["52×42", "40×40", ""]);
        assert_eq!(sugerir(&l, "40494698", 5)[0].modelo, "A");
        for mau in ["<html>entrar</html>", "{}", "{\"categories\":{}}", "{\"categories\":[1]}"] {
            assert!(ler_base(mau).is_err(), "{mau}");
        }
    }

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

    #[test]
    fn tabela_excel_em_qualquer_idioma() {
        let t = vec![
            vec!["Categoría".to_string(), "Marca".into(), "Modelo".into(), "Corte (cm)".into(), "Instalación".into()],
            vec!["hobs".into(), "Bosch".into(), "PXE 631".into(), "56x49".into(), "Superior".into()],
            vec!["".into(), "Sem modelo".into(), "".into()],
        ];
        let itens = itens_de_tabela(&t).unwrap();
        assert_eq!(itens.len(), 1);
        assert_eq!(itens[0].medida, "56x49");
        assert_eq!(itens[0].tipo, "superior");
        assert!(itens_de_tabela(&[vec!["Marca".to_string()]]).is_err());
        assert!(itens_de_tabela(&[]).is_err());
    }
}
