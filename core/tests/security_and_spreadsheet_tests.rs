use chrono::NaiveDate;
use obra_core::drive::ESCOPOS_MINIMOS;
use obra_core::spreadsheet::{
    estado_agenda_permitido, extrair_obras_da_aba, filtrar_linhas_agenda,
    interpretar_data_dia_bloco, limpar_nome_cliente_planilha, selecionar_abas_atuais_e_futuras,
    tecnico_corresponde, validar_formato_planilha, AbaApi, AbaProps, CellDataApi,
    ClientePlanilhaSomenteLeitura, CorApi, ErroPlanilha, GridDataApi, LinhaObraPlanilha,
    RowDataApi, TextFormatApi, TextFormatRunApi,
};
use obra_core::rules::security::{
    ler_obra_json_seguro, redigir_log_sem_pii, validar_e_higienizar_logotipo, ErroSeguranca,
    LeituraObraSegura, TipoLogotipo,
};
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, Request, Respond, ResponseTemplate};

#[test]
fn t130_a_t135_seguranca_escopos_svg_json_e_logs() {
    // T-130
    assert!(!ESCOPOS_MINIMOS.contains(&"https://www.googleapis.com/auth/drive"));
    assert!(ESCOPOS_MINIMOS.contains(&"https://www.googleapis.com/auth/drive.file"));

    // T-131 SVG malicioso higienizado
    let svg_ruim = br#"<svg xmlns="http://www.w3.org/2000/svg" onload="alert(1)"><script>evil()</script><foreignObject><b>x</b></foreignObject><rect width="10" height="10" href="https://evil.test/x"/></svg>"#;
    let limpo = validar_e_higienizar_logotipo(svg_ruim).unwrap();
    assert_eq!(limpo.tipo, TipoLogotipo::Svg);
    let txt = String::from_utf8(limpo.bytes).unwrap();
    assert!(!txt.contains("<script"));
    assert!(!txt.contains("onload"));
    assert!(!txt.contains("foreignObject"));
    assert!(!txt.contains("evil.test"));

    // T-132 EXE renomeado como PNG recusado
    let exe = b"MZ\x90\x00\x03\x00\x00\x00ESTE_E_UM_EXECUTAVEL";
    assert_eq!(
        validar_e_higienizar_logotipo(exe).unwrap_err(),
        ErroSeguranca::FormatoNaoSuportado
    );

    // T-030 e T-133 JSON esquema mais novo -> somente leitura; JSON quebrado -> erro seguro
    let futuro = r#"{"esquema":99,"id":"1"}"#;
    assert!(matches!(
        ler_obra_json_seguro(futuro).unwrap(),
        LeituraObraSegura::SomenteLeituraEsquemaNovo { esquema: 99, .. }
    ));
    assert_eq!(
        ler_obra_json_seguro("{quebrado").unwrap_err(),
        ErroSeguranca::JsonInvalido
    );

    // T-135 log sem PII nem tokens
    let log = redigir_log_sem_pii("Erro ao enviar\nBearer ya29.abc-123 usuario@exemplo.pt tel 912 345 678");
    assert!(!log.contains("ya29.abc-123"));
    assert!(!log.contains("usuario@exemplo.pt"));
    assert!(!log.contains("912 345 678"));
    assert!(!log.contains('\n'));
}

#[tokio::test]
async fn t153_e_t155_planilha_invalida_e_somente_get() {
    let invalida = PlanilhaApiRespStub::invalida();
    assert!(matches!(
        validar_formato_planilha(&invalida),
        Err(ErroPlanilha::FormatoInvalido(_))
    ));

    struct SoGet;
    impl Respond for SoGet {
        fn respond(&self, req: &Request) -> ResponseTemplate {
            assert_eq!(req.method.as_str(), "GET");
            ResponseTemplate::new(200).set_body_json(serde_json::json!({ "sheets": [] }))
        }
    }
    let server = MockServer::start().await;
    Mock::given(method("GET"))
        .and(path("/v4/spreadsheets/id1"))
        .respond_with(SoGet)
        .mount(&server)
        .await;
    let c = ClientePlanilhaSomenteLeitura::new(format!("{}/v4", server.uri()));
    assert!(c.ler_aba("id1", "SEMANA 50", "tok").await.unwrap().sheets.is_empty());

    let _ = extrair_obras_da_aba;
}

#[test]
fn filtra_agenda_estritamente_por_data_tecnico_e_estado() {
    let hoje = NaiveDate::from_ymd_opt(2026, 12, 16).unwrap();

    assert_eq!(
        interpretar_data_dia_bloco("16-12-2026 - 4ª FEIRA", 2026),
        Some(hoje)
    );
    assert_eq!(
        interpretar_data_dia_bloco("02-01-2027 - SÁBADO", 2026),
        Some(NaiveDate::from_ymd_opt(2027, 1, 2).unwrap())
    );

    let abas = vec![
        "MODELO".into(),
        "SEMANA 49 • 07.12 A 12.12".into(),
        "SEMANA 50 • 14.12 A 19.12".into(),
        "SEMANA 53 • 28.12 A 02.01".into(),
    ];
    let selecionadas = selecionar_abas_atuais_e_futuras(&abas, "RECTIFICAÇÃO DE MEDIDAS 2026", hoje);
    assert_eq!(
        selecionadas,
        vec![
            "SEMANA 50 • 14.12 A 19.12".to_string(),
            "SEMANA 53 • 28.12 A 02.01".to_string()
        ]
    );

    assert!(estado_agenda_permitido("Agendado com o Cliente"));
    assert!(estado_agenda_permitido("  por agendar com o cliente "));
    assert!(!estado_agenda_permitido("Concluído"));
    assert!(!estado_agenda_permitido(""));

    assert!(tecnico_corresponde("GIOSEPE", "giosepe"));
    assert!(tecnico_corresponde("GIOSEPE / ALADINO", "Giosepe"));
    assert!(!tecnico_corresponde("ALADINO", "GIOSEPE"));
    assert!(!tecnico_corresponde("GIOSEPE", ""));

    let base = |dia: &str, tec: &str, est: &str, cliente: &str| LinhaObraPlanilha {
        aba: "SEMANA 50".into(),
        linha_numero: 5,
        dia_bloco: dia.into(),
        fo: "100".into(),
        cliente: cliente.into(),
        hora_visita: None,
        orc: String::new(),
        material: String::new(),
        espessura: String::new(),
        pormenores: String::new(),
        link_pasta_planilha: None,
        placa_do_cliente: false,
        lava_loica_do_cliente: false,
        placa_texto: String::new(),
        lava_loica_texto: String::new(),
        instalacao: String::new(),
        medida_corte: String::new(),
        tomada: String::new(),
        tecnico: tec.into(),
        estado: est.into(),
        telefone: String::new(),
        contato: String::new(),
        morada: String::new(),
        apartamento_negrito: None,
        link_morada: None,
        lat_prevista: None,
        lon_prevista: None,
        previsao_entrega: String::new(),
        notas: Vec::new(),
    };

    let linhas = vec![
        base("15-12-2026 - 3ª FEIRA", "GIOSEPE", "Agendado com o Cliente", "ONTEM"),
        base("16-12-2026 - 4ª FEIRA", "GIOSEPE", "Agendado com o Cliente", "HOJE OK"),
        base("18-12-2026 - 6ª FEIRA", "GIOSEPE", "Por Agendar com o Cliente", "FUTURO OK"),
        base("18-12-2026 - 6ª FEIRA", "ALADINO", "Agendado com o Cliente", "OUTRO TEC"),
        base("18-12-2026 - 6ª FEIRA", "GIOSEPE", "Concluído", "OUTRO ESTADO"),
    ];

    assert!(filtrar_linhas_agenda(&linhas, hoje, "", 2026).is_empty());
    let filtradas = filtrar_linhas_agenda(&linhas, hoje, "giosepe", 2026);
    let clientes: Vec<_> = filtradas.iter().map(|l| l.cliente.as_str()).collect();
    assert_eq!(clientes, vec!["HOJE OK", "FUTURO OK"]);

    let cel_obs = CellDataApi {
        formatted_value: Some("JOAO SILVA (TARDE) (9H/9H30) OBSERVACAO VERMELHA".into()),
        text_format_runs: vec![
            TextFormatRunApi {
                start_index: Some(0),
                format: Some(TextFormatApi::default()),
            },
            TextFormatRunApi {
                start_index: Some(29),
                format: Some(TextFormatApi {
                    foreground_color: Some(CorApi {
                        red: Some(1.0),
                        green: Some(0.0),
                        blue: Some(0.0),
                    }),
                    ..Default::default()
                }),
            },
        ],
        ..Default::default()
    };
    let re_hora = regex::Regex::new(r"\(\s*(\d{1,2})H(\d{2})?(?:\s*/[^)]*)?\)").unwrap();
    let (nome_limpo, hora) = limpar_nome_cliente_planilha(
        Some(&cel_obs),
        "JOAO SILVA (TARDE) (9H/9H30) OBSERVACAO VERMELHA",
        &re_hora,
    );
    assert_eq!(nome_limpo, "JOAO SILVA");
    assert_eq!(hora.as_deref(), Some("09:00"));

    // Se a célula inteira estiver em vermelho, mantém o nome removendo só os parênteses.
    let cel_toda_vermelha = CellDataApi {
        formatted_value: Some("MARIA COSTA (TARDE)".into()),
        text_format_runs: vec![TextFormatRunApi {
            start_index: Some(0),
            format: Some(TextFormatApi {
                foreground_color: Some(CorApi {
                    red: Some(1.0),
                    green: Some(0.0),
                    blue: Some(0.0),
                }),
                ..Default::default()
            }),
        }],
        ..Default::default()
    };
    let (nome_verm, _) = limpar_nome_cliente_planilha(Some(&cel_toda_vermelha), "MARIA COSTA (TARDE)", &re_hora);
    assert_eq!(nome_verm, "MARIA COSTA");
}

struct PlanilhaApiRespStub;
impl PlanilhaApiRespStub {
    fn invalida() -> obra_core::spreadsheet::PlanilhaApiResp {
        obra_core::spreadsheet::PlanilhaApiResp {
            sheets: vec![AbaApi {
                properties: AbaProps {
                    title: "Aba".into(),
                },
                data: vec![GridDataApi {
                    row_data: vec![RowDataApi {
                        values: vec![CellDataApi {
                            formatted_value: Some("FO".into()),
                            ..Default::default()
                        }],
                    }],
                }],
            }],
        }
    }
}

#[test]
fn id_deterministico_planilha_normaliza_e_evita_duplicacao() {
    use obra_core::spreadsheet::id_deterministico_planilha;
    let id1 = id_deterministico_planilha("planilha-123", "1736", "Fragmento Rústico", "17/12/2026");
    let id2 = id_deterministico_planilha(" planilha-123 ", " 1736 ", "  FRAGMENTO   RUSTICO ", "18/12/2026");
    let id_outro = id_deterministico_planilha("planilha-123", "1745", "Fragmento Rústico", "17/12/2026");
    let sem_fo1 = id_deterministico_planilha("planilha-123", "", "João Silva", "17-12-2026");
    let sem_fo2 = id_deterministico_planilha("planilha-123", "", "JOAO SILVA", "17-12-2026");
    let sem_fo_data = id_deterministico_planilha("planilha-123", "", "JOAO SILVA", "18-12-2026");

    assert!(id1.starts_with("sheet-"));
    assert_eq!(id1.len(), 30);
    assert_eq!(id1, id2);
    assert_ne!(id1, id_outro);
    assert_eq!(sem_fo1, sem_fo2);
    assert_ne!(sem_fo1, sem_fo_data);
}

#[test]
fn otimiza_colunas_placa_lava_loica_tomada_localizacao_e_pormenores_como_nota() {
    use obra_core::spreadsheet::interpretar_equipamento_planilha;

    let cel = |t: &str| CellDataApi {
        formatted_value: Some(t.to_string()),
        ..Default::default()
    };
    let headers = [
        "FO", "CLIENTE", "ORC / FP", "MATERIAL", "ESP", "OBS", "LINK", "PLACA",
        "LAVA LOICA", "INSTALACAO", "MEDIDAS", "TOMADAS", "TECNICO", "ESTADO",
        "TELEFONE", "MORADA", "LOCALIZACAO",
    ];
    let row = vec![
        cel("1800"),
        cel("Cliente Otimizado"),
        cel("26C/99"),
        cel("Dekton"),
        cel("2"),
        cel("Portão estreito, avisar porteiro"),
        cel("Pasta"),
        cel("Bosch PIE611 Nossa Empresa"),
        cel("Franke Maris 50x40"),
        cel("Por baixo"),
        cel("56x49"),
        cel("2 tomadas Pretas"),
        cel("Giosepe"),
        cel("Agendado com o Cliente"),
        cel("912345678"),
        cel("Rua das Flores 12, Lisboa"),
        cel("https://maps.google.com/maps?q=38.768120,-9.165940"),
    ];
    let aba = AbaApi {
        properties: AbaProps {
            title: "SEMANA 50 • 14.12 A 19.12".into(),
        },
        data: vec![GridDataApi {
            row_data: vec![
                RowDataApi {
                    values: headers.iter().map(|h| cel(h)).collect(),
                },
                RowDataApi { values: row },
            ],
        }],
    };
    let obras = extrair_obras_da_aba(&aba);
    assert_eq!(obras.len(), 1);
    let o = &obras[0];
    assert_eq!(o.instalacao, "INFERIOR");
    assert_eq!(o.morada, "Rua das Flores 12, Lisboa");
    assert_eq!(
        o.link_morada.as_deref(),
        Some("https://maps.google.com/maps?q=38.768120,-9.165940")
    );
    assert_eq!(o.notas.len(), 1);
    assert_eq!(o.notas[0].texto, "Portão estreito, avisar porteiro");

    let p = interpretar_equipamento_planilha(&o.placa_texto, &o.instalacao, &o.medida_corte);
    assert!(p.presente && p.fornecido_empresa);
    assert_eq!(p.modelo, "Bosch PIE611 Nossa Empresa");
    assert_eq!(p.medida_corte, "56×49");

    let l = interpretar_equipamento_planilha(&o.lava_loica_texto, &o.instalacao, &o.medida_corte);
    assert!(l.presente && !l.fornecido_empresa);
    assert_eq!(l.medida_corte, "50×40");
    assert_eq!(l.instalacao, "INFERIOR");

    let t_nao = interpretar_equipamento_planilha("NÃO", "", "");
    assert!(!t_nao.presente);
    let t_sim = interpretar_equipamento_planilha(&o.tomada, "", "");
    assert!(t_sim.presente);
    assert_eq!(t_sim.modelo, "2 tomadas Pretas");
}

#[test]
fn obra_e_do_cliente_sem_dado_nao_criam_equipamento() {
    use obra_core::spreadsheet::interpretar_equipamento_planilha;

    for texto in ["OBRA", "obra", "DO CLIENTE", "Do cliente", "NO CLIENTE", "NA OBRA", "OBRA, DO CLIENTE",
        "Cliente - obra", "NOSSA", "Fornecido pela empresa", "SIM", "X", "POUSADO", "OBRA pousado"] {
        let r = interpretar_equipamento_planilha(texto, "", "");
        assert!(r.presente, "{texto}: continua mencionado");
        assert!(!r.tem_informacao, "{texto}: sem modelo nem medida não vira equipamento");
        assert!(r.modelo.is_empty(), "{texto}: sem modelo");
    }
    for texto in ["", "-", "NÃO", "sem"] {
        let r = interpretar_equipamento_planilha(texto, "", "");
        assert!(!r.presente && !r.tem_informacao, "{texto}");
    }
    // Com modelo ou medida, entra.
    let modelo = interpretar_equipamento_planilha("Franke ANX 120", "", "");
    assert!(modelo.tem_informacao && modelo.modelo == "Franke ANX 120");
    let medida_na_celula = interpretar_equipamento_planilha("OBRA 56x49", "", "");
    assert!(medida_na_celula.tem_informacao);
    assert_eq!(medida_na_celula.medida_corte, "56×49");
    let medida_na_coluna = interpretar_equipamento_planilha("DO CLIENTE", "", "80x45");
    assert!(medida_na_coluna.tem_informacao);
    // Só a instalação da coluna não basta.
    let so_instalacao = interpretar_equipamento_planilha("OBRA", "Por baixo", "");
    assert!(!so_instalacao.tem_informacao);
}
