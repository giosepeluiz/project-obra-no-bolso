//! Ponte entre a configuração do PC e o `_CONFIG/preferences.json` do Drive.
//! Guarda neste computador quando cada opção foi mudada (`preferencias_datas.json`) e
//! aplica as opções que chegaram mais novas do Android, sempre validando antes.

use std::collections::BTreeMap;

use obra_core::model::{agora_utc_iso, ChaveConfig, ConfigSincronizada, ItemConferenciaConfig};
#[cfg(test)]
use crate::state::config_padrao_inicial;
use obra_core::preferences::{EntradaPreferencia, CHAVES_SINCRONIZADAS, DATA_NUNCA_MUDADA};
use serde_json::{json, Value};

use crate::state::EstadoApp;

const ARQUIVO_DATAS: &str = "preferencias_datas.json";
const TEMAS: [&str; 3] = ["sistema", "claro", "escuro"];
const FONTES: [&str; 4] = ["pequeno", "medio", "grande", "muito_grande"];
const IDIOMAS: [&str; 4] = ["pt-BR", "pt-PT", "en-GB", "es-ES"];
const DIAS_ARQUIVO_PADRAO: u32 = 2;

/// Valor de cada opção sincronizada no formato do arquivo (`null` = padrão do app).
pub fn valores(cfg: &ConfigSincronizada) -> BTreeMap<&'static str, Value> {
    let opc = |o: &Option<ChaveConfig<u32>>| o.as_ref().map_or(Value::Null, |c| json!(c.valor));
    let mut m = BTreeMap::new();
    m.insert("theme", json!(cfg.tema.valor));
    m.insert("font", json!(cfg.fonte.valor));
    m.insert("language", json!(cfg.idioma.valor));
    m.insert("animations", json!(cfg.animacoes.as_ref().map_or(true, |c| c.valor)));
    m.insert("scheduleTechnician", json!(cfg.tecnico_agenda.valor));
    m.insert("jobCodeLabel", cfg.rotulo_fo.as_ref().map_or(Value::Null, |c| json!(c.valor)));
    m.insert(
        "reviewChecklist",
        cfg.itens_conferencia.as_ref().map_or(Value::Null, |c| serde_json::to_value(&c.valor).unwrap_or(Value::Null)),
    );
    m.insert("syncIntervalMinutes", opc(&cfg.intervalo_sincronia_min));
    m.insert("baseRefreshMinutes", opc(&cfg.intervalo_base_min));
    // 2 dias é o padrão: guardado como `null` nos dois aparelhos.
    m.insert(
        "archiveAfterDays",
        cfg.dias_arquivo.as_ref().filter(|c| c.valor != DIAS_ARQUIVO_PADRAO).map_or(Value::Null, |c| json!(c.valor)),
    );
    m.insert("apartmentOrder", cfg.ordem_apartamentos.as_ref().map_or(Value::Null, |c| json!(c.valor)));
    m
}

fn ler_datas(estado: &EstadoApp) -> BTreeMap<String, String> {
    std::fs::read(estado.dir_dados.join(ARQUIVO_DATAS))
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default()
}

fn gravar_datas(estado: &EstadoApp, datas: &BTreeMap<String, String>) {
    if let Ok(b) = serde_json::to_vec_pretty(datas) {
        let _ = std::fs::write(estado.dir_dados.join(ARQUIVO_DATAS), b);
    }
}

/// Anota agora em cada opção que mudou entre `antes` e `depois` (chamado ao salvar a configuração).
pub fn registrar_mudancas(estado: &EstadoApp, antes: &ConfigSincronizada, depois: &ConfigSincronizada) {
    let (a, d) = (valores(antes), valores(depois));
    let agora = agora_utc_iso();
    let mut datas = ler_datas(estado);
    let mut mudou = false;
    for chave in CHAVES_SINCRONIZADAS {
        if a.get(chave) != d.get(chave) {
            datas.insert(chave.to_string(), agora.clone());
            mudou = true;
        }
    }
    if mudou {
        gravar_datas(estado, &datas);
    }
}

/// Opções deste PC com a data da última mudança. Sem data anotada, vale a da própria
/// configuração (opções que existem desde a instalação) ou "nunca mudada".
pub fn entradas_locais(estado: &EstadoApp, cfg: &ConfigSincronizada) -> BTreeMap<String, EntradaPreferencia> {
    let datas = ler_datas(estado);
    let data_cfg = |chave: &str| -> Option<String> {
        match chave {
            "theme" => Some(cfg.tema.atualizado_em.clone()),
            "font" => Some(cfg.fonte.atualizado_em.clone()),
            "language" => Some(cfg.idioma.atualizado_em.clone()),
            "scheduleTechnician" => Some(cfg.tecnico_agenda.atualizado_em.clone()),
            "animations" => cfg.animacoes.as_ref().map(|c| c.atualizado_em.clone()),
            "jobCodeLabel" => cfg.rotulo_fo.as_ref().map(|c| c.atualizado_em.clone()),
            "reviewChecklist" => cfg.itens_conferencia.as_ref().map(|c| c.atualizado_em.clone()),
            "syncIntervalMinutes" => cfg.intervalo_sincronia_min.as_ref().map(|c| c.atualizado_em.clone()),
            "baseRefreshMinutes" => cfg.intervalo_base_min.as_ref().map(|c| c.atualizado_em.clone()),
            "archiveAfterDays" => cfg.dias_arquivo.as_ref().map(|c| c.atualizado_em.clone()),
            "apartmentOrder" => cfg.ordem_apartamentos.as_ref().map(|c| c.atualizado_em.clone()),
            _ => None,
        }
    };
    valores(cfg)
        .into_iter()
        .map(|(chave, value)| {
            let atualizado_em = datas
                .get(chave)
                .cloned()
                .or_else(|| data_cfg(chave))
                .unwrap_or_else(|| DATA_NUNCA_MUDADA.to_string());
            (chave.to_string(), EntradaPreferencia { value, atualizado_em, atualizado_por: "pc".into() })
        })
        .collect()
}

fn chave_nova<T>(valor: T, e: &EntradaPreferencia, anterior: u64) -> ChaveConfig<T> {
    ChaveConfig {
        valor,
        atualizado_em: e.atualizado_em.clone(),
        atualizado_por: if e.atualizado_por.is_empty() { "android".into() } else { e.atualizado_por.clone() },
        versao: anterior + 1,
    }
}

fn numero(v: &Value) -> Option<u32> {
    v.as_u64().and_then(|n| u32::try_from(n).ok())
}

/// Aplica uma opção vinda do Drive. Devolve `false` (sem mexer em nada) se o valor for inválido.
fn aplicar_uma(cfg: &mut ConfigSincronizada, chave: &str, e: &EntradaPreferencia) -> bool {
    let v = &e.value;
    let texto_de = |lista: &[&str]| v.as_str().filter(|s| lista.contains(s)).map(str::to_string);
    match chave {
        "theme" => texto_de(&TEMAS).map(|s| cfg.tema = chave_nova(s, e, cfg.tema.versao)).is_some(),
        "font" => texto_de(&FONTES).map(|s| cfg.fonte = chave_nova(s, e, cfg.fonte.versao)).is_some(),
        "language" => texto_de(&IDIOMAS).map(|s| cfg.idioma = chave_nova(s, e, cfg.idioma.versao)).is_some(),
        "animations" => v
            .as_bool()
            .map(|b| cfg.animacoes = Some(chave_nova(b, e, cfg.animacoes.as_ref().map_or(0, |c| c.versao))))
            .is_some(),
        "scheduleTechnician" => v
            .as_str()
            .filter(|s| s.chars().count() <= 80)
            .map(|s| cfg.tecnico_agenda = chave_nova(s.trim().to_string(), e, cfg.tecnico_agenda.versao))
            .is_some(),
        "jobCodeLabel" => match v {
            Value::Null => {
                cfg.rotulo_fo = None;
                true
            }
            Value::String(s) => {
                cfg.rotulo_fo = Some(chave_nova(s.clone(), e, cfg.rotulo_fo.as_ref().map_or(0, |c| c.versao)));
                true
            }
            _ => false,
        },
        "reviewChecklist" => match v {
            Value::Null => {
                cfg.itens_conferencia = None;
                true
            }
            _ => serde_json::from_value::<Vec<ItemConferenciaConfig>>(v.clone())
                .map(|lista| {
                    let ant = cfg.itens_conferencia.as_ref().map_or(0, |c| c.versao);
                    cfg.itens_conferencia = Some(chave_nova(lista, e, ant));
                })
                .is_ok(),
        },
        "apartmentOrder" => {
            let ant = cfg.ordem_apartamentos.as_ref().map_or(0, |c| c.versao);
            let nova = texto_de(&crate::commands::ORDENS_APARTAMENTOS).map(|s| chave_nova(s, e, ant));
            let ok = v.is_null() || nova.is_some();
            if ok {
                cfg.ordem_apartamentos = nova;
            }
            ok
        }
        "syncIntervalMinutes" | "baseRefreshMinutes" | "archiveAfterDays" => {
            let alvo = match chave {
                "syncIntervalMinutes" => &mut cfg.intervalo_sincronia_min,
                "baseRefreshMinutes" => &mut cfg.intervalo_base_min,
                _ => &mut cfg.dias_arquivo,
            };
            match v {
                Value::Null => {
                    *alvo = None;
                    true
                }
                _ => numero(v)
                    .map(|n| {
                        let ant = alvo.as_ref().map_or(0, |c| c.versao);
                        *alvo = Some(chave_nova(n, e, ant));
                    })
                    .is_some(),
            }
        }
        _ => false,
    }
}

/// Aplica as opções que chegaram mais novas. Cada uma é validada sozinha com as mesmas
/// regras da tela Personalizar; a inválida é ignorada e não estraga as outras.
pub fn aplicar(
    cfg: &ConfigSincronizada,
    recebidas: &BTreeMap<String, EntradaPreferencia>,
    validar: impl Fn(&ConfigSincronizada) -> bool,
) -> (ConfigSincronizada, Vec<String>) {
    let mut atual = cfg.clone();
    let mut aplicadas = Vec::new();
    for (chave, e) in recebidas {
        let mut teste = atual.clone();
        if aplicar_uma(&mut teste, chave, e) && validar(&teste) {
            atual = teste;
            aplicadas.push(chave.clone());
        }
    }
    (atual, aplicadas)
}

/// Depois de aplicar, as datas locais passam a ser as do Drive (para não "devolver" a mudança).
pub fn anotar_datas_recebidas(estado: &EstadoApp, recebidas: &BTreeMap<String, EntradaPreferencia>, aplicadas: &[String]) {
    let mut datas = ler_datas(estado);
    for chave in aplicadas {
        if let Some(e) = recebidas.get(chave) {
            datas.insert(chave.clone(), e.atualizado_em.clone());
        }
    }
    gravar_datas(estado, &datas);
}

#[cfg(test)]
mod testes {
    use super::*;
    use super::config_padrao_inicial;

    fn e(v: Value) -> EntradaPreferencia {
        EntradaPreferencia { value: v, atualizado_em: "2026-12-19T10:00:00Z".into(), atualizado_por: "android".into() }
    }

    #[test]
    fn aplica_valores_validos_e_recusa_os_invalidos_sem_estragar_os_outros() {
        let cfg = config_padrao_inicial("pc", "2026-12-01T00:00:00Z");
        let mut r = BTreeMap::new();
        r.insert("theme".to_string(), e(json!("escuro")));
        r.insert("font".to_string(), e(json!("gigante"))); // inválido
        r.insert("archiveAfterDays".to_string(), e(json!(7)));
        r.insert("syncIntervalMinutes".to_string(), e(json!(-5))); // inválido
        r.insert("baseRefreshMinutes".to_string(), e(json!(3))); // recusado pela validação
        r.insert("jobCodeLabel".to_string(), e(json!("OS")));
        r.insert("reviewChecklist".to_string(), e(json!("<script>"))); // formato errado
        let valida = |c: &ConfigSincronizada| c.intervalo_base_min.as_ref().map_or(true, |i| [0, 1440, 10080].contains(&i.valor));
        let (novo, aplicadas) = aplicar(&cfg, &r, valida);
        assert_eq!(novo.tema.valor, "escuro");
        assert_eq!(novo.tema.atualizado_por, "android");
        assert_eq!(novo.fonte.valor, cfg.fonte.valor);
        assert_eq!(novo.dias_arquivo.as_ref().unwrap().valor, 7);
        assert!(novo.intervalo_sincronia_min.is_none());
        assert!(novo.intervalo_base_min.is_none());
        assert_eq!(novo.rotulo_fo.as_ref().unwrap().valor, "OS");
        assert!(novo.itens_conferencia.is_none());
        assert_eq!(aplicadas, vec!["archiveAfterDays", "jobCodeLabel", "theme"]);
    }

    #[test]
    fn ordem_dos_apartamentos_vai_e_volta_e_recusa_a_desconhecida() {
        let mut cfg = config_padrao_inicial("pc", "2026-12-01T00:00:00Z");
        assert_eq!(valores(&cfg)["apartmentOrder"], Value::Null);
        assert!(aplicar_uma(&mut cfg, "apartmentOrder", &e(json!("measured"))));
        assert_eq!(valores(&cfg)["apartmentOrder"], json!("measured"));
        for ruim in [json!("xyz"), json!(3), json!("")] {
            assert!(!aplicar_uma(&mut cfg, "apartmentOrder", &e(ruim)));
        }
        assert_eq!(cfg.ordem_apartamentos.as_ref().unwrap().valor, "measured");
        assert!(aplicar_uma(&mut cfg, "apartmentOrder", &e(Value::Null)));
        assert!(cfg.ordem_apartamentos.is_none());
    }

    #[test]
    fn valores_usam_null_para_o_padrao_e_ida_e_volta_nao_muda_nada() {
        let mut cfg = config_padrao_inicial("pc", "2026-12-01T00:00:00Z");
        cfg.dias_arquivo = Some(ChaveConfig::nova(2, "pc", "2026-12-01T00:00:00Z"));
        let v = valores(&cfg);
        assert_eq!(v["archiveAfterDays"], Value::Null);
        assert_eq!(v["jobCodeLabel"], Value::Null);
        assert_eq!(v["animations"], json!(true));
        let r: BTreeMap<String, EntradaPreferencia> = v.into_iter().map(|(k, val)| (k.to_string(), e(val))).collect();
        let (novo, _) = aplicar(&cfg, &r, |_| true);
        assert_eq!(valores(&novo), valores(&cfg));
    }
}
