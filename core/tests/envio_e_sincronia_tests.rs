use std::path::Path;
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};

use md5::{Digest, Md5};
use obra_core::banco::{BancoLocal, ErroBanco};
use obra_core::drive::{ClienteDrive, ErroDrive};
use obra_core::envio::{
    buscar_item_fila, enfileirar_arquivo_preparado, limpar_arquivo_local_se_confirmado, ErroEnvio,
    EstadoEnvio, MotorUpload, NovoItemFila,
};
use obra_core::modelo::{
    agora_utc_iso, ChaveConfig, ConfigSincronizada, MotivoHistorico, Nota, OrigemNota, TipoNota,
    TipoObra,
};
use obra_core::regras::obra::{categorias_iniciais, criar_obra};
use obra_core::sincronia::{merge_config, merge_notas, timestamp_corrigido_ms};
use tempfile::tempdir;
use wiremock::matchers::{method, path, path_regex};
use wiremock::{Mock, MockServer, Request, Respond, ResponseTemplate};

struct SimDrive {
    recebido: Mutex<Vec<u8>>,
    md5_errado: AtomicBool,
    quota_cheia: AtomicBool,
    revogado: AtomicBool,
    total_creates: AtomicUsize,
}

impl SimDrive {
    fn new() -> Arc<Self> {
        Arc::new(Self {
            recebido: Mutex::new(Vec::new()),
            md5_errado: AtomicBool::new(false),
            quota_cheia: AtomicBool::new(false),
            revogado: AtomicBool::new(false),
            total_creates: AtomicUsize::new(0),
        })
    }
}

struct ResponderSim {
    sim: Arc<SimDrive>,
    uri: String,
}

impl Respond for ResponderSim {
    fn respond(&self, req: &Request) -> ResponseTemplate {
        if self.sim.revogado.load(Ordering::SeqCst) {
            return ResponseTemplate::new(401).set_body_string("invalid_grant");
        }
        if self.sim.quota_cheia.load(Ordering::SeqCst) {
            return ResponseTemplate::new(403).set_body_json(serde_json::json!({
                "error": { "errors": [{ "reason": "storageQuotaExceeded" }] }
            }));
        }

        let m = req.method.as_str();
        let p = req.url.path();
        if m == "POST" && p == "/upload/drive/v3/files" {
            self.sim.total_creates.fetch_add(1, Ordering::SeqCst);
            return ResponseTemplate::new(200)
                .insert_header("Location", format!("{}/upload/session/s1", self.uri));
        }
        if m == "PUT" && p == "/upload/session/s1" {
            let cr = req
                .headers
                .get("content-range")
                .and_then(|v| v.to_str().ok())
                .unwrap_or("");
            if cr.starts_with("bytes */") {
                let len = self.sim.recebido.lock().unwrap().len();
                let resp = ResponseTemplate::new(308);
                return if len == 0 {
                    resp
                } else {
                    resp.insert_header("Range", format!("bytes=0-{}", len - 1))
                };
            }
            let sem = cr.trim_start_matches("bytes ").trim();
            let (faixa, total_s) = sem.split_once('/').unwrap();
            let (ini_s, _) = faixa.split_once('-').unwrap();
            let ini: usize = ini_s.parse().unwrap();
            let total: usize = total_s.parse().unwrap();

            let mut buf = self.sim.recebido.lock().unwrap();
            if ini == buf.len() {
                buf.extend_from_slice(&req.body);
            }
            if buf.len() >= total {
                return ResponseTemplate::new(200).set_body_json(serde_json::json!({ "id": "d1" }));
            }
            return ResponseTemplate::new(308)
                .insert_header("Range", format!("bytes=0-{}", buf.len() - 1));
        }
        if m == "GET" && p == "/drive/v3/files/d1" {
            let buf = self.sim.recebido.lock().unwrap();
            let md5 = if self.sim.md5_errado.load(Ordering::SeqCst) {
                "00000000000000000000000000000000".to_string()
            } else {
                format!("{:x}", Md5::digest(&*buf))
            };
            return ResponseTemplate::new(200).set_body_json(serde_json::json!({
                "id": "d1",
                "md5Checksum": md5,
                "size": buf.len().to_string(),
            }));
        }
        if m == "GET" && p == "/drive/v3/files" {
            return ResponseTemplate::new(200).set_body_json(serde_json::json!({ "files": [] }));
        }
        ResponseTemplate::new(404)
    }
}

#[tokio::test]
async fn t002_t004_t005_t006_t008_e_modo_local_banco() {
    let dir = tempdir().unwrap();
    let db_path = dir.path().join("obra.db");
    let banco = BancoLocal::abrir(&db_path).unwrap();

    // Modo 100% local: salva obra e exporta/importa sem precisar de Google Drive
    let obra = criar_obra("OBRA LOCAL", TipoObra::Obra, "pc", "pc1", "2026-12-12T10:00:00Z");
    banco.salvar_obra(&obra, None).unwrap();
    assert_eq!(banco.listar_obras().unwrap().len(), 1);
    let pacote = banco.exportar_dados(&agora_utc_iso()).unwrap();
    assert_eq!(pacote.obras.len(), 1);

    let foto = dir.path().join("OBRA_001.jxl");
    let dados: Vec<u8> = (0..600_000).map(|i| (i % 251) as u8).collect();
    std::fs::write(&foto, &dados).unwrap();
    enfileirar_arquivo_preparado(
        &banco,
        NovoItemFila {
            id: "f1",
            tipo: "foto",
            obra_id: &obra.id,
            item_id: "item-1",
            nome_arquivo: "OBRA_001.jxl",
            pasta_drive_id: "pasta-1",
            caminho_local: &foto,
        },
    )
    .unwrap();

    // T-008: apagar dados locais bloqueado enquanto houver item pendente na fila
    assert!(matches!(
        banco.apagar_dados_locais_se_seguro().unwrap_err(),
        ErroBanco::PendenciasNaFila(1)
    ));
    assert_eq!(
        limpar_arquivo_local_se_confirmado(&banco, "f1").unwrap_err(),
        ErroEnvio::LimpezaNaoConfirmada
    );

    let server = MockServer::start().await;
    let sim = SimDrive::new();
    Mock::given(method("POST"))
        .and(path("/upload/drive/v3/files"))
        .respond_with(ResponderSim { sim: sim.clone(), uri: server.uri() })
        .mount(&server)
        .await;
    Mock::given(method("PUT"))
        .and(path("/upload/session/s1"))
        .respond_with(ResponderSim { sim: sim.clone(), uri: server.uri() })
        .mount(&server)
        .await;
    Mock::given(method("GET"))
        .and(path_regex("^/drive/v3/files"))
        .respond_with(ResponderSim { sim: sim.clone(), uri: server.uri() })
        .mount(&server)
        .await;

    let motor = MotorUpload::new(
        format!("{}/drive/v3", server.uri()),
        format!("{}/upload/drive/v3", server.uri()),
        256 * 1024,
    );

    // Corte em ~43%
    assert_eq!(motor.processar_item(&banco, "f1", "tok", Some(262_144)).await.unwrap(), EstadoEnvio::Enviando);
    assert!(foto.exists());

    // T-005 quota pausada
    sim.quota_cheia.store(true, Ordering::SeqCst);
    assert_eq!(motor.processar_item(&banco, "f1", "tok", None).await.unwrap_err(), ErroEnvio::StorageQuotaExceeded);
    sim.quota_cheia.store(false, Ordering::SeqCst);

    // T-006 invalid_grant
    sim.revogado.store(true, Ordering::SeqCst);
    assert_eq!(motor.processar_item(&banco, "f1", "tok", None).await.unwrap_err(), ErroEnvio::InvalidGrant);
    sim.revogado.store(false, Ordering::SeqCst);

    // T-004 MD5 divergente mantém arquivo local intacto
    sim.md5_errado.store(true, Ordering::SeqCst);
    assert_eq!(motor.processar_item(&banco, "f1", "tok", None).await.unwrap_err(), ErroEnvio::ChecksumDivergente);
    assert!(foto.exists());
    sim.md5_errado.store(false, Ordering::SeqCst);

    // Conclusão normal após retomar
    assert_eq!(motor.processar_item(&banco, "f1", "tok", None).await.unwrap(), EstadoEnvio::LocalLimpo);
    assert!(!foto.exists());
    assert_eq!(buscar_item_fila(&banco, "f1").unwrap().estado, EstadoEnvio::LocalLimpo);

    // Agora apagar dados locais funciona porque não há pendências
    banco.apagar_dados_locais_se_seguro().unwrap();
    assert!(banco.listar_obras().unwrap().is_empty());

    // T-008 estático em core/src/envio.rs
    let codigo = std::fs::read_to_string(Path::new(env!("CARGO_MANIFEST_DIR")).join("src/envio.rs")).unwrap();
    assert_eq!(codigo.lines().filter(|l| l.contains("remove_file")).count(), 1);
}

#[tokio::test]
async fn t050_t054_t056_t058_merge_config_relogio_e_changes_api() {
    let n_cel = Nota {
        id: "n1".into(),
        tipo: TipoNota::Nota,
        origem: OrigemNota::Obra,
        texto: "Versão do celular".into(),
        desenho: None,
        midia: None,
        criada_em: "2026-12-12T10:00:00Z".into(),
        atualizado_em: "2026-12-12T10:05:00Z".into(),
        atualizado_por: "cel".into(),
        versao: 1,
        historico: vec![],
        excluido_em: None,
    };
    let n_pc = Nota {
        texto: "Versão do PC".into(),
        atualizado_em: "2026-12-12T10:06:00Z".into(),
        atualizado_por: "pc".into(),
        versao: 2,
        ..n_cel.clone()
    };
    let res = merge_notas(&[n_cel], &[n_pc]);
    assert_eq!(res[0].texto, "Versão do PC");
    assert_eq!(res[0].historico[0].motivo, MotivoHistorico::Conflito);

    // T-054 config chave a chave
    let agora = "2026-12-12T10:00:00Z";
    let base = ConfigSincronizada {
        esquema: 1,
        tema: ChaveConfig::nova("sistema".into(), "pc", agora),
        fonte: ChaveConfig::nova("medio".into(), "pc", agora),
        idioma: ChaveConfig::nova("sistema".into(), "pc", agora),
        idioma_pastas: ChaveConfig::nova("pt-PT".into(), "pc", agora),
        logotipo: ChaveConfig::nova(None, "pc", agora),
        logotipo_canto: ChaveConfig::nova("superior_direito".into(), "pc", agora),
        jpeg_xl: ChaveConfig::nova(true, "pc", agora),
        dados_moveis: ChaveConfig::nova(true, "pc", agora),
        tecnico_agenda: ChaveConfig::nova("GIOSEPE".into(), "pc", agora),
        planilhas: ChaveConfig::nova(vec![], "pc", agora),
        nome_raiz: ChaveConfig::nova("OBRA NO BOLSO".into(), "pc", agora),
        itens_checklist: None,
        tecnicos: None,
        categorias_equipamento: ChaveConfig::nova(categorias_iniciais("pc", agora), "pc", agora),
    };
    let mut cfg_pc = base.clone();
    cfg_pc.tema = ChaveConfig {
        valor: "escuro".into(),
        atualizado_em: "2026-12-12T10:05:00Z".into(),
        atualizado_por: "pc".into(),
        versao: 2,
    };
    let mut cfg_cel = base;
    cfg_cel.logotipo_canto = ChaveConfig {
        valor: "inferior_esquerdo".into(),
        atualizado_em: "2026-12-12T10:05:00Z".into(),
        atualizado_por: "cel".into(),
        versao: 2,
    };
    let merged = merge_config(&cfg_pc, &cfg_cel);
    assert_eq!(merged.tema.valor, "escuro");
    assert_eq!(merged.logotipo_canto.valor, "inferior_esquerdo");

    // T-056 correção de relógio 2h adiantado
    let corrigido = timestamp_corrigido_ms("2026-12-12T12:00:00Z", -7_200_000);
    let real = timestamp_corrigido_ms("2026-12-12T10:00:00Z", 0);
    assert_eq!(corrigido, real);

    // T-058 Changes API 410 expirado
    let server = MockServer::start().await;
    Mock::given(method("GET"))
        .and(path("/drive/v3/changes"))
        .respond_with(ResponseTemplate::new(410))
        .mount(&server)
        .await;
    let cliente = ClienteDrive::new(
        format!("{}/token", server.uri()),
        format!("{}/drive/v3", server.uri()),
        "cid",
        "csec",
    )
    .unwrap();
    assert_eq!(cliente.listar_mudancas("token-velho").await.unwrap_err(), ErroDrive::PageTokenExpirado);
}
