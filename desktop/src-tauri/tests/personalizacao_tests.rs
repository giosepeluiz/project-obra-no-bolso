//! Personalização (0.14.0): base própria de equipamentos somada à oficial, arquivos de exemplo
//! nos 4 idiomas e a planilha de retificações crua.

use chrono::NaiveDate;
use obra_core::model::{itens_conferencia_padrao, ChaveConfig};
use obra_no_bolso_desktop_lib::commands::{
    criar_obra_impl, obter_bootstrap_impl, salvar_config_impl, NovaObraInput,
    exportar_exemplo_catalogo_impl, exportar_exemplo_planilha_impl, importar_catalogo_impl,
    limpar_catalogo_proprio_impl, total_catalogo_proprio_impl,
};
use obra_no_bolso_desktop_lib::public_xlsx::ler_xlsx_para_planilha;
use obra_no_bolso_desktop_lib::state::EstadoApp;
use tempfile::tempdir;

const IDIOMAS: [&str; 4] = ["pt-BR", "pt-PT", "en-GB", "es-ES"];

#[test]
fn exemplos_voltam_pela_importacao_nos_4_idiomas_e_nos_2_formatos() {
    for idioma in IDIOMAS {
        for (formato, ext) in [("json", "json"), ("xlsx", "xlsx")] {
            let dir = tempdir().unwrap();
            let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();
            let arq = dir.path().join(format!("exemplo.{ext}"));
            exportar_exemplo_catalogo_impl(formato, idioma, &arq).unwrap();
            let n = importar_catalogo_impl(&estado, &arq).unwrap();
            assert!(n >= 3, "{idioma}/{formato}: só {n} itens");
            assert_eq!(total_catalogo_proprio_impl(&estado), n);
        }
    }
}

#[test]
fn importar_soma_sem_substituir_e_limpar_so_remove_a_propria() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();

    let a = dir.path().join("a.json");
    std::fs::write(&a, r#"[{"brand":"Acme","model":"A-1","category":"hobs","cutout":"56x49","type":"superior"}]"#).unwrap();
    let b = dir.path().join("b.csv");
    std::fs::write(&b, "marca;modelo\nBeta;B-2\n").unwrap();
    assert_eq!(importar_catalogo_impl(&estado, &a).unwrap(), 1);
    assert_eq!(importar_catalogo_impl(&estado, &b).unwrap(), 1);
    // As duas importações ficam; o mesmo modelo repetido não duplica.
    assert_eq!(importar_catalogo_impl(&estado, &a).unwrap(), 1);
    assert_eq!(total_catalogo_proprio_impl(&estado), 2);

    limpar_catalogo_proprio_impl(&estado).unwrap();
    assert_eq!(total_catalogo_proprio_impl(&estado), 0);
}

#[test]
fn importacao_recusa_arquivos_ruins_sem_mexer_na_base() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();
    let ok = dir.path().join("ok.json");
    std::fs::write(&ok, r#"[{"model":"X-1"}]"#).unwrap();
    importar_catalogo_impl(&estado, &ok).unwrap();

    let falso = dir.path().join("falso.xlsx");
    std::fs::write(&falso, b"nao sou excel").unwrap();
    let ruim = dir.path().join("ruim.json");
    std::fs::write(&ruim, "{{{ isto nao e json").unwrap();
    let exe = dir.path().join("programa.exe");
    std::fs::write(&exe, b"MZ").unwrap();
    let vazio = dir.path().join("vazio.json");
    std::fs::write(&vazio, "[]").unwrap();
    let grande = dir.path().join("grande.json");
    std::fs::write(&grande, vec![b' '; 5 * 1024 * 1024 + 10]).unwrap();

    for caminho in [&falso, &ruim, &exe, &vazio, &grande, &dir.path().join("inexistente.json")] {
        assert!(importar_catalogo_impl(&estado, caminho).is_err(), "{caminho:?} devia ser recusado");
    }
    assert_eq!(total_catalogo_proprio_impl(&estado), 1);
}

#[test]
fn planilha_de_exemplo_e_lida_pelo_proprio_leitor_do_app() {
    let dir = tempdir().unwrap();
    let arq = dir.path().join("retificacoes.xlsx");
    exportar_exemplo_planilha_impl(&arq).unwrap();
    let bytes = std::fs::read(&arq).unwrap();

    let hoje = NaiveDate::from_ymd_opt(2027, 1, 5).unwrap();
    let (meta, resp) = ler_xlsx_para_planilha(&bytes, Some("RECTIFICAÇÃO DE MEDIDAS 2027"), "exemplo", hoje).unwrap();
    assert!(meta.abas.iter().any(|a| a == "MODELO"), "abas: {:?}", meta.abas);
    assert!(meta.abas.iter().filter(|a| a.starts_with("SEMANA")).count() == 4);
    // Sem nenhuma obra preenchida: planilha crua.
    for aba in &resp.sheets {
        for dado in &aba.data {
            for linha in &dado.row_data {
                for cel in &linha.values {
                    let t = cel.formatted_value.clone().unwrap_or_default();
                    assert!(!t.to_lowercase().contains("msi"), "sobrou marca da empresa: {t}");
                }
            }
        }
    }
}

fn obra_basica(fo: &str) -> NovaObraInput {
    NovaObraInput {
        nome: "".into(),
        eh_predio: false,
        fo: fo.into(),
        orc: "".into(),
        cliente: "Maria Silva".into(),
        dono_da_obra: "".into(),
        telefone: "".into(),
        telefone_dono: "".into(),
        contato: "".into(),
        material: "".into(),
        espessura: "2".into(),
        frentes: "".into(),
        instalacao: "".into(),
        pormenores: "".into(),
        data_visita: "2027-01-05".into(),
        tecnico: "".into(),
        morada: "".into(),
        coordenada_ou_link: "".into(),
    }
}

#[test]
fn nome_da_obra_segue_o_codigo_escolhido_e_o_padrao_continua_fo() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();
    assert_eq!(criar_obra_impl(&estado, obra_basica("1280")).unwrap().obra.dados.nome.valor, "FO 1280 – MARIA SILVA");

    let mut cfg = obter_bootstrap_impl(&estado).unwrap().config;
    cfg.rotulo_fo = Some(ChaveConfig::nova("OS".into(), "pc", "2027-01-01T00:00:00.000Z"));
    salvar_config_impl(&estado, cfg.clone()).unwrap();
    assert_eq!(criar_obra_impl(&estado, obra_basica("A-77")).unwrap().obra.dados.nome.valor, "OS A-77 – MARIA SILVA");

    cfg.rotulo_fo = Some(ChaveConfig::nova("".into(), "pc", "2027-01-02T00:00:00.000Z"));
    salvar_config_impl(&estado, cfg).unwrap();
    assert_eq!(criar_obra_impl(&estado, obra_basica("1281")).unwrap().obra.dados.nome.valor, "1281 – MARIA SILVA");
    // Código com símbolo perigoso é recusado.
    assert!(criar_obra_impl(&estado, obra_basica("<script>")).is_err());
}

#[test]
fn configuracao_recusa_valores_fora_do_permitido() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();
    let base = obter_bootstrap_impl(&estado).unwrap().config;
    let t = "2027-01-01T00:00:00.000Z";

    let mut c = base.clone();
    c.rotulo_fo = Some(ChaveConfig::nova("X".repeat(17), "pc", t));
    assert!(salvar_config_impl(&estado, c).is_err());

    let mut c = base.clone();
    c.intervalo_sincronia_min = Some(ChaveConfig::nova(7, "pc", t));
    assert!(salvar_config_impl(&estado, c).is_err());
    for ok in [0, 5, 15, 30, 60, 1440] {
        let mut c = base.clone();
        c.intervalo_sincronia_min = Some(ChaveConfig::nova(ok, "pc", t));
        salvar_config_impl(&estado, c).unwrap();
    }

    // Base de encastres: só a pedido, por dia ou por semana (ausente = ao abrir).
    for errado in [1, 60, 99_999] {
        let mut c = base.clone();
        c.intervalo_base_min = Some(ChaveConfig::nova(errado, "pc", t));
        assert!(salvar_config_impl(&estado, c).is_err(), "{errado} devia ser recusado");
    }
    for ok in [0, 1440, 10080] {
        let mut c = base.clone();
        c.intervalo_base_min = Some(ChaveConfig::nova(ok, "pc", t));
        salvar_config_impl(&estado, c).unwrap();
    }

    let mut itens = itens_conferencia_padrao();
    let mut c = base.clone();
    itens.push(itens[0].clone()); // id repetido
    c.itens_conferencia = Some(ChaveConfig::nova(itens.clone(), "pc", t));
    assert!(salvar_config_impl(&estado, c).is_err());

    let mut itens = itens_conferencia_padrao();
    let mut novo = itens[0].clone();
    novo.id = "meu".into();
    novo.de_fabrica = false;
    novo.rotulo = "   ".into(); // item próprio sem texto
    itens.push(novo.clone());
    let mut c = base.clone();
    c.itens_conferencia = Some(ChaveConfig::nova(itens.clone(), "pc", t));
    assert!(salvar_config_impl(&estado, c).is_err());
    itens.pop();
    novo.rotulo = "Água e luz ligadas".into();
    itens.push(novo);
    let mut c = base;
    c.itens_conferencia = Some(ChaveConfig::nova(itens, "pc", t));
    salvar_config_impl(&estado, c).unwrap();
}

#[test]
fn arquivar_manual_leva_a_obra_ao_arquivo_e_desarquivar_traz_de_volta() {
    use obra_core::lifecycle::{etapa_com, Etapa};
    use obra_core::model::agora_utc_iso;
    use obra_no_bolso_desktop_lib::lifecycle::{arquivar_impl, desarquivar_impl};
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();
    let id = criar_obra_impl(&estado, obra_basica("1")).unwrap().obra.id;
    // Vale com o padrão (2 dias) e com "nunca" (None): arquivar à mão funciona nos dois.
    let fase = |e: &EstadoApp, dias: Option<i64>| {
        let o = obter_bootstrap_impl(e).unwrap().obras.into_iter().find(|o| o.id == id).unwrap();
        etapa_com(o.ciclo_em.as_deref().unwrap(), &agora_utc_iso(), dias, o.arquivada_em.as_deref())
    };
    assert_eq!(fase(&estado, Some(2)), Etapa::Obras);
    arquivar_impl(&estado, &id).unwrap();
    assert_eq!(fase(&estado, Some(2)), Etapa::Arquivo);
    assert_eq!(fase(&estado, None), Etapa::Arquivo);
    desarquivar_impl(&estado, &id).unwrap();
    assert_eq!(fase(&estado, Some(2)), Etapa::Obras);
    assert_eq!(fase(&estado, None), Etapa::Obras);
    assert!(arquivar_impl(&estado, "nao-existe").is_err());
}

#[test]
fn prazo_do_arquivo_aceita_so_as_opcoes_da_lista() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();
    let t = "2026-12-19T10:00:00Z";
    let base = obter_bootstrap_impl(&estado).unwrap().config;
    for errado in [3u32, 365, u32::MAX] {
        let mut c = base.clone();
        c.dias_arquivo = Some(ChaveConfig::nova(errado, "pc", t));
        assert!(salvar_config_impl(&estado, c).is_err(), "{errado} dias deveria ser recusado");
    }
    for ok in [0u32, 1, 2, 7, 15, 30] {
        let mut c = base.clone();
        c.dias_arquivo = Some(ChaveConfig::nova(ok, "pc", t));
        assert!(salvar_config_impl(&estado, c).is_ok(), "{ok} dias deveria ser aceito");
    }
}

/// Gera os arquivos de exemplo que o Android leva como recursos (rode à mão quando o modelo mudar):
/// `OBRA_EXEMPLOS_DIR=<pasta> cargo test -p obra-no-bolso-desktop --release --test personalizacao_tests -- --ignored gerar_exemplos_para_o_android`
#[test]
#[ignore]
fn gerar_exemplos_para_o_android() {
    let pasta = std::env::var("OBRA_EXEMPLOS_DIR").expect("defina OBRA_EXEMPLOS_DIR");
    let pasta = std::path::Path::new(&pasta);
    std::fs::create_dir_all(pasta).unwrap();
    for idioma in IDIOMAS {
        for ext in ["json", "xlsx"] {
            exportar_exemplo_catalogo_impl(ext, idioma, &pasta.join(format!("equipamentos_{idioma}.{ext}"))).unwrap();
        }
    }
    exportar_exemplo_planilha_impl(&pasta.join("retificacoes_modelo.xlsx")).unwrap();
}
