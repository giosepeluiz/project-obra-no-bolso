use std::collections::BTreeMap;

use obra_core::catalog::{ler as ler_catalogo, ItemCatalogo};
use obra_core::items::{itens_de_fabrica, ItemChecklist, Resposta};
use obra_core::model::{
    Anexo, Apartamento, ChaveConfig, Conferencia, ConfigSincronizada, ContextoFoto,
    CoordenadaCapturada, DesenhoMeta, Equipamento, EstadoConferencia, EstadoObra, Foto,
    IndiceGeral, IndiceLixeira, ItemLixeira, LogotipoConfig, MidiaNota, ModoEquipamentosPredio,
    MotivoHistorico, Nota, Obra, OrigemEquipamento, OrigemNota, OrigemPlanilhaObra,
    PlanilhaVinculada, Predio, ResumoObraIndice, ContagensObra, Tecnico, TipoNota, TipoObra,
    VideoAcesso, VinculoEquipamento,
};
use obra_core::rules::job::{categorias_iniciais, criar_obra};

fn assert_sem_chaves_legadas(json: &str, proibidas: &[&str]) {
    for chave in proibidas {
        let padrao = format!("\"{chave}\":");
        assert!(
            !json.contains(&padrao),
            "JSON serializado não deveria conter chave legada {padrao} em: {json}"
        );
    }
}

#[test]
fn obra_serializa_apenas_em_ingles_e_le_legado_em_portugues() {
    let t = "2026-12-16T10:00:00.000Z";
    let mut obra = criar_obra("FO 1234 - JOAO SILVA", TipoObra::Predio, "pc", "pc-1", t);
    obra.estado = EstadoObra::EmObra;
    obra.dados.orc.valor = "ORC 26/100".into();
    obra.dados.dono_da_obra.valor = "Maria Silva".into();
    obra.dados.telefone_dono.valor = "912345678".into();
    obra.dados.frentes.valor = "2 cm polidas".into();
    obra.localizacao.capturada = Some(CoordenadaCapturada {
        lat: 38.76812,
        lon: -9.16594,
        precisao_m: 4.5,
        leituras: 3,
        ajustada_a_mao: false,
        capturada_em: t.into(),
        atualizado_em: t.into(),
        endereco: "Rua Teste 10".into(),
        codigo_postal: "1000-001".into(),
        link: "https://coordenadas.arqueirover.de/?c=38.768120,-9.165940".into(),
    });
    obra.fotos.push(Foto {
        id: "f1".into(),
        contexto: ContextoFoto::DesenhoTecnico,
        arquivo: "DESENHO_001.jxl".into(),
        file_id: Some("drv-f1".into()),
        sha256: "sha".into(),
        md5: "md5".into(),
        bytes: 1200,
        formato: "jxl".into(),
        jpeg_original_bytes: Some(2400),
        capturada_em: t.into(),
        atualizado_em: t.into(),
        aparelho: "pc-1".into(),
        estado_envio: "CONFIRMADO".into(),
        excluido_em: None,
    });
    obra.videos_acesso.push(VideoAcesso {
        id: "v1".into(),
        arquivo: "ACESSO_001.mp4".into(),
        file_id: None,
        sha256: "vsha".into(),
        md5: "vmd5".into(),
        bytes: 5000,
        duracao_ms: 4200,
        comprimido: true,
        audio_mutado: true,
        criado_em: t.into(),
        atualizado_em: t.into(),
        aparelho: "android-1".into(),
        estado_envio: "PREPARADO".into(),
        excluido_em: None,
    });
    obra.equipamentos.push(Equipamento {
        id: "eq1".into(),
        categoria: "placa".into(),
        rotulo: "Placa".into(),
        marca: "Bosch".into(),
        modelo: "PXE651FC1E".into(),
        referencia: "REF1".into(),
        instalacao: "SUPERIOR".into(),
        origem: OrigemEquipamento::Fornecido,
        medida_corte: "56.0 x 49.0".into(),
        observacao: "Inducao".into(),
        fotos: vec!["f1".into()],
        nota_id: None,
        vinculo_de: Some(VinculoEquipamento {
            apartamento_id: "ap1".into(),
            equipamento_id: "eq0".into(),
        }),
        substitui_id: None,
        criado_em: t.into(),
        atualizado_em: t.into(),
        atualizado_por: "pc-1".into(),
        versao: 1,
        sincronizada_versao: 1,
        historico: Vec::new(),
        excluido_em: None,
    });
    obra.notas.push(Nota {
        id: "n1".into(),
        tipo: TipoNota::SolicitarCliente,
        origem: OrigemNota::AcessoObra,
        texto: "Confirmar largura do portao".into(),
        desenho: Some(DesenhoMeta {
            png: "n1.png".into(),
            tracos: "[]".into(),
            fundo_foto_id: Some("f1".into()),
            quadriculado: true,
        }),
        midia: Some(MidiaNota {
            arquivo: "audio_n1.m4a".into(),
            sha256: "asha".into(),
            bytes: 320,
            duracao_ms: 1500,
        }),
        drive_midia_file_id: None,
        ordem: 0,
        criada_em: t.into(),
        atualizado_em: t.into(),
        atualizado_por: "pc-1".into(),
        versao: 1,
        sincronizada_versao: 0,
        historico: Vec::new(),
        excluido_em: None,
    });
    obra.acesso_nota_ids.push("n1".into());
    obra.conferencia = Conferencia {
        regua: Some(EstadoConferencia::Sim),
        centros: Some(EstadoConferencia::Falta),
        rt_forra: Some(EstadoConferencia::Na),
        equipamentos: None,
        acesso: Some(EstadoConferencia::Sim),
        solicitar: None,
        itens: BTreeMap::from([("medidas".to_string(), EstadoConferencia::Sim)]),
        assinatura_cliente: Some("sig.png".into()),
        assinatura_em: Some(t.into()),
        atualizado_em: Some(t.into()),
    };
    obra.itens
        .responder(
            "doseador",
            Resposta {
                tem: Some(true),
                lado: Some("esquerda".into()),
                nivel: Some("dificil".into()),
                obs: "Ao lado da cuba".into(),
            },
        )
        .unwrap();
    obra.predio = Some(Predio {
        equipamentos_no: ModoEquipamentosPredio::Apartamento,
        apartamentos: vec![Apartamento {
            id: "ap1".into(),
            nome: "1º ESQ".into(),
            ordem: "1".into(),
            pasta_id: None,
            fotos: Vec::new(),
            notas: Vec::new(),
            conferencia: Conferencia::default(),
            equipamentos: Vec::new(),
            criado_em: t.into(),
            atualizado_em: t.into(),
            excluido_em: None,
        }],
    });
    obra.anexos.push(Anexo {
        id: "an1".into(),
        arquivo: "planta.pdf".into(),
        nome_original: "planta.pdf".into(),
        file_id: None,
        sha256: "psha".into(),
        bytes: 999,
        criado_em: t.into(),
        atualizado_em: t.into(),
        excluido_em: None,
        tipo: Some("project".into()),
        equipamento_id: None,
    });
    obra.planilha = Some(OrigemPlanilhaObra {
        spreadsheet_id: "sp1".into(),
        aba: "SEMANA 50".into(),
        linha: 12,
        importada_em: t.into(),
    });

    let json = serde_json::to_string(&obra).unwrap();
    assert_sem_chaves_legadas(
        &json,
        &[
            "esquema",
            "dados",
            "estado",
            "fotos",
            "notas",
            "equipamentos",
            "conferencia",
            "localizacao",
            "criadoEm",
            "criadaEm",
            "atualizadoEm",
            "atualizadoPor",
            "valor",
            "respostas",
            "tem",
            "lado",
            "nivel",
            "historico",
            "regua",
            "centros",
            "rtForra",
            "assinaturaCliente",
            "predio",
            "apartamentos",
            "anexos",
            "planilha",
            "videosAcesso",
            "acessoNotaIds",
            "drivePastaId",
            "driveObraJsonId",
            "soPlanilha",
        ],
    );

    let val: serde_json::Value = serde_json::from_str(&json).unwrap();
    assert_eq!(val["type"], "building");
    assert_eq!(val["status"], "in_progress");
    assert_eq!(val["photos"][0]["context"], "technical_drawing");
    assert_eq!(val["appliances"][0]["origin"], "company");
    assert_eq!(val["notes"][0]["type"], "request_client");
    assert_eq!(val["notes"][0]["origin"], "access");
    assert_eq!(val["review"]["ruler"], "yes");
    assert_eq!(val["review"]["centers"], "missing");
    assert_eq!(val["items"]["answers"]["doseador"]["side"], "left");
    assert_eq!(val["items"]["answers"]["doseador"]["level"], "hard");
    assert_eq!(val["building"]["appliancesAt"], "apartment");

    // Desserialização de legado em português (obra.json antigo)
    let legado_pt = serde_json::json!({
        "esquema": 1,
        "id": "job-legado",
        "tipo": "obra",
        "estado": "preparada",
        "origem": "pc",
        "criadoEm": t,
        "atualizadoEm": t,
        "atualizadoPor": "pc-0",
        "versao": 3,
        "dados": {
            "nome": { "valor": "FO 999 - LEGADO", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "fo": { "valor": "999", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "orc": { "valor": "ORC 1", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "cliente": { "valor": "Cliente PT", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "donoDaObra": { "valor": "Dono PT", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "telefone": { "valor": "911111111", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "contato": { "valor": "Ana", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "material": { "valor": "Granito", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "espessura": { "valor": "2", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "frentes": { "valor": "2", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "instalacao": { "valor": "Superior", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "pormenores": { "valor": "Obs", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "dataVisita": { "valor": "2026-12-20", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "tecnico": { "valor": "Giosepe", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] },
            "morada": { "valor": "Lisboa", "criadoEm": t, "atualizadoEm": t, "atualizadoPor": "pc-0", "versao": 1, "historico": [] }
        },
        "fotos": [{
            "id": "pf1",
            "contexto": "acesso_obra",
            "arquivo": "ACESSO_1.jxl",
            "sha256": "s",
            "md5": "m",
            "bytes": 500,
            "formato": "jxl",
            "capturadaEm": t,
            "atualizadoEm": t,
            "aparelho": "and",
            "estadoEnvio": "CONFIRMADO"
        }],
        "notas": [{
            "id": "pn1",
            "tipo": "alerta",
            "origem": "acesso_obra",
            "texto": "Cuidado degrau",
            "criadaEm": t,
            "atualizadoEm": t,
            "atualizadoPor": "and",
            "versao": 1
        }],
        "equipamentos": [{
            "id": "pe1",
            "categoria": "placa",
            "rotulo": "Placa",
            "marca": "Teka",
            "modelo": "IZ 6320",
            "referencia": "",
            "instalacao": "SUPERIOR",
            "origem": "cliente",
            "medidaCorte": "56.0x49.0",
            "observacao": "",
            "criadoEm": t,
            "atualizadoEm": t,
            "atualizadoPor": "and",
            "versao": 1
        }],
        "conferencia": {
            "regua": "sim",
            "centros": "falta",
            "assinaturaCliente": "sig_pt.png",
            "itens": { "medidas": "sim" }
        },
        "itens": {
            "respostas": {
                "doseador": { "tem": true, "lado": "direita", "obs": "Obs PT" }
            },
            "historico": []
        },
        "drivePastaId": "drv-p",
        "driveObraJsonId": "drv-j",
        "soPlanilha": true
    })
    .to_string();

    let mut lida: Obra = serde_json::from_str(&legado_pt).unwrap();
    assert_eq!(lida.tipo, TipoObra::Obra);
    assert_eq!(lida.estado, EstadoObra::Preparada);
    assert_eq!(lida.dados.nome.valor, "FO 999 - LEGADO");
    assert_eq!(lida.fotos[0].contexto, ContextoFoto::AcessoObra);
    assert_eq!(lida.notas[0].tipo, TipoNota::Alerta);
    assert_eq!(lida.notas[0].origem, OrigemNota::AcessoObra);
    assert_eq!(lida.equipamentos[0].origem, OrigemEquipamento::Cliente);
    assert_eq!(lida.conferencia.regua, Some(EstadoConferencia::Sim));
    assert_eq!(lida.conferencia.centros, Some(EstadoConferencia::Falta));
    assert_eq!(lida.conferencia.assinatura_cliente.as_deref(), Some("sig_pt.png"));
    assert_eq!(lida.itens.respostas["doseador"].lado.as_deref(), Some("direita"));
    assert!(lida.so_planilha);

    // Re-serialização do legado sai 100% em inglês (migrando ao gravar)
    lida.itens
        .responder(
            "triturador",
            Resposta {
                tem: Some(true),
                lado: Some("esquerda".into()),
                ..Default::default()
            },
        )
        .unwrap();
    let re_en = serde_json::to_string(&lida).unwrap();
    assert_sem_chaves_legadas(&re_en, &["esquema", "dados", "estado", "fotos", "respostas"]);
    let re_val: serde_json::Value = serde_json::from_str(&re_en).unwrap();
    assert_eq!(re_val["status"], "prepared");
    assert_eq!(re_val["items"]["answers"]["triturador"]["side"], "left");
}

#[test]
fn config_indice_lixeira_e_catalogo_em_ingles_com_fallback_pt() {
    let t = "2026-12-16T10:00:00.000Z";
    let cfg = ConfigSincronizada {
        esquema: 1,
        tema: ChaveConfig::nova("escuro".into(), "pc-1", t),
        fonte: ChaveConfig::nova("medio".into(), "pc-1", t),
        idioma: ChaveConfig::nova("pt-BR".into(), "pc-1", t),
        idioma_pastas: ChaveConfig::nova("pt".into(), "pc-1", t),
        logotipo: ChaveConfig::nova(
            Some(LogotipoConfig {
                arquivo: "logo.png".into(),
                file_id: Some("flogo".into()),
                sha256: "lsha".into(),
            }),
            "pc-1",
            t,
        ),
        logotipo_canto: ChaveConfig::nova("sd".into(), "pc-1", t),
        jpeg_xl: ChaveConfig::nova(true, "pc-1", t),
        dados_moveis: ChaveConfig::nova(false, "pc-1", t),
        animacoes: Some(ChaveConfig::nova(true, "pc-1", t)),
        tecnico_agenda: ChaveConfig::nova("Giosepe".into(), "pc-1", t),
        planilhas: ChaveConfig::nova(
            vec![PlanilhaVinculada {
                spreadsheet_id: "sp-1".into(),
                nome: "AGENDA".into(),
                dono: "Giosepe".into(),
                ativa: true,
                adicionada_em: t.into(),
                ultima_leitura_em: None,
            }],
            "pc-1",
            t,
        ),
        nome_raiz: ChaveConfig::nova("OBRA NO BOLSO".into(), "pc-1", t),
        categorias_equipamento: ChaveConfig::nova(categorias_iniciais("pc-1", t), "pc-1", t),
        tecnicos: Some(ChaveConfig::nova(
            vec![Tecnico {
                id: "t1".into(),
                nome: "Giosepe".into(),
                excluido_em: None,
            }],
            "pc-1",
            t,
        )),
        itens_checklist: Some(ChaveConfig::nova(itens_de_fabrica(), "pc-1", t)),
        rotulo_fo: Some(ChaveConfig::nova("FO".into(), "pc-1", t)),
        itens_conferencia: None,
        intervalo_sincronia_min: Some(ChaveConfig::nova(15, "pc-1", t)),
        intervalo_base_min: None,
        dias_arquivo: None,
        ordem_apartamentos: None,
    };
    let cfg_json = serde_json::to_string(&cfg).unwrap();
    assert_sem_chaves_legadas(
        &cfg_json,
        &[
            "esquema",
            "tema",
            "fonte",
            "idioma",
            "idiomaPastas",
            "logotipo",
            "dadosMoveis",
            "tecnicoAgenda",
            "planilhas",
            "nomeRaiz",
            "categoriasEquipamento",
            "tecnicos",
            "itensChecklist",
            "padraoFabrica",
            "rotulo",
        ],
    );

    // IndiceGeral + IndiceLixeira em inglês e fallback PT
    let idx = IndiceGeral {
        esquema: 1,
        obras: vec![ResumoObraIndice {
            id: "o1".into(),
            nome: "FO 10 - TESTE".into(),
            pasta_id: Some("p1".into()),
            estado: EstadoObra::Concluida,
            tipo: TipoObra::Obra,
            data_visita: "2026-12-20".into(),
            contagens: ContagensObra {
                fotos: 2,
                equipamentos: 1,
                notas: 3,
            },
            criado_em: t.into(),
            atualizado_em: t.into(),
            atualizado_por: "pc-1".into(),
            versao: 2,
            excluido_em: None,
        }],
        uso_categorias: BTreeMap::from([("placa".to_string(), 4)]),
        atualizado_em: t.into(),
    };
    let idx_json = serde_json::to_string(&idx).unwrap();
    assert_sem_chaves_legadas(&idx_json, &["obras", "usoCategorias", "pastaId", "contagens", "fotos"]);

    let idx_legado = serde_json::json!({
        "esquema": 1,
        "obras": [{
            "id": "o1",
            "nome": "FO 10",
            "pastaId": "p1",
            "estado": "concluida",
            "tipo": "predio",
            "dataVisita": "2026-12-20",
            "contagens": { "fotos": 1, "equipamentos": 2, "notas": 3 },
            "criadoEm": t,
            "atualizadoEm": t,
            "atualizadoPor": "pc",
            "versao": 1
        }],
        "usoCategorias": { "placa": 2 },
        "atualizadoEm": t
    })
    .to_string();
    let idx_lido: IndiceGeral = serde_json::from_str(&idx_legado).unwrap();
    assert_eq!(idx_lido.obras[0].estado, EstadoObra::Concluida);
    assert_eq!(idx_lido.obras[0].tipo, TipoObra::Predio);
    assert_eq!(idx_lido.uso_categorias["placa"], 2);

    let lix = IndiceLixeira {
        esquema: 1,
        itens: vec![ItemLixeira {
            item_id: "i1".into(),
            tipo: "job".into(),
            obra_id: "o1".into(),
            obra_nome: "FO 10".into(),
            descricao: "Apagada".into(),
            caminho_original: "/OBRA NO BOLSO".into(),
            pasta_original_id: None,
            nome_original: "FO 10".into(),
            movido_em: t.into(),
            movido_por: "pc".into(),
        }],
        atualizado_em: t.into(),
    };
    let lix_json = serde_json::to_string(&lix).unwrap();
    assert_sem_chaves_legadas(&lix_json, &["itens", "obraId", "obraNome", "caminhoOriginal", "movidoEm"]);

    let lix_legado = serde_json::json!({
        "esquema": 1,
        "itens": [{
            "itemId": "i1",
            "tipo": "obra",
            "obraId": "o1",
            "obraNome": "FO 10",
            "descricao": "Desc",
            "caminhoOriginal": "/ROOT",
            "nomeOriginal": "FO 10",
            "movidoEm": t,
            "movidoPor": "pc"
        }],
        "atualizadoEm": t
    })
    .to_string();
    let lix_lido: IndiceLixeira = serde_json::from_str(&lix_legado).unwrap();
    assert_eq!(lix_lido.itens[0].obra_id, "o1");

    // ItemCatalogo aceita lista JSON em inglês e legado PT
    let cat_en = ler_catalogo(r#"[{"brand":"Bosch","model":"PXE651","reference":"R1","category":"hobs","cutout":"56x49","type":"superior"}]"#).unwrap();
    let cat_pt = ler_catalogo(r#"[{"marca":"Bosch","modelo":"PXE651","referencia":"R1","categoria":"hobs","medida":"56x49","tipo":"superior"}]"#).unwrap();
    assert_eq!(cat_en, cat_pt);
    let cat_ser = serde_json::to_string(&ItemCatalogo {
        marca: "Teka".into(),
        modelo: "IZ 6320".into(),
        ..Default::default()
    })
    .unwrap();
    assert_sem_chaves_legadas(&cat_ser, &["marca", "modelo", "referencia", "medida"]);

    let chk_ser = serde_json::to_string(&ItemChecklist {
        id: "c1".into(),
        rotulo: "Teste".into(),
        grupo: "bancada".into(),
        tipo: "simNao".into(),
        padrao_fabrica: false,
        excluido_em: None,
    })
    .unwrap();
    assert_sem_chaves_legadas(&chk_ser, &["rotulo", "grupo", "tipo", "padraoFabrica"]);

    // MotivoHistorico serializa e desserializa aliases PT
    let motivo: MotivoHistorico = serde_json::from_str("\"edicao\"").unwrap();
    assert_eq!(motivo, MotivoHistorico::Edicao);
    assert_eq!(serde_json::to_string(&motivo).unwrap(), "\"edit\"");
}
