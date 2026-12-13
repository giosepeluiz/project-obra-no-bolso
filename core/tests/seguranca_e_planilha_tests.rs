use obra_core::drive::ESCOPOS_MINIMOS;
use obra_core::planilha::{
    extrair_obras_da_aba, validar_formato_planilha, AbaApi, AbaProps, CellDataApi,
    ClientePlanilhaSomenteLeitura, ErroPlanilha, GridDataApi, RowDataApi,
};
use obra_core::regras::seguranca::{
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

struct PlanilhaApiRespStub;
impl PlanilhaApiRespStub {
    fn invalida() -> obra_core::planilha::PlanilhaApiResp {
        obra_core::planilha::PlanilhaApiResp {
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
