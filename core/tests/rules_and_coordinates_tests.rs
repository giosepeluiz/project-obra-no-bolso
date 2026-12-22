use std::collections::BTreeMap;

use obra_core::model::{
    agora_utc_iso, Apartamento, ContextoFoto, Equipamento, EquipamentoSnapshot, EstadoObra, Foto,
    IndiceLixeira, ModoEquipamentosPredio, MotivoHistorico, OrigemEquipamento, OrigemNota,
    TipoNota, TipoObra, VinculoEquipamento,
};
use obra_core::rules::coordinates::{
    extrair_coordenadas, gerar_link_canonico, resolver_link_curto_https, validar_coordenadas,
    ErroCoordenadas, ParCoordenadas, ResultadoExtracao,
};
use obra_core::rules::job::{
    abrir_no_android, adicionar_categoria, adicionar_nota_acesso_como_ponteiro,
    atualizar_equipamento_com_historico, categorias_iniciais, categorias_mais_usadas,
    concluir_retificacao, converter_vinculos_antes_de_apagar_apartamento, criar_obra,
    desvincular_equipamento, editar_categoria, editar_nota_com_historico,
    equipamentos_efetivos_apartamento, excluir_categoria, limpar_lixeira_definitivo,
    mover_foto_para_lixeira, normalizar_medida_cm, notas_acesso_por_ponteiro,
    ordenar_apartamentos, registrar_edicao_obra, restaurar_foto_da_lixeira, validar_adicao_foto,
    ErroRegraObra,
};
use obra_core::rules::folder::{
    caminho_exportacao_seguro, normalizar_nome_pasta, resolver_nome_duplicado,
};
use obra_core::sync::{merge_equipamentos, merge_notas, reconstruir_indice};
use proptest::prelude::*;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

fn foto_exemplo(id: &str, nome: &str) -> Foto {
    let t = "2026-12-12T10:00:00Z".to_string();
    Foto {
        id: id.into(),
        contexto: ContextoFoto::Obra,
        arquivo: nome.into(),
        file_id: Some(format!("drive-{id}")),
        sha256: "abc".into(),
        md5: "def".into(),
        bytes: 1000,
        formato: "jxl".into(),
        jpeg_original_bytes: Some(1500),
        capturada_em: t.clone(),
        atualizado_em: t,
        aparelho: "pixel-8".into(),
        estado_envio: "confirmado".into(),
        excluido_em: None,
    }
}

#[test]
fn t010_lixeira_restaura_e_limpa_sem_apagar_restaurado() {
    let mut obra = criar_obra("OBRA LIXEIRA", TipoObra::Obra, "android", "ap1", "2026-12-12T10:00:00Z");
    obra.fotos.push(foto_exemplo("f1", "OBRA_001.jxl"));
    obra.fotos.push(foto_exemplo("f2", "OBRA_002.jxl"));
    let mut lixeira = IndiceLixeira {
        esquema: 1,
        itens: Vec::new(),
        atualizado_em: agora_utc_iso(),
    };

    mover_foto_para_lixeira(&mut obra, &mut lixeira, "f1", "ap1", "2026-12-12T10:05:00Z").unwrap();
    mover_foto_para_lixeira(&mut obra, &mut lixeira, "f2", "ap1", "2026-12-12T10:06:00Z").unwrap();
    assert_eq!(lixeira.itens.len(), 2);

    restaurar_foto_da_lixeira(&mut obra, &mut lixeira, "f1", false, "2026-12-12T10:07:00Z").unwrap();
    let removidas = limpar_lixeira_definitivo(&mut obra, &mut lixeira);
    assert_eq!(removidas.len(), 1);
    assert_eq!(removidas[0].id, "f2");
    assert!(obra.fotos.iter().any(|f| f.id == "f1" && f.excluido_em.is_none()));
    assert!(!obra.fotos.iter().any(|f| f.id == "f2"));
}

#[test]
fn t020_e_t021_nomes_pasta_e_duplicados() {
    let r = normalizar_nome_pasta(Some("1287"), Some("Cozitraços"), "Ana/Ribeiro: *Teste*");
    assert_eq!(r.nome, "FO 1287 - COZITRAÇOS - ANA-RIBEIRO- -TESTE-");
    assert!(!r.truncado);

    assert_eq!(normalizar_nome_pasta(None, None, "nul").nome, "OBRA-NUL");
    assert_eq!(normalizar_nome_pasta(None, None, "   ").nome, "OBRA SEM NOME");
    assert_eq!(normalizar_nome_pasta(None, None, &"X".repeat(200)).nome.chars().count(), 120);

    let existentes = vec![
        "FO 1287 - COZITRAÇOS - ANA".to_string(),
        "FO 1287 - COZITRAÇOS - ANA (2)".to_string(),
    ];
    assert_eq!(
        resolver_nome_duplicado("FO 1287 - COZITRAÇOS - ANA", &existentes),
        "FO 1287 - COZITRAÇOS - ANA (3)"
    );
}

#[test]
fn t022_t023_t024_t032_limites_estados_historico_e_medidas() {
    assert!(validar_adicao_foto(49, ContextoFoto::Obra).is_ok());
    assert_eq!(
        validar_adicao_foto(50, ContextoFoto::Obra).unwrap_err(),
        ErroRegraObra::LimiteFotosAtingido(50)
    );
    assert!(validar_adicao_foto(9, ContextoFoto::Equipamento).is_ok());
    assert!(validar_adicao_foto(10, ContextoFoto::Equipamento).is_err());
    assert!(validar_adicao_foto(4, ContextoFoto::Fachada).is_ok());
    assert!(validar_adicao_foto(5, ContextoFoto::Fachada).is_err());
    assert!(validar_adicao_foto(9, ContextoFoto::Rascunho).is_ok());
    assert!(validar_adicao_foto(10, ContextoFoto::Rascunho).is_err());

    let mut obra = criar_obra("TESTE", TipoObra::Obra, "pc", "pc1", "2026-12-12T08:00:00Z");
    assert_eq!(obra.estado, EstadoObra::Preparada);
    abrir_no_android(&mut obra, "cel1", "2026-12-12T09:00:00Z");
    assert_eq!(obra.estado, EstadoObra::EmObra);
    concluir_retificacao(&mut obra, vec![], "cel1", "2026-12-12T10:00:00Z");
    assert_eq!(obra.estado, EstadoObra::Concluida);
    registrar_edicao_obra(&mut obra, "pc1", "2026-12-12T11:00:00Z");
    assert_eq!(obra.estado, EstadoObra::Concluida);
    assert_eq!(obra.conclusao.editada_apos_conclusao_em.as_deref(), Some("2026-12-12T11:00:00Z"));

    // Histórico limitado a 3 versões
    for i in 1..=5 {
        obra.dados
            .material
            .atualizar(format!("Material v{i}"), "pc1", "2026-12-12T12:00:00Z", MotivoHistorico::Edicao);
    }
    assert_eq!(obra.dados.material.historico.len(), 3);

    // T-032 separador decimal ponto
    assert_eq!(normalizar_medida_cm("0,8 cm"), "0.8 cm");
    assert_eq!(normalizar_medida_cm("2,5"), "2.5");
}

#[test]
fn t027_t028_t029_predio_apartamentos_e_vinculos() {
    let mut obra = criar_obra("PRÉDIO ALVALADE", TipoObra::Predio, "android", "cel1", "2026-12-12T09:00:00Z");
    let eq_orig = Equipamento {
        id: "eq-1".into(),
        categoria: "lava-loica".into(),
        rotulo: "Lava-loiça".into(),
        marca: "Franke".into(),
        modelo: "Maris".into(),
        referencia: "".into(),
        instalacao: "INFERIOR".into(),
        origem: OrigemEquipamento::Fornecido,
        medida_corte: "".into(),
        observacao: "".into(),
        fotos: vec!["f1".into()],
        nota_id: None,
        vinculo_de: None,
        substitui_id: None,
        criado_em: "2026-12-12T09:00:00Z".into(),
        atualizado_em: "2026-12-12T09:00:00Z".into(),
        atualizado_por: "cel1".into(),
        versao: 1,
        sincronizada_versao: 0,
        historico: vec![],
        excluido_em: None,
    };
    let eq_vinc = Equipamento {
        id: "eq-2".into(),
        vinculo_de: Some(VinculoEquipamento {
            apartamento_id: "apt-1d".into(),
            equipamento_id: "eq-1".into(),
        }),
        ..eq_orig.clone()
    };

    let mut apts = vec![
        Apartamento {
            id: "apt-10d".into(),
            nome: "BLOCO A – 10º DIREITO".into(),
            ordem: "".into(),
            pasta_id: None,
            fotos: vec![],
            notas: vec![],
            conferencia: Default::default(),
            equipamentos: vec![],
            criado_em: "2026-12-12T09:00:00Z".into(),
            atualizado_em: "2026-12-12T09:00:00Z".into(),
            excluido_em: None,
        },
        Apartamento {
            id: "apt-1e".into(),
            nome: "BLOCO A – 1º ESQUERDO".into(),
            ordem: "".into(),
            pasta_id: None,
            fotos: vec![],
            notas: vec![],
            conferencia: Default::default(),
            equipamentos: vec![eq_vinc],
            criado_em: "2026-12-12T09:00:00Z".into(),
            atualizado_em: "2026-12-12T09:00:00Z".into(),
            excluido_em: None,
        },
        Apartamento {
            id: "apt-rc".into(),
            nome: "BLOCO A – R/C FRENTE".into(),
            ordem: "".into(),
            pasta_id: None,
            fotos: vec![],
            notas: vec![],
            conferencia: Default::default(),
            equipamentos: vec![],
            criado_em: "2026-12-12T09:00:00Z".into(),
            atualizado_em: "2026-12-12T09:00:00Z".into(),
            excluido_em: None,
        },
        Apartamento {
            id: "apt-1d".into(),
            nome: "BLOCO A – 1º DIREITO".into(),
            ordem: "".into(),
            pasta_id: None,
            fotos: vec![],
            notas: vec![],
            conferencia: Default::default(),
            equipamentos: vec![eq_orig],
            criado_em: "2026-12-12T09:00:00Z".into(),
            atualizado_em: "2026-12-12T09:00:00Z".into(),
            excluido_em: None,
        },
    ];
    ordenar_apartamentos(&mut apts);
    assert_eq!(apts[0].id, "apt-rc");
    assert_eq!(apts[1].id, "apt-1e");
    assert_eq!(apts[2].id, "apt-1d");
    assert_eq!(apts[3].id, "apt-10d");

    obra.predio.as_mut().unwrap().apartamentos = apts;
    let efetivos = equipamentos_efetivos_apartamento(&obra, "apt-1e");
    assert_eq!(efetivos.len(), 1);
    assert_eq!(efetivos[0].marca, "Franke");

    // T-028 apagar origem converte vínculo
    let afetados = converter_vinculos_antes_de_apagar_apartamento(&mut obra, "apt-1d", "cel1", "2026-12-12T10:00:00Z");
    assert_eq!(afetados, vec!["BLOCO A – 1º ESQUERDO".to_string()]);
    assert!(obra.predio.as_ref().unwrap().apartamentos[1].equipamentos[0].vinculo_de.is_none());

    // Desvincular idempotente
    desvincular_equipamento(&mut obra, "apt-1e", "eq-2", "cel1", "2026-12-12T10:01:00Z").unwrap();

    // T-029 alternar para NoPredio oculta os dos apartamentos sem apagar
    obra.predio.as_mut().unwrap().equipamentos_no = ModoEquipamentosPredio::Predio;
    assert!(equipamentos_efetivos_apartamento(&obra, "apt-1e").is_empty());
    obra.predio.as_mut().unwrap().equipamentos_no = ModoEquipamentosPredio::Apartamento;
    assert_eq!(equipamentos_efetivos_apartamento(&obra, "apt-1e").len(), 1);
}

#[test]
fn t031_reconstruir_indice_e_novos_requisitos_acesso_e_categorias() {
    let mut obra = criar_obra("OBRA PONTEIRO", TipoObra::Obra, "android", "cel1", "2026-12-12T09:00:00Z");
    let nota_id = adicionar_nota_acesso_como_ponteiro(
        &mut obra,
        TipoNota::Alerta,
        "Escada estreita no 2º andar.".into(),
        "cel1",
        "2026-12-12T09:10:00Z",
    );
    assert_eq!(obra.notas.len(), 1);
    assert_eq!(obra.notas[0].origem, OrigemNota::AcessoObra);

    editar_nota_com_historico(
        &mut obra.notas[0],
        "Escada estreita no 2º andar; usar janela.".into(),
        "pc1",
        "2026-12-12T09:20:00Z",
        MotivoHistorico::Edicao,
    );
    let pelo_ponteiro = notas_acesso_por_ponteiro(&obra);
    assert_eq!(pelo_ponteiro.len(), 1);
    assert_eq!(pelo_ponteiro[0].id, nota_id);
    assert_eq!(pelo_ponteiro[0].texto, "Escada estreita no 2º andar; usar janela.");

    // Categorias editáveis inclusive iniciais
    let mut cats = categorias_iniciais("cel1", "2026-12-12T09:00:00Z");
    editar_categoria(&mut cats, "torneira", "Torneira misturadora", "Cozinha", "pc1", "2026-12-12T09:30:00Z").unwrap();
    let nova = adicionar_categoria(&mut cats, "Ilha cascata", "Cozinha", "pc1", "2026-12-12T09:31:00Z");
    excluir_categoria(&mut cats, "placa", "pc1", "2026-12-12T09:32:00Z").unwrap();
    assert!(!cats.iter().any(|c| c.id == "placa" && c.excluido_em.is_none()));
    assert!(cats.iter().any(|c| c.id == nova.id && c.excluido_em.is_none()));

    let mut uso = BTreeMap::new();
    uso.insert("torneira".to_string(), 15);
    assert_eq!(categorias_mais_usadas(&cats, &uso)[0].id, "torneira");

    // T-031 reconstruir índice
    let indice = reconstruir_indice(&[(obra, Some("folder-1".into()))]);
    assert_eq!(indice.obras.len(), 1);
    assert_eq!(indice.obras[0].contagens.notas, 1);

    // T-134 caminho exportação seguro
    let base = std::path::Path::new("C:\\Export");
    let destino = caminho_exportacao_seguro(base, r"..\..\Windows\System32");
    assert!(destino.starts_with(base));

    // Silenciar warning de função usada só em merge
    let _ = atualizar_equipamento_com_historico;
    let _ = EquipamentoSnapshot {
        categoria: "".into(),
        rotulo: "".into(),
        marca: "".into(),
        modelo: "".into(),
        referencia: "".into(),
        instalacao: "".into(),
        origem: OrigemEquipamento::Cliente,
        medida_corte: "".into(),
        observacao: "".into(),
    };
}

#[tokio::test]
async fn t033_coordenadas_todas_formas_canonico_e_aviso_sinal() {
    assert_eq!(
        gerar_link_canonico(38.76812, -9.16594),
        "https://coordenadas.arqueirover.de/?c=38.768120,-9.165940"
    );

    let casos = [
        "https://coordenadas.arqueirover.de/?c=38.753917,-8.956208",
        "https://coordenadas.arqueirover.de/?c=38.753917859551656%2C-8.956208118813263",
        "https://coordenadas.arqueirover.de/38.6199402,-9.0269219",
        "https://coordenadas.arqueirover.de/38.853747,%20-9.1421379",
        "https://coordenadas.arqueirover.de/38.52668865567138, -8.865465481257058",
        "https://coordenadas.arqueirover.de/c/38.5349,-9.0065",
        "https://coordenadas.arqueirover.de/coord/38.5349,-9.0065",
        "https://coordenadas.arqueirover.de/https://maps.google.com/maps?q=38.5349409%2C-9.006521&z=17",
        "https://coordenadas.arqueirover.de/https://waze.com/ul?ll=38.5349,-9.0065&navigate=yes",
        "https://coordenadas.arqueirover.de/https://maps.apple.com/?ll=38.5349,-9.0065",
        "https://maps.google.com/@38.76812,-9.16594,17z",
        "https://www.tomtom.com/en_gb/drive/maps-services/maps/?center=38.5349,-9.0065",
    ];
    for c in casos {
        match extrair_coordenadas(c).unwrap() {
            ResultadoExtracao::Coordenadas { par, .. } => {
                assert!((38.0..=39.0).contains(&par.lat), "Falhou lat em {c}");
                assert!((-10.0..=-8.0).contains(&par.lng), "Falhou lng em {c}");
                let canonico = gerar_link_canonico(par.lat, par.lng);
                assert!(canonico.starts_with("https://coordenadas.arqueirover.de/?c="));
            }
            outro => panic!("Esperava Coordenadas para {c}, veio {outro:?}"),
        }
    }

    // Link curto reconhecido como pendente
    let curto = extrair_coordenadas(
        "https://coordenadas.arqueirover.de/https://maps.app.goo.gl/B6kwLzPfcJHKHPeh6",
    )
    .unwrap();
    assert!(matches!(curto, ResultadoExtracao::LinkCurtoPendente { .. }));

    // Bloqueia SSRF http://localhost ao resolver link curto
    let server = MockServer::start().await;
    Mock::given(method("GET"))
        .and(path("/curto"))
        .respond_with(ResponseTemplate::new(302))
        .mount(&server)
        .await;
    assert_eq!(
        resolver_link_curto_https(&format!("{}/curto", server.uri()), 5)
            .await
            .unwrap_err(),
        ErroCoordenadas::UrlInsegura
    );

    // Caso real da planilha: 38.693292,9.2983144 -> deve disparar aviso de sinal de menos
    let refs = vec![ParCoordenadas {
        lat: 38.76812,
        lng: -9.16594,
    }];
    let val = validar_coordenadas(38.693292, 9.2983144, &refs);
    assert!(val.valida);
    assert_eq!(
        val.aviso.as_deref(),
        Some("Estas coordenadas parecem erradas (falta o sinal de menos?)")
    );

    let ok = validar_coordenadas(38.693292, -9.2983144, &refs);
    assert!(ok.valida);
    assert_eq!(ok.aviso, None);
}

proptest! {
    #[test]
    fn t025_merge_notas_comutativo_e_sem_perdas(
        textos_a in prop::collection::vec("[a-zA-Z0-9 ]{1,20}", 1..6),
        textos_b in prop::collection::vec("[a-zA-Z0-9 ]{1,20}", 1..6),
        apagada in prop::collection::vec(any::<bool>(), 1..6),
    ) {
        let len = textos_a.len().min(textos_b.len()).min(apagada.len());
        let mut notas_a = Vec::new();
        let mut notas_b = Vec::new();
        for i in 0..len {
            let id = format!("n-{i}");
            notas_a.push(obra_core::model::Nota {
                id: id.clone(),
                tipo: TipoNota::Nota,
                origem: OrigemNota::Obra,
                texto: textos_a[i].clone(),
                desenho: None,
                midia: None,
                drive_midia_file_id: None,
                ordem: 0,
                criada_em: format!("2026-12-12T10:0{i}:00Z"),
                atualizado_em: format!("2026-12-12T10:1{i}:00Z"),
                atualizado_por: "cel".into(),
                versao: 2,
                sincronizada_versao: 0,
                historico: vec![],
                excluido_em: if apagada[i] { Some("2026-12-12T10:15:00Z".into()) } else { None },
            });
            notas_b.push(obra_core::model::Nota {
                id,
                tipo: TipoNota::Nota,
                origem: OrigemNota::Obra,
                texto: textos_b[i].clone(),
                desenho: None,
                midia: None,
                drive_midia_file_id: None,
                ordem: 0,
                criada_em: format!("2026-12-12T10:0{i}:00Z"),
                atualizado_em: format!("2026-12-12T10:1{i}:00Z"),
                atualizado_por: "pc".into(),
                versao: 1,
                sincronizada_versao: 0,
                historico: vec![],
                excluido_em: None,
            });
        }
        let ab = merge_notas(&notas_a, &notas_b);
        let ba = merge_notas(&notas_b, &notas_a);
        prop_assert_eq!(ab.len(), len);
        prop_assert_eq!(ab.len(), ba.len());
        for i in 0..len {
            prop_assert_eq!(&ab[i].texto, &ba[i].texto);
            prop_assert_eq!(&ab[i].excluido_em, &ba[i].excluido_em);
        }
        let _ = merge_equipamentos(&[], &[]);
    }
}
