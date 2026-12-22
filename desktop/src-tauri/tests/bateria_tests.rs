//! Bateria com obras fictícias parecidas com as reais: dois computadores ligados ao mesmo
//! Drive (falso), com prédios, obras únicas e arquivos de vários tipos.

mod comum;

use std::path::{Path, PathBuf};

use comum::{Cofre, DriveFalso};
use image::{ImageFormat, Rgb, RgbImage};
use obra_core::items::Resposta;
use obra_core::model::{ContextoFoto, Obra, TipoNota};
use obra_no_bolso_desktop_lib::attachments::{arquivos_do_envio, baixar_anexos_impl, endereco_whatsapp};
use obra_no_bolso_desktop_lib::building::{adicionar_apartamentos_impl, apartamentos_de, com_heranca};
use obra_no_bolso_desktop_lib::commands::*;
use obra_no_bolso_desktop_lib::google::sincronizar_com;
use obra_no_bolso_desktop_lib::state::EstadoApp;
use serde_json::{json, Value};

struct Pc {
    dir: tempfile::TempDir,
    e: EstadoApp,
}

impl Pc {
    fn novo() -> Self {
        let dir = tempfile::tempdir().unwrap();
        let e = EstadoApp::abrir_em(dir.path(), true).unwrap();
        e.banco.lock().unwrap().salvar_sincronia_google(Some("medidor@exemplo.pt"), None).unwrap();
        Self { dir, e }
    }

    fn sincronizar(&self, d: &DriveFalso) -> Result<usize, String> {
        let mut c = d.cliente();
        c.access_token = "tk".into();
        let r = tokio::runtime::Runtime::new().unwrap().block_on(sincronizar_com(&self.e, &mut c, &Cofre)).map_err(|e| e.to_string())?;
        r.erro.map_or(Ok(r.arquivos_enviados), Err)
    }

    fn criar(&self, nome: &str, predio: bool, cliente: &str) -> Obra {
        criar_obra_impl(
            &self.e,
            NovaObraInput {
                nome: nome.into(),
                eh_predio: predio,
                cliente: cliente.into(),
                telefone: "+351 912 000 111".into(),
                material: "Granito Preto Angola".into(),
                espessura: "2".into(),
                morada: "Rua da Ajuda, 12, Lisboa".into(),
                fo: String::new(),
                orc: String::new(),
                dono_da_obra: String::new(),
                telefone_dono: String::new(),
                contato: String::new(),
                frentes: String::new(),
                instalacao: String::new(),
                pormenores: String::new(),
                data_visita: String::new(),
                tecnico: String::new(),
                coordenada_ou_link: String::new(),
            },
        )
        .unwrap()
        .obra
    }

    fn ler(&self, id: &str) -> Obra {
        self.e.banco.lock().unwrap().ler_obra(id).unwrap().unwrap()
    }

    fn enviar(&self, id: &str, ctx: ContextoFoto, arqs: &[PathBuf]) -> Obra {
        let v = arqs.iter().map(|a| a.to_string_lossy().into_owned()).collect();
        let r = enviar_arquivos_obra_impl(&self.e, id, ctx, v, false).unwrap();
        assert_eq!(r.arquivos_adicionados, arqs.len(), "{:?}", r.avisos);
        r.obra
    }

    fn equipar(&self, id: &str, categoria: &str, marca: &str, modelo: &str) -> Obra {
        salvar_equipamento_impl(
            &self.e,
            EquipamentoInput {
                obra_id: id.into(),
                categoria: categoria.into(),
                rotulo: categoria.into(),
                marca: marca.into(),
                modelo: modelo.into(),
                medida_corte: "56,0 x 49,0".into(),
                instalacao: "".into(),
                equipamento_id: None,
                referencia: String::new(),
                origem_fornecido: false,
                observacao: String::new(),
                nota_id: None,
                versao_aberta: None,
            },
        )
        .unwrap()
    }

    fn anotar(&self, id: &str, t: &str) -> Obra {
        adicionar_nota_impl(&self.e, id, TipoNota::Nota, t.into(), false).unwrap()
    }

    /// Tudo o que o medidor vê, obra por obra, sem o que é próprio de cada computador.
    fn retrato(&self) -> Vec<Value> {
        let banco = self.e.banco.lock().unwrap();
        let mut v: Vec<Value> = banco
            .listar_obras()
            .unwrap()
            .into_iter()
            .filter(|o| o.excluido_em.is_none())
            .map(|o| {
                let dir = self.e.dir_midia.join(&o.id);
                let existe = |p: PathBuf| p.is_file();
                let vale = com_heranca(&banco, &o).unwrap();
                let mut fotos: Vec<Value> = o
                    .fotos
                    .iter()
                    .filter(|f| f.excluido_em.is_none())
                    .map(|f| {
                        let p = dir.join(&f.arquivo);
                        let sha = std::fs::read(&p).map(|b| obra_core::image::sha256_hex(&b)).unwrap_or_default();
                        assert_eq!(sha, f.sha256, "foto {} de {} chegou diferente", f.arquivo, o.dados.nome.valor);
                        json!([f.id, sha, format!("{:?}", f.contexto)])
                    })
                    .collect();
                let mut notas: Vec<Value> =
                    o.notas.iter().filter(|n| n.excluido_em.is_none()).map(|n| json!([n.id, n.texto])).collect();
                let mut eqs: Vec<Value> = o
                    .equipamentos
                    .iter()
                    .filter(|e| e.excluido_em.is_none())
                    .map(|e| json!([e.id, e.categoria, e.marca, e.modelo, e.fotos]))
                    .collect();
                let mut anexos: Vec<Value> = o
                    .anexos
                    .iter()
                    .filter(|a| a.excluido_em.is_none())
                    .map(|a| json!([a.id, a.nome_original, a.sha256, existe(dir.join("anexos").join(&a.arquivo))]))
                    .collect();
                let videos: Vec<Value> = o.videos_acesso.iter().filter(|v| v.excluido_em.is_none()).map(|v| json!(v.id)).collect();
                for l in [&mut fotos, &mut notas, &mut eqs, &mut anexos] {
                    l.sort_by_key(|x| x.to_string());
                }
                json!({
                    "id": o.id, "nome": o.dados.nome.valor, "predio": o.predio_id, "estado": format!("{:?}", o.estado),
                    "cliente": vale.dados.cliente.valor, "material": vale.dados.material.valor, "morada": vale.dados.morada.valor,
                    "fotos": fotos, "notas": notas, "equipamentos": eqs, "anexos": anexos, "videos": videos,
                    "respostas": serde_json::to_value(&o.itens.respostas).unwrap(),
                    "medida": o.medida_em, "concluida": o.conclusao.concluida_em,
                })
            })
            .collect();
        v.sort_by_key(|o| o["id"].to_string());
        v
    }
}

fn iguais(a: &Pc, b: &Pc) {
    let (x, y) = (a.retrato(), b.retrato());
    let nomes = |v: &[Value]| v.iter().map(|o| o["nome"].to_string()).collect::<Vec<_>>();
    assert_eq!(nomes(&x), nomes(&y), "as obras não são as mesmas");
    for (x, y) in x.iter().zip(&y) {
        for (k, v) in x.as_object().unwrap() {
            assert_eq!(v, &y[k], "{} diferente em {}", k, x["nome"]);
        }
    }
}

/// Fotos com conteúdo próprio (tamanho e cor), PNG de print, vídeo, PDF e e-mail.
fn arquivo(dir: &Path, nome: &str, n: u8) -> PathBuf {
    let p = dir.join(nome);
    let img = || RgbImage::from_fn(640 + n as u32 * 8, 480, |x, y| Rgb([n.wrapping_mul(37), (x / 3) as u8, (y / 2) as u8]));
    match p.extension().unwrap().to_str().unwrap() {
        "jpg" => img().save_with_format(&p, ImageFormat::Jpeg).unwrap(),
        "png" => img().save_with_format(&p, ImageFormat::Png).unwrap(),
        "pdf" => std::fs::write(&p, format!("%PDF-1.4\n% {nome} {n}\n%%EOF")).unwrap(),
        "eml" => std::fs::write(&p, format!("From: cliente@exemplo.pt\r\nSubject: medidas {n}\r\n\r\nOlá")).unwrap(),
        _ => {
            let mut v = b"\0\0\0\x18ftypmp42\0\0\0\0mp42isom".to_vec();
            v.resize(5_000_000 + n as usize, n); // acima de 4 MB: envio em partes
            std::fs::write(&p, v).unwrap();
        }
    }
    p
}

const APTOS: [&str; 7] = ["CAVE", "R/C Dto.", "LOJA A", "1º Esq.", "1º Dto.", "10-B", "Penthouse d'Ouro"];

/// Prédio completo, como fica depois de um dia de medições.
fn montar_predio(pc: &Pc, nome: &str) -> (Obra, Vec<Obra>) {
    let t = pc.dir.path();
    let p = pc.criar(nome, true, "Construções Araújo & Filhos, Lda.");
    pc.equipar(&p.id, "placa", "Bosch", "PXY875KW1E");
    pc.equipar(&p.id, "lava-loica", "Rodi", "Box Lux 50");
    pc.enviar(&p.id, ContextoFoto::Fachada, &[arquivo(t, "fachada.jpg", 1)]);
    pc.enviar(&p.id, ContextoFoto::Obra, &[arquivo(t, "Orçamento nº 12 (final).pdf", 2), arquivo(t, "RE medidas.eml", 3)]);
    pc.anotar(&p.id, "Chave com o porteiro, Sr. Zé: \"tocar 2x\"");
    let v = adicionar_apartamentos_impl(&pc.e, &p.id, &APTOS.map(String::from)).unwrap().split_off(1); // o primeiro é o prédio
    for (i, a) in v.iter().enumerate() {
        let n = 10 + i as u8;
        pc.enviar(&a.id, ContextoFoto::Obra, &[arquivo(t, "IMG_1.jpg", n), arquivo(t, "Captura de ecrã.png", n + 20)]);
        pc.anotar(&a.id, &format!("Parede torta 0.8 cm no {}", a.dados.nome.valor));
        responder_item_obra_impl(&pc.e, &a.id, "rodatampos", Resposta { tem: Some(i % 2 == 0), ..Default::default() }).unwrap();
    }
    (p, v)
}

#[test]
fn predio_inteiro_passa_de_um_pc_para_o_outro_e_volta() {
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let (p, v) = montar_predio(&a, "Edifício Mirante d'Ajuda");
    montar_predio(&a, "Residencial São João, Bloco B/C");
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    iguais(&a, &b);
    assert_eq!(apartamentos_de(&b.e.banco.lock().unwrap(), &p.id).unwrap().len(), APTOS.len());

    // Sem mudanças, nada sobe de novo.
    let antes = d.com(|e| e.envios);
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    assert_eq!(d.com(|e| e.envios), antes, "reenviou arquivos sem necessidade");

    // Os dois mexem ao mesmo tempo, em coisas diferentes do mesmo apartamento.
    let t = b.dir.path();
    b.enviar(&v[3].id, ContextoFoto::Obra, &[arquivo(t, "do outro pc.jpg", 90)]);
    b.anotar(&v[3].id, "Tomada muda de lado");
    a.equipar(&v[3].id, "torneira", "Grohe", "Minta");
    concluir_obra_impl(&b.e, &v[0].id, vec![]).unwrap();
    for pc in [&a, &b, &a, &b] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
    let o = a.ler(&v[3].id);
    assert_eq!((o.fotos.len(), o.notas.len(), o.equipamentos.len()), (3, 2, 1));
    assert!(a.ler(&v[0].id).conclusao.concluida_em.is_some());

    // "Baixar todos os anexos" no PC que só recebeu: cada apartamento na sua pasta.
    let destino = b.dir.path().join("PROJETO MIRANTE");
    std::fs::create_dir_all(destino.join("Apto 10B")).unwrap();
    let r = baixar_anexos_impl(&b.e, &p.id, &destino).unwrap();
    assert_eq!((r.faltando, r.pastas_achadas, r.pastas_criadas), (0, 1, APTOS.len() - 1));
    assert_eq!(r.salvos, 3 + 2 * APTOS.len() + 1);
    exportar_pasta_obra_pc_impl(&b.e, &p.id, &destino).unwrap();
}

#[test]
fn enviar_a_obra_em_passos_separa_os_arquivos_e_nunca_os_repete() {
    let a = Pc::novo();
    let t = a.dir.path();
    let o = a.criar("FO 1005 - Teste", false, "Ana");
    let fotos: Vec<PathBuf> = (0..35).map(|i| arquivo(t, &format!("f{i}.jpg"), i as u8)).collect();
    for parte in fotos.chunks(10) {
        a.enviar(&o.id, ContextoFoto::Obra, parte);
    }
    a.enviar(&o.id, ContextoFoto::DesenhoTecnico, &[arquivo(t, "des.jpg", 90)]);
    a.enviar(&o.id, ContextoFoto::AcessoObra, &[arquivo(t, "porta.jpg", 91), arquivo(t, "escada.jpg", 92)]);
    let passo = |p: &str, n: usize| arquivos_do_envio(&a.e, &o.id, p, n).unwrap().0;
    assert_eq!((passo("desenho", 0).len(), passo("equipamentos", 0).len(), passo("acesso", 0).len()), (1, 0, 2));
    let (um, dois, tres) = (passo("fotos", 0), passo("fotos", 1), passo("fotos", 2));
    assert_eq!((um.len(), dois.len(), tres.len()), (30, 5, 0));
    let nomes: std::collections::HashSet<_> = um.iter().chain(&dois).map(|p| p.file_name().unwrap().to_owned()).collect();
    assert_eq!(nomes.len(), 35);
    assert!(um.iter().all(|p| std::fs::metadata(p).unwrap().len() > 0));
    assert!(arquivos_do_envio(&a.e, &o.id, "../x", 0).is_err() && arquivos_do_envio(&a.e, "nada", "fotos", 0).is_err());
    // Faltando um arquivo no PC: vai o resto e conta-se a falta.
    let foto = a.ler(&o.id).fotos.iter().find(|f| f.contexto == ContextoFoto::AcessoObra).unwrap().arquivo.clone();
    std::fs::remove_file(a.e.dir_midia.join(&o.id).join(foto)).unwrap();
    let (resta, falta) = arquivos_do_envio(&a.e, &o.id, "acesso", 0).unwrap();
    assert_eq!((resta.len(), falta), (1, 1));
    // O texto não consegue acrescentar nada ao endereço.
    let u = endereco_whatsapp("FO 1 – Ação & x=1\n#", true);
    assert_eq!(u, "whatsapp://send?text=FO%201%20%E2%80%93%20A%C3%A7%C3%A3o%20%26%20x%3D1%0A%23");
    assert!(endereco_whatsapp("", false).ends_with("/send"));
}

#[test]
fn obra_unica_com_todo_tipo_de_arquivo() {
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let t = a.dir.path();
    let o = a.criar("FO 2231 - Moradia Sra. Conceição", false, "Conceição Brandão");
    a.enviar(&o.id, ContextoFoto::Obra, &[arquivo(t, "cozinha 1.jpg", 1), arquivo(t, "cozinha 2.png", 2)]);
    a.enviar(&o.id, ContextoFoto::DesenhoTecnico, &[arquivo(t, "desenho.jpg", 3)]);
    a.enviar(&o.id, ContextoFoto::AcessoObra, &[arquivo(t, "escada.jpg", 4), arquivo(t, "acesso.mp4", 5)]);
    a.enviar(&o.id, ContextoFoto::Obra, &[arquivo(t, "projeto.pdf", 6), arquivo(t, "email do cliente.eml", 7)]);
    let com = a.equipar(&o.id, "placa", "Teka", "IZC 64630");
    let foto = arquivo(t, "etiqueta.jpg", 8);
    enviar_fotos_equipamento_impl(&a.e, &o.id, &com.equipamentos[0].id, vec![foto.to_string_lossy().into_owned()]).unwrap();
    let ids: Vec<String> = a.ler(&o.id).fotos.iter().take(1).map(|f| f.id.clone()).collect();
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    iguais(&a, &b);
    assert_eq!(b.ler(&o.id).equipamentos[0].fotos.len(), 1, "a foto continua ligada ao equipamento");
    // Um e-mail no Drive não pode dizer que é PDF.
    let mimes: Vec<(String, String)> = d.com(|e| e.arqs.values().map(|x| (x.nome.clone(), x.mime.clone())).collect());
    for (n, m) in &mimes {
        assert!(!(n.ends_with(".eml") && m == "application/pdf"), "{n} subiu como {m}");
    }

    // Foto girada num PC chega girada ao outro.
    girar_fotos_impl(&a.e, &o.id, &ids, 90).unwrap();
    for pc in [&a, &b, &a] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
}

#[test]
fn obras_diferentes_com_o_mesmo_nome_nao_se_misturam() {
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let x = a.criar("Cozinha Silva", false, "Silva");
    a.anotar(&x.id, "do primeiro");
    a.sincronizar(&d).unwrap();
    // O segundo PC criou a dele antes de sincronizar pela primeira vez.
    let y = b.criar("Cozinha Silva", false, "Silva");
    b.enviar(&y.id, ContextoFoto::Obra, &[arquivo(b.dir.path(), "x.jpg", 1)]);
    for pc in [&b, &a, &b] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
    assert_eq!(a.retrato().len(), 2);
    assert_ne!(a.ler(&x.id).drive_pasta_id, a.ler(&y.id).drive_pasta_id, "duas obras na mesma pasta");
    // Um PC novo, só com o que está no Drive, vê as duas.
    let c = Pc::novo();
    c.sincronizar(&d).unwrap();
    iguais(&a, &c);
}

#[test]
fn apartamento_com_nome_de_pasta_do_app() {
    let (d, a) = (DriveFalso::ligar(0), Pc::novo());
    let p = a.criar("Prédio Notas", true, "X");
    a.enviar(&p.id, ContextoFoto::Obra, &[arquivo(a.dir.path(), "a.jpg", 1)]);
    a.anotar(&p.id, "nota do prédio");
    a.sincronizar(&d).unwrap();
    let nomes: Vec<String> = d.arvore().iter().map(|c| c.rsplit('/').nth(1).unwrap_or("").to_string()).collect();
    let da_foto = nomes.iter().find(|n| n.contains("FOTO")).cloned().unwrap_or("FOTOS".into());
    let v = adicionar_apartamentos_impl(&a.e, &p.id, &[da_foto, "NOTAS".into()]).unwrap().split_off(1);
    a.enviar(&v[0].id, ContextoFoto::Obra, &[arquivo(a.dir.path(), "b.jpg", 2)]);
    a.sincronizar(&d).unwrap();
    let b = Pc::novo();
    b.sincronizar(&d).unwrap();
    iguais(&a, &b);
    let props: Vec<String> = d.com(|e| {
        e.arqs.values().filter(|x| x.props.contains_key("obraId")).map(|x| x.id.clone()).collect()
    });
    let mut pastas: Vec<_> = [&p.id, &v[0].id, &v[1].id].iter().map(|i| a.ler(i).drive_pasta_id.unwrap()).collect();
    for pasta in &pastas {
        assert!(props.contains(pasta), "pasta {pasta} é de outra coisa");
    }
    pastas.dedup();
    assert_eq!(pastas.len(), 3);
}

#[test]
fn o_que_se_apaga_nao_volta() {
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let (p, v) = montar_predio(&a, "Torre Norte");
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    let o = a.ler(&v[1].id);
    mover_foto_lixeira_impl(&a.e, &o.id, &o.fotos[0].id).unwrap();
    excluir_nota_impl(&a.e, &o.id, &o.notas[0].id).unwrap();
    excluir_equipamento_impl(&a.e, &p.id, &a.ler(&p.id).equipamentos[0].id).unwrap();
    for pc in [&a, &b, &a, &b] {
        pc.sincronizar(&d).unwrap();
    }
    let (x, y) = (a.ler(&o.id), b.ler(&o.id));
    let vivos = |o: &Obra| (o.fotos.iter().filter(|f| f.excluido_em.is_none()).count(), o.notas.iter().filter(|f| f.excluido_em.is_none()).count());
    assert_eq!(vivos(&x), (1, 0), "voltou no PC que apagou");
    assert_eq!(vivos(&y), (1, 0), "não saiu do outro PC");
    iguais(&a, &b);

    // Prédio na Lixeira e apagado de vez: sai do Drive e não volta.
    mover_obra_lixeira_impl(&a.e, &p.id).unwrap();
    a.sincronizar(&d).unwrap();
    restaurar_itens_lixeira_impl(&a.e, &[p.id.clone()]).unwrap();
    a.sincronizar(&d).unwrap();
    iguais(&a, &b);
    mover_obra_lixeira_impl(&a.e, &p.id).unwrap();
    limpar_lixeira_definitivo_impl(&a.e, "LIMPAR").unwrap();
    a.sincronizar(&d).unwrap();
    a.sincronizar(&d).unwrap();
    assert!(a.retrato().is_empty(), "voltou depois de apagado de vez");
    assert!(d.arvore().iter().all(|c| !c.contains("Torre Norte") && !c.contains("TORRE NORTE")), "{:?}", d.arvore());
}

#[test]
fn rede_de_obra_que_cai_a_toda_hora() {
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    montar_predio(&a, "Condomínio Quinta das Flores");
    d.com(|e| e.falhar_a_cada = 9);
    for _ in 0..6 {
        let _ = a.sincronizar(&d);
        let _ = b.sincronizar(&d);
    }
    d.com(|e| e.falhar_a_cada = 0);
    for pc in [&a, &b] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
    assert_eq!(a.retrato().len(), APTOS.len() + 1);
    // Nenhum arquivo duplicado no Drive por causa das tentativas.
    let mut t = d.arvore();
    let n = t.len();
    t.dedup();
    assert_eq!(t.len(), n, "arquivos repetidos no Drive");
}

#[test]
fn dois_pcs_editam_a_mesma_obra_sem_rede() {
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let o = a.criar("Cozinha", false, "Marta Nogueira");
    let responder = |pc: &Pc, item: &str| {
        responder_item_obra_impl(&pc.e, &o.id, item, Resposta { tem: Some(true), ..Default::default() }).unwrap();
    };
    responder(&a, "rodatampos");
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    // Sem rede: cada um mexe no seu.
    responder(&a, "doseador");
    let mut m: AtualizacaoObraInput = serde_json::from_value(json!({ "jobId": o.id })).unwrap();
    m.material = Some("Silestone Branco Zeus".into());
    atualizar_dados_obra_impl(&b.e, m.clone()).unwrap();
    responder(&b, "triturador");
    m.material = None;
    m.telefone = Some("+351 934 555 666".into());
    atualizar_dados_obra_impl(&a.e, m).unwrap();
    for pc in [&a, &b, &a, &b] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
    let f = a.ler(&o.id);
    assert_eq!(f.dados.material.valor, "Silestone Branco Zeus");
    assert_eq!(f.dados.telefone.valor, "+351 934 555 666");
    for item in ["rodatampos", "doseador", "triturador"] {
        assert!(f.itens.respostas.contains_key(item), "perdeu a resposta {item}");
    }
}

#[test]
fn quem_ja_tinha_duas_obras_na_mesma_pasta_recupera_as_duas() {
    let (d, a) = (DriveFalso::ligar(0), Pc::novo());
    let x = a.criar("X", false, "Silva");
    a.sincronizar(&d).unwrap();
    let y = a.criar("Y", false, "Silva");
    // Como ficava até à 0.20: a segunda obra dentro da pasta da primeira.
    let (pasta, json_id) = (a.ler(&x.id).drive_pasta_id, a.ler(&x.id).drive_obra_json_id);
    let mut o = a.ler(&y.id);
    (o.drive_pasta_id, o.drive_obra_json_id) = (pasta, json_id);
    o.sincronizada_versao = o.versao;
    a.e.banco.lock().unwrap().salvar_obra(&o, None).unwrap();
    d.com(|e| {
        let j = e.arqs.values_mut().find(|f| Some(&f.id) == o.drive_obra_json_id.as_ref()).unwrap();
        j.bytes = serde_json::to_vec(&o).unwrap();
    });
    a.sincronizar(&d).unwrap();
    assert_ne!(a.ler(&x.id).drive_pasta_id, a.ler(&y.id).drive_pasta_id);
    let b = Pc::novo();
    b.sincronizar(&d).unwrap();
    assert_eq!(b.retrato().len(), 2);
    iguais(&a, &b);
    // Apagar uma de vez não leva a outra.
    mover_obra_lixeira_impl(&a.e, &y.id).unwrap();
    limpar_lixeira_definitivo_impl(&a.e, "LIMPAR").unwrap();
    a.sincronizar(&d).unwrap();
    let c = Pc::novo();
    c.sincronizar(&d).unwrap();
    assert_eq!(c.retrato().len(), 1);
}

#[test]
fn desenho_editado_num_pc_troca_no_outro() {
    use base64::Engine;
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let o = a.criar("Ilha", false, "Rui");
    let gravar = |pc: &Pc, nota: Option<String>, n: u8| {
        let png = std::fs::read(arquivo(pc.dir.path(), "d.png", n)).unwrap();
        let entrada = json!({ "jobId": o.id, "noteId": nota, "title": "Ilha", "pngBase64": base64::engine::general_purpose::STANDARD.encode(&png),
            "strokesJson": "[]", "grid": true, "clearWithHistory": false });
        let r = salvar_nota_desenho_impl(&pc.e, serde_json::from_value(entrada).unwrap()).unwrap();
        (r.notas[0].id.clone(), png)
    };
    let (nota, _) = gravar(&a, None, 1);
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    let (_, novo) = gravar(&b, Some(nota.clone()), 2);
    b.sincronizar(&d).unwrap();
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    for pc in [&a, &b] {
        let png = std::fs::read(pc.e.dir_midia.join(&o.id).join("desenhos").join(format!("desenho_{nota}.png"))).unwrap();
        assert!(png == novo, "ficou com o desenho velho");
    }
}

#[test]
fn concluir_num_pc_vale_mesmo_com_o_outro_a_trabalhar() {
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let o = a.criar("WC", false, "Ana");
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    concluir_obra_impl(&a.e, &o.id, vec!["Falta assinatura".into()]).unwrap();
    for i in 0..4 {
        b.anotar(&o.id, &format!("nota {i}"));
    }
    for pc in [&a, &b, &a, &b] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
    let f = b.ler(&o.id);
    assert_eq!(f.estado, obra_core::model::EstadoObra::Concluida);
    assert_eq!(f.conclusao.pendencias_na_conclusao, ["Falta assinatura"]);
}

#[test]
fn mesma_coisa_editada_nos_dois_pcs_nao_se_perde() {
    use base64::Engine;
    let (d, a, b) = (DriveFalso::ligar(0), Pc::novo(), Pc::novo());
    let o = a.criar("Cozinha", false, "Lia");
    let dados = |pc: &Pc, v: Value| {
        atualizar_dados_obra_impl(&pc.e, serde_json::from_value(v).unwrap()).unwrap();
    };
    let equipar = |pc: &Pc, v: Value| salvar_equipamento_impl(&pc.e, serde_json::from_value(v).unwrap()).unwrap();
    let eq = |id: Option<&str>, modelo: &str, medida: &str, inst: &str, obs: &str| {
        json!({ "jobId": o.id, "applianceId": id, "category": "placa", "label": "Placa", "brand": "Teka", "model": modelo, "reference": "",
            "installation": inst, "providedByCompany": false, "cutoutSize": medida, "notes": obs })
    };
    let desenhar = |pc: &Pc, nota: Option<&str>, n: u8| {
        let png = std::fs::read(arquivo(pc.dir.path(), "d.png", n)).unwrap();
        let v = json!({ "jobId": o.id, "noteId": nota, "title": "Ilha", "pngBase64": base64::engine::general_purpose::STANDARD.encode(&png),
            "strokesJson": "[]", "grid": true, "clearWithHistory": false });
        (salvar_nota_desenho_impl(&pc.e, serde_json::from_value(v).unwrap()).unwrap(), png)
    };
    dados(&a, json!({ "jobId": o.id, "details": "Piso novo" }));
    a.anotar(&o.id, "Levar escada");
    equipar(&a, eq(None, "IZC 64", "56 x 49", "", ""));
    let (r, _) = desenhar(&a, None, 1);
    let desenho = r.notas.iter().find(|n| n.desenho.is_some()).unwrap().id.clone();
    let nota = r.notas.iter().find(|n| n.desenho.is_none()).unwrap().id.clone();
    let placa = r.equipamentos[0].id.clone();
    a.sincronizar(&d).unwrap();
    b.sincronizar(&d).unwrap();
    // Sem rede, os dois mexem exatamente nas mesmas coisas.
    dados(&a, json!({ "jobId": o.id, "details": "Piso novo\nPorta estreita" }));
    dados(&b, json!({ "jobId": o.id, "details": "Piso novo\nParede torta" }));
    editar_nota_impl(&a.e, &o.id, &nota, "Levar escada\nLevar laser".into()).unwrap();
    editar_nota_impl(&b.e, &o.id, &nota, "Levar escada\nLigar antes".into()).unwrap();
    equipar(&a, eq(Some(&placa), "IZC 64", "56 x 49", "À face", "por baixo há gaveta"));
    equipar(&b, eq(Some(&placa), "IZC 95", "86 x 49", "", ""));
    let (_, da) = desenhar(&a, Some(&desenho), 2);
    let (_, db) = desenhar(&b, Some(&desenho), 3);
    for pc in [&a, &b, &a, &b] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
    for pc in [&a, &b] {
        let f = pc.ler(&o.id);
        for t in ["Piso novo", "Porta estreita", "Parede torta"] {
            assert_eq!(f.dados.pormenores.valor.matches(t).count(), 1, "{:?}", f.dados.pormenores.valor);
        }
        let n = &f.notas.iter().find(|n| n.id == nota).unwrap().texto;
        assert!(n.contains("Levar laser") && n.contains("Ligar antes"), "{n}");
        let e = &f.equipamentos[0];
        assert_eq!((e.modelo.as_str(), e.medida_corte.as_str(), e.instalacao.as_str()), ("IZC 95", "86 x 49", "À face"));
        assert_eq!(e.observacao, "por baixo há gaveta");
        let mut pngs: Vec<Vec<u8>> = f.notas.iter().filter_map(|n| n.desenho.as_ref())
            .map(|m| std::fs::read(pc.e.dir_midia.join(&o.id).join("desenhos").join(&m.png)).unwrap()).collect();
        let mut querem = vec![da.clone(), db.clone()];
        pngs.sort();
        querem.sort();
        assert!(pngs == querem, "um dos dois desenhos sumiu");
    }
    // Parado não regrava nada: a junção não pode ficar a rodar.
    let antes = a.ler(&o.id).versao;
    for pc in [&a, &b, &a] {
        pc.sincronizar(&d).unwrap();
    }
    assert_eq!(a.ler(&o.id).versao, antes);
    // Os dois trocam o modelo: fica um, e o outro aparece na observação com a medida.
    equipar(&a, eq(Some(&placa), "AAA", "50 x 50", "À face", "por baixo há gaveta"));
    equipar(&b, eq(Some(&placa), "BBB", "60 x 60", "À face", "por baixo há gaveta"));
    for pc in [&a, &b, &a] {
        pc.sincronizar(&d).unwrap();
    }
    iguais(&a, &b);
    let e = a.ler(&o.id).equipamentos[0].clone();
    let (fica, sai) = if e.modelo == "AAA" { ("50 x 50", "≠ Teka BBB 60 x 60") } else { ("60 x 60", "≠ Teka AAA 50 x 50") };
    assert_eq!(e.medida_corte, fica);
    assert!(e.observacao.contains(sai), "{}", e.observacao);
    // Formulário aberto na versão antiga enquanto chegou a mudança do outro.
    let aberto = e.versao;
    equipar(&b, eq(Some(&placa), &e.modelo, &e.medida_corte, "Encastrada", &e.observacao));
    b.sincronizar(&d).unwrap();
    a.sincronizar(&d).unwrap();
    let mut v = eq(Some(&placa), "CCC", "70 x 50", "À face", &e.observacao);
    v["openedVersion"] = json!(aberto);
    let r = equipar(&a, v);
    assert_eq!((r.equipamentos[0].modelo.as_str(), r.equipamentos[0].instalacao.as_str()), ("CCC", "Encastrada"));
}
