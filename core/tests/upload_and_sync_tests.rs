use std::path::Path;
use std::sync::atomic::{AtomicBool, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};

use md5::{Digest, Md5};
use obra_core::database::{BancoLocal, ErroBanco};
use obra_core::drive::{ClienteDrive, ErroDrive};
use obra_core::upload::{
    buscar_item_fila, enfileirar_arquivo_preparado, limpar_arquivo_local_se_confirmado, ErroEnvio,
    EstadoEnvio, MotorUpload, NovoItemFila,
};
use obra_core::model::{
    agora_utc_iso, ChaveConfig, ConfigSincronizada, ContextoFoto, Foto, MotivoHistorico, Nota,
    OrigemNota, TipoNota, TipoObra,
};
use obra_core::rules::job::{categorias_iniciais, criar_obra};
use obra_core::sync::{merge_config, merge_notas, merge_obra, timestamp_corrigido_ms};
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

#[test]
fn data_da_medicao_fica_guardada_e_vale_a_mais_antiga() {
    use obra_core::model::VideoAcesso;
    let dir = tempdir().unwrap();
    let banco = BancoLocal::abrir(&dir.path().join("obra.db")).unwrap();
    let video = |id: &str, em: &str| -> VideoAcesso {
        serde_json::from_value(serde_json::json!({
            "id": id, "file": "v.mp4", "sha256": "", "md5": "", "bytes": 1, "durationMs": 1, "compressed": true, "audioMuted": false,
            "createdAt": em, "updatedAt": em, "device": "pc", "uploadStatus": "confirmado"
        })).unwrap()
    };
    let mut o = criar_obra("1A", TipoObra::Obra, "pc", "pc1", "2026-12-12T10:00:00Z");
    banco.salvar_obra(&o, None).unwrap();
    assert_eq!(banco.ler_obra(&o.id).unwrap().unwrap().medida_em, None, "criada, mas ainda não medida");
    o.videos_acesso = vec![video("lixo", "ontem"), video("b", "2026-12-12T15:00:00.000Z"), video("a", "2026-12-12T11:00:00Z")];
    banco.salvar_obra(&o, None).unwrap();
    let mut lida = banco.ler_obra(&o.id).unwrap().unwrap();
    assert_eq!(lida.medida_em.as_deref(), Some("2026-12-12T11:00:00Z"));
    // Apagar o que foi capturado não apaga a data.
    lida.videos_acesso.clear();
    banco.salvar_obra(&lida, None).unwrap();
    let lida = banco.ler_obra(&o.id).unwrap().unwrap();
    assert_eq!(lida.medida_em.as_deref(), Some("2026-12-12T11:00:00Z"));
    // Entre dois aparelhos vale a mais antiga; um app antigo, sem o campo, não a apaga.
    let mut outro = lida.clone();
    outro.versao += 5;
    outro.medida_em = Some("2026-12-12T09:00:00.500Z".into());
    assert_eq!(merge_obra(&lida, &outro).medida_em, outro.medida_em);
    outro.medida_em = None;
    assert_eq!(merge_obra(&lida, &outro).medida_em, lida.medida_em);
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

    // T-008 estático em core/src/upload.rs
    let codigo = std::fs::read_to_string(Path::new(env!("CARGO_MANIFEST_DIR")).join("src/upload.rs")).unwrap();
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
        drive_midia_file_id: None,
        ordem: 0,
        criada_em: "2026-12-12T10:00:00Z".into(),
        atualizado_em: "2026-12-12T10:05:00Z".into(),
        atualizado_por: "cel".into(),
        versao: 1,
        sincronizada_versao: 0,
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
        animacoes: None,
        tecnico_agenda: ChaveConfig::nova("GIOSEPE".into(), "pc", agora),
        planilhas: ChaveConfig::nova(vec![], "pc", agora),
        nome_raiz: ChaveConfig::nova("OBRA NO BOLSO".into(), "pc", agora),
        itens_checklist: None,
        tecnicos: None,
        rotulo_fo: None,
        itens_conferencia: None,
        intervalo_sincronia_min: Some(ChaveConfig::nova(15, "pc", agora)),
        intervalo_base_min: None,
        dias_arquivo: None,
        ordem_apartamentos: None,
        categorias_equipamento: ChaveConfig::nova(categorias_iniciais("pc", agora), "pc", agora),
    };
    let mut cfg_pc = base.clone();
    cfg_pc.tema = ChaveConfig {
        valor: "escuro".into(),
        atualizado_em: "2026-12-12T10:05:00Z".into(),
        atualizado_por: "pc".into(),
        versao: 2,
    };
    cfg_pc.rotulo_fo = Some(ChaveConfig {
        valor: "OS".into(),
        atualizado_em: "2026-12-12T10:06:00Z".into(),
        atualizado_por: "pc".into(),
        versao: 2,
    });
    let mut cfg_cel = base;
    cfg_cel.logotipo_canto = ChaveConfig {
        valor: "inferior_esquerdo".into(),
        atualizado_em: "2026-12-12T10:05:00Z".into(),
        atualizado_por: "cel".into(),
        versao: 2,
    };
    cfg_cel.intervalo_sincronia_min = Some(ChaveConfig {
        valor: 30,
        atualizado_em: "2026-12-12T10:07:00Z".into(),
        atualizado_por: "cel".into(),
        versao: 2,
    });
    let merged = merge_config(&cfg_pc, &cfg_cel);
    assert_eq!(merged.tema.valor, "escuro");
    assert_eq!(merged.logotipo_canto.valor, "inferior_esquerdo");
    assert_eq!(merged.rotulo_fo.as_ref().map(|c| c.valor.as_str()), Some("OS"));
    assert_eq!(merged.intervalo_sincronia_min.as_ref().map(|c| c.valor), Some(30));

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

struct CofreMemoria;
impl obra_core::drive::CofreCredenciais for CofreMemoria {
    fn salvar_refresh_token(&self, _token: &str) -> Result<(), ErroDrive> {
        Ok(())
    }
    fn ler_refresh_token(&self) -> Result<Option<String>, ErroDrive> {
        Ok(Some("rt".into()))
    }
    fn apagar_refresh_token(&self) -> Result<(), ErroDrive> {
        Ok(())
    }
}

#[tokio::test]
async fn drive_confirma_md5_e_rejeita_checksum_divergente() {
    use wiremock::matchers::query_param;

    let conteudo = b"foto-jxl-simulada-com-integridade";
    let md5_ok = obra_core::upload::md5_hex(conteudo);
    let len_ok = conteudo.len().to_string();

    // 1. Upload aceito apenas quando MD5 e size coincidem
    let server_ok = MockServer::start().await;
    Mock::given(method("GET"))
        .and(path("/drive/v3/files"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({ "files": [] })))
        .mount(&server_ok)
        .await;
    Mock::given(method("POST"))
        .and(path("/upload/drive/v3/files"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({ "id": "drv-1" })))
        .mount(&server_ok)
        .await;
    Mock::given(method("GET"))
        .and(path("/drive/v3/files/drv-1"))
        .and(query_param("fields", "id,md5Checksum,size"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({
            "id": "drv-1",
            "md5Checksum": md5_ok,
            "size": len_ok,
        })))
        .mount(&server_ok)
        .await;

    let mut cli_ok = ClienteDrive::new(
        format!("{}/token", server_ok.uri()),
        format!("{}/drive/v3", server_ok.uri()),
        "cid",
        "csec",
    )
    .unwrap()
    .com_upload_base_url(format!("{}/upload/drive/v3", server_ok.uri()));
    cli_ok.access_token = "tok".into();

    let id = cli_ok
        .enviar_arquivo_e_confirmar(
            "pasta-1",
            "foto_1.jxl",
            "image/jxl",
            conteudo,
            "obra-1",
            "foto-1",
            "sha-1",
            &md5_ok,
            &CofreMemoria,
        )
        .await
        .unwrap();
    assert_eq!(id, "drv-1");

    // 2. Deve falhar se o Drive devolver MD5 diferente
    let server_bad = MockServer::start().await;
    Mock::given(method("GET"))
        .and(path("/drive/v3/files"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({ "files": [] })))
        .mount(&server_bad)
        .await;
    Mock::given(method("POST"))
        .and(path("/upload/drive/v3/files"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({ "id": "drv-bad" })))
        .mount(&server_bad)
        .await;
    Mock::given(method("GET"))
        .and(path("/drive/v3/files/drv-bad"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({
            "id": "drv-bad",
            "md5Checksum": "00000000000000000000000000000000",
            "size": "999",
        })))
        .mount(&server_bad)
        .await;

    let mut cli_bad = ClienteDrive::new(
        format!("{}/token", server_bad.uri()),
        format!("{}/drive/v3", server_bad.uri()),
        "cid",
        "csec",
    )
    .unwrap()
    .com_upload_base_url(format!("{}/upload/drive/v3", server_bad.uri()));
    cli_bad.access_token = "tok".into();

    let err = cli_bad
        .enviar_arquivo_e_confirmar(
            "pasta-1",
            "foto_1.jxl",
            "image/jxl",
            conteudo,
            "obra-1",
            "foto-1",
            "sha-1",
            &md5_ok,
            &CofreMemoria,
        )
        .await
        .unwrap_err();
    assert!(matches!(err, ErroDrive::Validacao(_)));
}

#[test]
fn merge_obra_combina_itens_entre_pc_e_android_sem_perdas() {
    let mut local = criar_obra("OBRA COMPARTILHADA", TipoObra::Obra, "pc", "pc-1", "2026-12-16T08:00:00Z");
    local.fotos.push(Foto {
        id: "f-pc".into(),
        contexto: ContextoFoto::Obra,
        arquivo: "foto_pc.jxl".into(),
        file_id: None,
        sha256: "s1".into(),
        md5: "m1".into(),
        bytes: 100,
        formato: "jxl".into(),
        jpeg_original_bytes: None,
        capturada_em: "2026-12-16T08:01:00Z".into(),
        atualizado_em: "2026-12-16T08:01:00Z".into(),
        aparelho: "pc-1".into(),
        estado_envio: "SO_NO_APARELHO".into(),
        excluido_em: None,
    });

    let mut remoto = local.clone();
    remoto.versao = 2;
    remoto.atualizado_em = "2026-12-16T08:02:00Z".into();
    remoto.atualizado_por = "android-1".into();
    remoto.drive_pasta_id = Some("drv-pasta".into());
    remoto.fotos.clear();
    remoto.fotos.push(Foto {
        id: "f-and".into(),
        contexto: ContextoFoto::AcessoObra,
        arquivo: "foto_and.jpg".into(),
        file_id: Some("drv-f-and".into()),
        sha256: "s2".into(),
        md5: "m2".into(),
        bytes: 200,
        formato: "jpg".into(),
        jpeg_original_bytes: None,
        capturada_em: "2026-12-16T08:02:00Z".into(),
        atualizado_em: "2026-12-16T08:02:00Z".into(),
        aparelho: "android-1".into(),
        estado_envio: "confirmado".into(),
        excluido_em: None,
    });
    remoto.notas.push(Nota {
        id: "n-and".into(),
        tipo: TipoNota::Nota,
        origem: OrigemNota::Obra,
        texto: "Nota do celular".into(),
        desenho: None,
        midia: None,
        drive_midia_file_id: None,
        ordem: 0,
        criada_em: "2026-12-16T08:02:00Z".into(),
        atualizado_em: "2026-12-16T08:02:00Z".into(),
        atualizado_por: "android-1".into(),
        versao: 1,
        sincronizada_versao: 1,
        historico: vec![],
        excluido_em: None,
    });

    let merged = merge_obra(&local, &remoto);
    assert_eq!(merged.fotos.len(), 2);
    assert_eq!(merged.notas.len(), 1);
    assert_eq!(merged.drive_pasta_id.as_deref(), Some("drv-pasta"));
}

#[test]
fn desarquivar_e_arquivar_valem_em_todos_os_aparelhos() {
    let base = criar_obra("OBRA ARQUIVO", TipoObra::Obra, "pc", "pc-1", "2026-12-01T08:00:00Z");
    // PC arquivou à mão no dia 10.
    let mut pc = base.clone();
    pc.arquivada_em = Some("2026-12-10T09:00:00.000Z".into());
    pc.versao = 2;
    // Android desarquivou depois, no dia 12 (data sem milissegundos, como o Android grava).
    let mut android = pc.clone();
    android.arquivada_em = None;
    android.ciclo_em = Some("2026-12-12T10:00:00Z".into());
    android.versao = 3;
    // No PC, a junção com o Drive traz o desarquivar do Android.
    let m = merge_obra(&pc, &android);
    assert_eq!(m.arquivada_em, None);
    assert_eq!(m.ciclo_em.as_deref(), Some("2026-12-12T10:00:00Z"));
    // E no sentido contrário também não volta a ficar arquivada.
    let m2 = merge_obra(&android, &pc);
    assert_eq!(m2.arquivada_em, None);
    assert_eq!(m2.ciclo_em.as_deref(), Some("2026-12-12T10:00:00Z"));
    // Arquivar de novo depois do desarquivar ganha.
    let mut pc2 = m.clone();
    pc2.arquivada_em = Some("2026-12-13T08:00:00.000Z".into());
    assert_eq!(merge_obra(&android, &pc2).arquivada_em.as_deref(), Some("2026-12-13T08:00:00.000Z"));
    // Data ilegível vinda de fora não desfaz nada.
    let mut lixo = android.clone();
    lixo.ciclo_em = Some("amanhã".into());
    assert_eq!(merge_obra(&pc2, &lixo).arquivada_em.as_deref(), Some("2026-12-13T08:00:00.000Z"));
}

#[test]
fn foto_girada_num_aparelho_vence_e_ainda_sobe_ao_drive() {
    let mut local = criar_obra("OBRA GIRO", TipoObra::Obra, "pc", "pc-1", "2026-12-20T08:00:00Z");
    let foto = Foto {
        id: "f1".into(),
        contexto: ContextoFoto::Obra,
        arquivo: "foto_f1.jxl".into(),
        file_id: Some("drv-velho".into()),
        sha256: "s-velho".into(),
        md5: "m-velho".into(),
        bytes: 100,
        formato: "jxl".into(),
        jpeg_original_bytes: None,
        capturada_em: "2026-12-20T08:01:00Z".into(),
        atualizado_em: "2026-12-20T08:01:00Z".into(),
        aparelho: "android-1".into(),
        estado_envio: "confirmado".into(),
        excluido_em: None,
    };
    let remoto_obra = {
        let mut r = local.clone();
        r.fotos.push(foto.clone());
        r
    };
    // No PC a foto foi girada: arquivo novo, ainda só no aparelho.
    let mut girada = foto.clone();
    girada.arquivo = "foto_f1_ab12cd34.jxl".into();
    girada.sha256 = "s-novo".into();
    girada.atualizado_em = "2026-12-21T10:00:00Z".into();
    girada.estado_envio = "SO_NO_APARELHO".into();
    local.fotos.push(girada);

    let m = merge_obra(&local, &remoto_obra);
    let f = &m.fotos[0];
    assert_eq!(f.arquivo, "foto_f1_ab12cd34.jxl");
    assert_eq!(f.sha256, "s-novo");
    // O "confirmado" do arquivo velho não pode marcar o novo como enviado.
    assert_eq!(f.estado_envio, "SO_NO_APARELHO");
    // O file_id velho fica para ir à lixeira do Drive depois do envio.
    assert_eq!(f.file_id.as_deref(), Some("drv-velho"));

    // No outro aparelho, a versão velha local perde para a girada que veio do Drive.
    let mut ja_enviada = m.fotos[0].clone();
    ja_enviada.estado_envio = "confirmado".into();
    ja_enviada.file_id = Some("drv-novo".into());
    let mut drive = remoto_obra.clone();
    drive.fotos[0] = ja_enviada;
    let no_android = merge_obra(&remoto_obra, &drive);
    assert_eq!(no_android.fotos[0].arquivo, "foto_f1_ab12cd34.jxl");
    assert_eq!(no_android.fotos[0].file_id.as_deref(), Some("drv-novo"));
    assert_eq!(no_android.fotos[0].estado_envio, "confirmado");
}

#[test]
fn link_da_pasta_da_planilha_nao_some_na_juncao() {
    use obra_core::rules::job::criar_obra;
    use obra_core::sync::merge_obra;
    let link = Some("https://drive.google.com/drive/folders/abc".to_string());
    let mut local = criar_obra("Obra", obra_core::model::TipoObra::Obra, "pc", "pc-1", "2026-12-22T10:00:00Z");
    let mut remoto = local.clone();
    remoto.versao = local.versao + 1;
    remoto.atualizado_em = "2026-12-22T11:00:00Z".into();

    // O outro aparelho (mais novo) não conhece o link: o daqui fica.
    local.link_pasta_planilha = link.clone();
    assert_eq!(merge_obra(&local, &remoto).link_pasta_planilha, link);

    // O link chega pelo outro aparelho: passa a valer aqui também.
    local.link_pasta_planilha = None;
    remoto.link_pasta_planilha = link.clone();
    assert_eq!(merge_obra(&local, &remoto).link_pasta_planilha, link);
}

#[test]
fn juntar_texto_como_o_git() {
    use obra_core::sync::juntar_texto as j;
    assert_eq!(j("a", "a", "b"), "b"); // só o outro mudou
    assert_eq!(j("a", "b", "a"), "b"); // só quem vence mudou
    assert_eq!(j("a", "a\nb", "a\nc"), "a\nb\nc");
    assert_eq!(j("a", "a\nb", "a\nb\nc"), "a\nb\nc"); // um contém o outro
    assert_eq!(j("a\nx", "a\nb", "a\nx\nc"), "a\nb\nc"); // a linha apagada não volta
    assert_eq!(j("", "um", "dois"), "um\ndois");
}

#[tokio::test]
async fn lista_todas_as_paginas_e_so_pede_planilhas() {
    use wiremock::matchers::{query_param, query_param_is_missing};

    let q = "mimeType='application/vnd.google-apps.spreadsheet' and trashed=false";
    let server = MockServer::start().await;
    Mock::given(method("GET"))
        .and(path("/drive/v3/files"))
        .and(query_param("q", q))
        .and(query_param_is_missing("pageToken"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({
            "nextPageToken": "p2", "files": [{ "id": "a", "name": "Medidas" }, { "id": "sem-nome" }]
        })))
        .expect(1)
        .mount(&server)
        .await;
    Mock::given(method("GET"))
        .and(path("/drive/v3/files"))
        .and(query_param("q", q))
        .and(query_param("pageToken", "p2"))
        .respond_with(ResponseTemplate::new(200).set_body_json(serde_json::json!({ "files": [{ "id": "b", "name": "Agenda" }] })))
        .expect(1)
        .mount(&server)
        .await;
    let mut cli = ClienteDrive::new(format!("{}/token", server.uri()), format!("{}/drive/v3", server.uri()), "cid", "csec").unwrap();
    cli.access_token = "tok".into();
    let nomes: Vec<_> = cli.listar_planilhas(&CofreMemoria).await.unwrap().into_iter().map(|p| p.nome).collect();
    assert_eq!(nomes, ["Medidas", "Agenda"]);
}
