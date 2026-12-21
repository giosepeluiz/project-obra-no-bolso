use std::io::Cursor;

use base64::engine::general_purpose::STANDARD as BASE64;
use base64::Engine;
use obra_core::model::{
    Conferencia, ContextoFoto, EstadoConferencia, ModoEquipamentosPredio, OrigemNota, TipoNota,
};
use obra_core::rules::job::notas_acesso_por_ponteiro;
use obra_no_bolso_desktop_lib::update::validar_atualizacao_segura;
use obra_no_bolso_desktop_lib::commands::{
    adicionar_apartamento_impl, adicionar_categoria_impl, adicionar_nota_impl,
    adicionar_planilha_config_impl, apagar_dados_locais_seguro_impl,
    atualizar_conferencia_impl, atualizar_dados_obra_impl,
    atualizar_modo_equipamentos_predio_impl, concluir_obra_impl, criar_obra_impl,
    desvincular_equipamento_apartamento_impl, editar_categoria_impl, editar_nota_impl,
    enviar_arquivos_obra_impl, excluir_categoria_impl, exportar_dados_locais_impl,
    exportar_fotos_selecionadas_impl, exportar_pasta_obra_pc_impl, girar_fotos_impl, importar_dados_locais_impl,
    interpretar_coordenadas_com_banco, ler_desenho_data_url_impl, ler_foto_data_url_impl,
    ler_logotipo_empresa_data_url_impl, limpar_lixeira_definitivo_impl, listar_lixeira_impl,
    mover_foto_lixeira_impl, mover_obra_lixeira_impl, obter_bootstrap_impl, reordenar_notas_impl,
    restaurar_categorias_padrao_impl, restaurar_itens_lixeira_impl, salvar_equipamento_impl,
    salvar_logotipo_empresa_impl, salvar_nota_desenho_impl, vincular_equipamento_apartamento_impl,
    AtualizacaoObraInput, EquipamentoInput, NotaDesenhoInput, NovaObraInput,
};
use obra_no_bolso_desktop_lib::state::EstadoApp;
use sha2::{Digest, Sha256};
use tempfile::tempdir;

fn gerar_png_1x1_bytes() -> Vec<u8> {
    // PNG 1x1 válido mínimo gerado pelo encoder `image` indireto via assinatura + chunk IHDR/IDAT/IEND
    BASE64
        .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
        .unwrap()
}

#[test]
fn fluxo_completo_fases_1_2_3_e_regras_de_ouro() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), true).unwrap();

    // 1. Bootstrap modo local sem conta Google
    let boot = obter_bootstrap_impl(&estado).unwrap();
    assert!(boot.conta_google_conectada.is_none());
    assert!(boot.obras.is_empty());

    // 2. Criar obra no PC com coordenada errada sem sinal de menos (T-033)
    let res = criar_obra_impl(
        &estado,
        NovaObraInput {
            nome: "SILVA COZINHA".into(),
            eh_predio: false,
            fo: "998".into(),
            orc: "ORC 12".into(),
            cliente: "MARIA SILVA".into(),
            dono_da_obra: "".into(),
            telefone: "910000111".into(),
            telefone_dono: "".into(),
            contato: "Maria".into(),
            material: "Silestone".into(),
            espessura: "2".into(),
            frentes: "".into(),
            instalacao: "".into(),
            pormenores: "".into(),
            data_visita: "2026-12-12".into(),
            tecnico: "Giosepe".into(),
            morada: "Rua Teste 1".into(),
            coordenada_ou_link: "https://coordenadas.arqueirover.de/?c=38.693292,9.2983144".into(),
        },
    )
    .unwrap();
    assert_eq!(
        res.aviso_coordenada.as_deref(),
        Some("Estas coordenadas parecem erradas (falta o sinal de menos?)")
    );
    let obra_id = res.obra.id.clone();

    // 3. Nota de Acesso à obra como ponteiro único (sem duplicação em obra.notas)
    let obra_nota = adicionar_nota_impl(
        &estado,
        &obra_id,
        TipoNota::Nota,
        "Portão estreito 80 cm".into(),
        true,
    )
    .unwrap();
    assert_eq!(obra_nota.notas.len(), 1);
    assert_eq!(obra_nota.acesso_nota_ids.len(), 1);
    assert_eq!(obra_nota.notas[0].origem, OrigemNota::AcessoObra);
    assert_eq!(
        notas_acesso_por_ponteiro(&obra_nota)[0].texto,
        "Portão estreito 80 cm"
    );

    // Editar nota reflete no ponteiro e guarda histórico
    let nota_id = obra_nota.notas[0].id.clone();
    let obra_edit = editar_nota_impl(
        &estado,
        &obra_id,
        &nota_id,
        "Portão estreito 85 cm".into(),
    )
    .unwrap();
    assert_eq!(
        notas_acesso_por_ponteiro(&obra_edit)[0].texto,
        "Portão estreito 85 cm"
    );
    assert_eq!(obra_edit.notas[0].historico.len(), 1);

    // 4. Equipamento com medida em cm normalizada (vírgula -> ponto)
    let obra_eq = salvar_equipamento_impl(
        &estado,
        EquipamentoInput {
            obra_id: obra_id.clone(),
            equipamento_id: None,
            categoria: "placa".into(),
            rotulo: "Placa".into(),
            marca: "Bosch".into(),
            modelo: "PID651".into(),
            referencia: "".into(),
            instalacao: "À face".into(),
            origem_fornecido: false,
            medida_corte: "56,0 x 49,5".into(),
            observacao: "".into(),
            nota_id: None,
        },
    )
    .unwrap();
    assert_eq!(obra_eq.equipamentos[0].medida_corte, "56.0 x 49.5");

    // 5. CRUD completo de categorias inclusive categoria de fábrica + restauração
    let cats = editar_categoria_impl(&estado, "placa", "Placa Indução", "Cozinha").unwrap();
    assert!(cats.iter().any(|c| c.id == "placa" && c.rotulo == "Placa Indução"));
    let cats_del = excluir_categoria_impl(&estado, "placa").unwrap();
    assert!(cats_del
        .iter()
        .find(|c| c.id == "placa")
        .unwrap()
        .excluido_em
        .is_some());
    let cats_add = adicionar_categoria_impl(&estado, "Garrafeira", "Cozinha").unwrap();
    assert!(cats_add.iter().any(|c| c.rotulo == "Garrafeira" && !c.padrao_fabrica));
    let cats_rest = restaurar_categorias_padrao_impl(&estado).unwrap();
    assert!(cats_rest
        .iter()
        .find(|c| c.id == "placa")
        .unwrap()
        .excluido_em
        .is_none());

    // 6. Upload PNG + Desenho + Conferência + Logotipo SVG higienizado + Lixeira LIMPAR
    let png_path = dir.path().join("teste.png");
    let png_bytes = gerar_png_1x1_bytes();
    std::fs::write(&png_path, &png_bytes).unwrap();

    let up = enviar_arquivos_obra_impl(
        &estado,
        &obra_id,
        ContextoFoto::Obra,
        vec![png_path.to_string_lossy().to_string()],
        true,
    )
    .unwrap();
    assert_eq!(up.arquivos_adicionados, 1);
    let foto_id = up.obra.fotos[0].id.clone();
    let data_url = ler_foto_data_url_impl(&estado, &obra_id, &foto_id, false).unwrap();
    assert!(data_url.starts_with("data:image/png;base64,"));

    // Fase 2: Conferência e Desenho
    let _ = atualizar_conferencia_impl(
        &estado,
        &obra_id,
        Conferencia {
            regua: Some(EstadoConferencia::Sim),
            centros: Some(EstadoConferencia::Sim),
            ..Default::default()
        },
    )
    .unwrap();

    let obra_des = salvar_nota_desenho_impl(
        &estado,
        NotaDesenhoInput {
            obra_id: obra_id.clone(),
            nota_id: None,
            titulo: "Croqui bancada L".into(),
            png_base64: BASE64.encode(&png_bytes),
            tracos_json: "[]".into(),
            fundo_foto_id: Some(foto_id.clone()),
            quadriculado: true,
            limpar_com_historico: false,
        },
    )
    .unwrap();
    let nota_des_id = obra_des
        .notas
        .iter()
        .find(|n| n.tipo == TipoNota::Desenho)
        .unwrap()
        .id
        .clone();
    let desenho_png = obra_des
        .notas
        .iter()
        .find(|n| n.id == nota_des_id)
        .unwrap()
        .desenho
        .as_ref()
        .unwrap()
        .png
        .clone();
    assert!(ler_desenho_data_url_impl(&estado, &obra_id, &desenho_png)
        .unwrap()
        .starts_with("data:image/png;base64,"));

    // Fase 2: Logotipo SVG com script malicioso -> higienizado (`T-131`) e magic bytes inválidos -> recusados (`T-132`)
    let fake_png = dir.path().join("falso.png");
    std::fs::write(&fake_png, b"MZ-NOT-PNG").unwrap();
    assert!(salvar_logotipo_empresa_impl(&estado, &fake_png).is_err());

    let svg_sujo = dir.path().join("logo.svg");
    std::fs::write(
        &svg_sujo,
        br#"<svg xmlns="http://www.w3.org/2000/svg"><script>alert(1)</script><rect width="10" height="10" onclick="x()"/></svg>"#,
    )
    .unwrap();
    salvar_logotipo_empresa_impl(&estado, &svg_sujo).unwrap();
    let logo_url = ler_logotipo_empresa_data_url_impl(&estado).unwrap().unwrap();
    let decoded_svg = String::from_utf8(
        BASE64
            .decode(logo_url.split(',').next_back().unwrap())
            .unwrap(),
    )
    .unwrap();
    assert!(!decoded_svg.contains("<script"));
    assert!(!decoded_svg.contains("onclick"));

    // Fase 3: Exportação em ZIP e para pasta da obra no PC
    let zip_dest = dir.path().join("fotos.zip");
    assert_eq!(
        exportar_fotos_selecionadas_impl(&estado, &obra_id, std::slice::from_ref(&foto_id), &zip_dest, true).unwrap(),
        1
    );
    assert!(zip_dest.exists());

    let pasta_exp = dir.path().join("export_pc");
    let exp_res = exportar_pasta_obra_pc_impl(&estado, &obra_id, &pasta_exp).unwrap();
    assert_eq!(exp_res.fotos_exportadas, 1);
    assert!(std::path::Path::new(&exp_res.pasta_final)
        .join("RESUMO-OBRA.txt")
        .exists());

    // Foto é excluída diretamente sem ir para a Lixeira; somente obra inteira vai para a Lixeira.
    let (obra_sem_foto, lix_foto) = mover_foto_lixeira_impl(&estado, &obra_id, &foto_id).unwrap();
    assert!(obra_sem_foto.fotos.is_empty());
    assert!(lix_foto.itens.is_empty());

    // Lixeira (obra inteira): mover -> restaurar -> mover novamente -> recusar texto errado -> limpar com "LIMPAR"
    let lix1 = mover_obra_lixeira_impl(&estado, &obra_id).unwrap();
    assert_eq!(lix1.itens.len(), 1);
    let lix_rest = restaurar_itens_lixeira_impl(&estado, std::slice::from_ref(&obra_id)).unwrap();
    assert!(lix_rest.itens.is_empty());

    let _ = mover_obra_lixeira_impl(&estado, &obra_id).unwrap();
    assert!(limpar_lixeira_definitivo_impl(&estado, "apagar").is_err());
    assert_eq!(listar_lixeira_impl(&estado).unwrap().itens.len(), 1);
    assert_eq!(limpar_lixeira_definitivo_impl(&estado, "LIMPAR").unwrap(), 1);
    assert!(listar_lixeira_impl(&estado).unwrap().itens.is_empty());
    let obra_re = criar_obra_impl(
        &estado,
        NovaObraInput {
            nome: "COZINHA SILVA".into(),
            eh_predio: false,
            fo: "999".into(),
            orc: "".into(),
            cliente: "MARIA SILVA".into(),
            dono_da_obra: "".into(),
            telefone: "910000111".into(),
            telefone_dono: "".into(),
            contato: "Maria".into(),
            material: "Silestone".into(),
            espessura: "2".into(),
            frentes: "".into(),
            instalacao: "".into(),
            pormenores: "".into(),
            data_visita: "2026-12-12".into(),
            tecnico: "Giosepe".into(),
            morada: "Rua Teste 1".into(),
            coordenada_ou_link: "".into(),
        },
    )
    .unwrap();
    let obra_id = obra_re.obra.id;

    // Editar dados da obra mantém histórico + concluir obra
    let _ = atualizar_dados_obra_impl(
        &estado,
        AtualizacaoObraInput {
            telefone_dono: None,
            obra_id: obra_id.clone(),
            nome: None,
            fo: None,
            orc: None,
            cliente: Some("MARIA SILVA ALTERADA".into()),
            dono_da_obra: None,
            telefone: None,
            contato: None,
            material: None,
            espessura: None,
            frentes: None,
            instalacao: None,
            pormenores: None,
            data_visita: None,
            tecnico: None,
            morada: None,
            coordenada_ou_link: Some("https://maps.google.com/maps?q=38.768120,-9.165940".into()),
        },
    )
    .unwrap();
    let concluida = concluir_obra_impl(&estado, &obra_id, vec![]).unwrap();
    assert_eq!(concluida.dados.cliente.historico.len(), 1);
    assert!(concluida.conclusao.concluida_em.is_some());

    // Planilhas opcionais + Backup export/import + limpeza segura
    let cfg_pl = adicionar_planilha_config_impl(
        &estado,
        "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/edit",
        "Retificação 2027",
    )
    .unwrap();
    assert_eq!(cfg_pl.planilhas.valor.len(), 1);
    let backup = dir.path().join("backup.json");
    assert_eq!(exportar_dados_locais_impl(&estado, &backup).unwrap(), 1);
    apagar_dados_locais_seguro_impl(&estado).unwrap();
    assert_eq!(importar_dados_locais_impl(&estado, &backup).unwrap(), 1);

    // Fase 2: Prédio com apartamentos e vínculos
    let predio = criar_obra_impl(
        &estado,
        NovaObraInput {
            nome: "RESIDENCIAL AZUL".into(),
            eh_predio: true,
            fo: "1000".into(),
            orc: "".into(),
            cliente: "".into(),
            dono_da_obra: "".into(),
            telefone: "".into(),
            telefone_dono: "".into(),
            contato: "".into(),
            material: "".into(),
            espessura: "".into(),
            frentes: "".into(),
            instalacao: "".into(),
            pormenores: "".into(),
            data_visita: "".into(),
            tecnico: "".into(),
            morada: "".into(),
            coordenada_ou_link: "".into(),
        },
    )
    .unwrap()
    .obra;
    let p1 = adicionar_apartamento_impl(&estado, &predio.id, "2º DTO").unwrap();
    let p2 = adicionar_apartamento_impl(&estado, &predio.id, "1º ESQ").unwrap();
    assert_eq!(p2.predio.as_ref().unwrap().apartamentos[0].nome, "1º ESQ");
    assert_eq!(p1.predio.as_ref().unwrap().apartamentos.len(), 1);
    let _ = atualizar_modo_equipamentos_predio_impl(
        &estado,
        &predio.id,
        ModoEquipamentosPredio::Apartamento,
    )
    .unwrap();
    let _ = vincular_equipamento_apartamento_impl;
    let _ = desvincular_equipamento_apartamento_impl;
    let _ = Cursor::new(&png_bytes);
}

#[test]
fn t033_coordenadas_pc_e_atualizacao_anti_downgrade() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
    let banco = estado.banco.lock().unwrap();
    let r = interpretar_coordenadas_com_banco(&banco, "", "38.693292,9.2983144");
    assert!(r.encontrada);
    assert_eq!(
        r.aviso.as_deref(),
        Some("Estas coordenadas parecem erradas (falta o sinal de menos?)")
    );
    assert_eq!(
        r.link_canonico.as_deref(),
        Some("https://coordenadas.arqueirover.de/?c=38.693292,9.298314")
    );

    // Fase 3: Validador de atualização anti-downgrade e SHA-256
    let pacote = b"instalador-simulado-v0.4.0";
    let sha: String = Sha256::digest(pacote)
        .iter()
        .map(|b| format!("{b:02x}"))
        .collect();

    assert!(!validar_atualizacao_segura("0.3.0", "0.2.0", &sha, pacote).pode_atualizar);
    assert!(!validar_atualizacao_segura("0.3.0", "0.3.0", &sha, pacote).pode_atualizar);
    assert!(!validar_atualizacao_segura("0.3.0", "0.4.0", "0000", pacote).pode_atualizar);
    assert!(validar_atualizacao_segura("0.3.0", "0.4.0", &sha, pacote).pode_atualizar);
}

#[test]
fn reordenar_notas_persiste_ordem_e_versao() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
    let obra = criar_obra_impl(
        &estado,
        NovaObraInput {
            nome: "TESTE ORDEM".into(),
            eh_predio: false,
            fo: "808".into(),
            orc: "".into(),
            cliente: "Cliente Ordem".into(),
            dono_da_obra: "".into(),
            telefone: "".into(),
            telefone_dono: "".into(),
            contato: "".into(),
            material: "".into(),
            espessura: "".into(),
            frentes: "".into(),
            instalacao: "".into(),
            pormenores: "".into(),
            data_visita: "2026-12-17".into(),
            tecnico: "Giosepe".into(),
            morada: "".into(),
            coordenada_ou_link: "".into(),
        },
    )
    .unwrap()
    .obra;

    let o1 = adicionar_nota_impl(&estado, &obra.id, TipoNota::Nota, "Primeira".into(), false).unwrap();
    let o2 = adicionar_nota_impl(&estado, &obra.id, TipoNota::Nota, "Segunda".into(), false).unwrap();
    let o3 = adicionar_nota_impl(&estado, &obra.id, TipoNota::Nota, "Terceira".into(), false).unwrap();
    let ids_originais: Vec<String> = o3.notas.iter().map(|n| n.id.clone()).collect();
    assert_eq!(ids_originais.len(), 3);
    assert_eq!(o1.notas.len(), 1);
    assert_eq!(o2.notas.len(), 2);

    let invertida = vec![
        ids_originais[2].clone(),
        ids_originais[0].clone(),
        ids_originais[1].clone(),
    ];
    let reordenada = reordenar_notas_impl(&estado, &obra.id, &invertida).unwrap();
    assert_eq!(reordenada.notas[0].texto, "Terceira");
    assert_eq!(reordenada.notas[0].ordem, 0);
    assert_eq!(reordenada.notas[1].texto, "Primeira");
    assert_eq!(reordenada.notas[1].ordem, 1);
    assert_eq!(reordenada.notas[2].texto, "Segunda");
    assert_eq!(reordenada.notas[2].ordem, 2);

    // Miniatura usa pasta _thumbnails e recria sob demanda quando ausente
    let png_path = dir.path().join("foto_teste.png");
    std::fs::write(&png_path, gerar_png_1x1_bytes()).unwrap();
    let up = enviar_arquivos_obra_impl(
        &estado,
        &obra.id,
        ContextoFoto::Obra,
        vec![png_path.to_string_lossy().into_owned()],
        false,
    )
    .unwrap();
    let foto_id = up.obra.fotos[0].id.clone();
    let thumb_path = estado
        .dir_midia
        .join(&obra.id)
        .join("_thumbnails")
        .join(format!("{foto_id}.jpg"));
    assert!(thumb_path.exists());
    std::fs::remove_file(&thumb_path).unwrap();
    assert!(!thumb_path.exists());

    let thumb_url = ler_foto_data_url_impl(&estado, &obra.id, &foto_id, true).unwrap();
    assert!(thumb_url.starts_with("data:image/jpeg;base64,"));
    assert!(thumb_path.exists());
}

/// Dimensões já "em pé", respeitando a tag EXIF Orientation, como o navegador mostra.
fn dimensoes_em_pe(bytes: &[u8]) -> (u32, u32) {
    use image::ImageDecoder;
    let mut dec = image::ImageReader::new(Cursor::new(bytes)).with_guessed_format().unwrap().into_decoder().unwrap();
    let o = dec.orientation().unwrap();
    let mut img = image::DynamicImage::from_decoder(dec).unwrap();
    img.apply_orientation(o);
    (img.width(), img.height())
}

#[test]
fn girar_fotos_gira_o_arquivo_e_a_miniatura_sem_perda() {
    let dir = tempdir().unwrap();
    let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
    let obra = criar_obra_impl(
        &estado,
        NovaObraInput {
            nome: "TESTE GIRO".into(),
            eh_predio: false,
            fo: "909".into(),
            orc: "".into(),
            cliente: "Cliente Giro".into(),
            dono_da_obra: "".into(),
            telefone: "".into(),
            telefone_dono: "".into(),
            contato: "".into(),
            material: "".into(),
            espessura: "".into(),
            frentes: "".into(),
            instalacao: "".into(),
            pormenores: "".into(),
            data_visita: "2026-12-21".into(),
            tecnico: "Giosepe".into(),
            morada: "".into(),
            coordenada_ou_link: "".into(),
        },
    )
    .unwrap()
    .obra;

    // Duas fotos deitadas (40x20): uma JPEG (vira JPEG XL) e uma PNG.
    let mut jpeg = Vec::new();
    image::codecs::jpeg::JpegEncoder::new_with_quality(&mut jpeg, 90)
        .encode_image(&image::RgbImage::new(40, 20))
        .unwrap();
    let mut png = Vec::new();
    image::DynamicImage::new_rgb8(40, 20)
        .write_to(&mut Cursor::new(&mut png), image::ImageFormat::Png)
        .unwrap();
    let jpg_path = dir.path().join("deitada.jpg");
    let png_path = dir.path().join("deitada.png");
    std::fs::write(&jpg_path, &jpeg).unwrap();
    std::fs::write(&png_path, &png).unwrap();
    let up = enviar_arquivos_obra_impl(
        &estado,
        &obra.id,
        ContextoFoto::Obra,
        vec![jpg_path.to_string_lossy().into_owned(), png_path.to_string_lossy().into_owned()],
        true,
    )
    .unwrap();
    assert_eq!(up.obra.fotos.len(), 2);
    let ids: Vec<String> = up.obra.fotos.iter().map(|f| f.id.clone()).collect();
    let pasta = estado.dir_midia.join(&obra.id);
    let antes = up.obra.clone();

    // Erros de propósito: nada muda.
    assert!(girar_fotos_impl(&estado, &obra.id, &[], 90).is_err());
    assert!(girar_fotos_impl(&estado, &obra.id, &ids, 45).is_err());
    assert!(girar_fotos_impl(&estado, &obra.id, &ids, 360).is_err());
    assert!(girar_fotos_impl(&estado, &obra.id, &["nao-existe".into()], 90).is_err());
    assert!(girar_fotos_impl(&estado, "obra-falsa", &ids, 90).is_err());
    assert!(antes.fotos.iter().all(|f| pasta.join(&f.arquivo).is_file()));

    // Gira as duas de uma vez para a direita.
    let girada = girar_fotos_impl(&estado, &obra.id, &ids, 90).unwrap();
    assert!(girada.versao > antes.versao);
    for f in &girada.fotos {
        let velha = antes.fotos.iter().find(|a| a.id == f.id).unwrap();
        assert_ne!(f.arquivo, velha.arquivo, "arquivo novo, nome novo");
        assert_ne!(f.sha256, velha.sha256);
        assert_eq!(f.estado_envio, "SO_NO_APARELHO", "o arquivo novo ainda precisa subir");
        assert!(!pasta.join(&velha.arquivo).exists(), "o arquivo velho local saiu");
        assert!(pasta.join(&f.arquivo).is_file());
        // O arquivo guardado, a foto inteira e a miniatura saem em pé.
        let url = ler_foto_data_url_impl(&estado, &obra.id, &f.id, false).unwrap();
        let bytes = BASE64.decode(url.split_once(",").unwrap().1).unwrap();
        assert_eq!(dimensoes_em_pe(&bytes), (20, 40));
        let mini = ler_foto_data_url_impl(&estado, &obra.id, &f.id, true).unwrap();
        let bytes = BASE64.decode(mini.split_once(",").unwrap().1).unwrap();
        let (w, h) = dimensoes_em_pe(&bytes);
        assert!(h > w, "miniatura deveria estar em pé: {w}x{h}");
    }
    let jpg_girada = girada.fotos.iter().find(|f| f.id == ids[0]).unwrap();
    assert_eq!(jpg_girada.formato, "jxl", "continua guardada em JPEG XL");

    // Exportar também sai em pé.
    let destino = dir.path().join("exportadas");
    assert_eq!(exportar_fotos_selecionadas_impl(&estado, &obra.id, &ids, &destino, false).unwrap(), 2);
    for entrada in std::fs::read_dir(&destino).unwrap() {
        let bytes = std::fs::read(entrada.unwrap().path()).unwrap();
        assert_eq!(dimensoes_em_pe(&bytes), (20, 40));
    }

    // Sem perda: girar de volta deixa a foto deitada e os pixels do JPEG são exatamente
    // os do original (só o cabeçalho EXIF mudou).
    girar_fotos_impl(&estado, &obra.id, &ids[..1], -90).unwrap();
    let url = ler_foto_data_url_impl(&estado, &obra.id, &ids[0], false).unwrap();
    let bytes = BASE64.decode(url.split_once(",").unwrap().1).unwrap();
    assert_eq!(dimensoes_em_pe(&bytes), (40, 20));
    let dados = |b: &[u8]| b.windows(2).position(|w| w == [0xFF, 0xDA]).map(|p| b[p..].to_vec());
    assert_eq!(dados(&bytes), dados(&jpeg), "os dados da imagem não mudam");

    // Nenhum temporário fica para trás.
    assert!(std::fs::read_dir(&pasta).unwrap().all(|e| !e.unwrap().file_name().to_string_lossy().ends_with(".tmp")));
}
