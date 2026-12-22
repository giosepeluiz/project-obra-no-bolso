//! Prédio no PC: criar apartamentos, marcar o que é diferente e manter prédio e apartamentos juntos.
//! As regras de herança estão em `obra_core::rules::building`.
use obra_core::database::BancoLocal;
use obra_core::model::{agora_utc_iso, IndiceLixeira, Obra, TipoObra};
use obra_core::rules::building::{
    marcar_equipamento, novo_apartamento, obra_efetiva, retirar_apartamentos_antigos, validar_nomes,
    EquipamentoNoApartamento,
};
use obra_core::rules::job::registrar_edicao_obra;
use tauri::State;

use crate::state::{ErroDesktop, EstadoApp};

fn banco_erro(e: impl ToString) -> ErroDesktop {
    ErroDesktop::Banco(e.to_string())
}

fn validacao(e: impl ToString) -> ErroDesktop {
    ErroDesktop::Validacao(e.to_string())
}

/// Apartamentos do prédio, inclusive os que estão na Lixeira.
pub fn apartamentos_de(banco: &BancoLocal, predio_id: &str) -> Result<Vec<Obra>, ErroDesktop> {
    Ok(banco.listar_obras().map_err(banco_erro)?.into_iter().filter(|o| o.predio_id.as_deref() == Some(predio_id)).collect())
}

/// O prédio de um apartamento; `None` numa obra normal.
pub fn predio_de(banco: &BancoLocal, obra: &Obra) -> Result<Option<Obra>, ErroDesktop> {
    match &obra.predio_id {
        Some(id) => banco.ler_obra(id).map_err(banco_erro),
        None => Ok(None),
    }
}

/// A obra com o que herda do prédio, para exportar.
pub fn com_heranca(banco: &BancoLocal, obra: &Obra) -> Result<Obra, ErroDesktop> {
    Ok(match predio_de(banco, obra)? {
        Some(predio) => obra_efetiva(obra, &predio),
        None => obra.clone(),
    })
}

/// Confere o novo nome de um apartamento contra os irmãos.
pub fn validar_novo_nome(banco: &BancoLocal, apto: &Obra, nome: &str) -> Result<String, ErroDesktop> {
    let irmaos: Vec<String> = apartamentos_de(banco, apto.predio_id.as_deref().unwrap_or_default())?
        .into_iter()
        .filter(|o| o.id != apto.id && o.excluido_em.is_none())
        .map(|o| o.dados.nome.valor)
        .collect();
    let mut nomes = validar_nomes(&[nome.to_string()], &irmaos).map_err(validacao)?;
    Ok(nomes.remove(0))
}

/// Como a obra aparece na Lixeira: o apartamento leva o nome do prédio à frente.
pub fn nome_na_lixeira(banco: &BancoLocal, obra: &Obra) -> Result<String, ErroDesktop> {
    let nome = &obra.dados.nome.valor;
    Ok(predio_de(banco, obra)?.map_or_else(|| nome.clone(), |p| format!("{} · {nome}", p.dados.nome.valor)))
}

/// Cria vários apartamentos de uma vez. Devolve o prédio seguido dos novos.
pub fn adicionar_apartamentos_impl(estado: &EstadoApp, predio_id: &str, nomes: &[String]) -> Result<Vec<Obra>, ErroDesktop> {
    let agora = agora_utc_iso();
    let saida = {
        let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
        let mut predio = banco
            .ler_obra(predio_id)
            .map_err(banco_erro)?
            .filter(|o| o.excluido_em.is_none())
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        if predio.tipo != TipoObra::Predio {
            return Err(validacao("Esta obra não é um prédio."));
        }
        let existentes: Vec<String> = apartamentos_de(&banco, predio_id)?
            .into_iter()
            .filter(|o| o.excluido_em.is_none())
            .map(|o| o.dados.nome.valor)
            .collect();
        let nomes = validar_nomes(nomes, &existentes).map_err(validacao)?;
        // Prédio que só existia na planilha passa a ser obra de verdade.
        registrar_edicao_obra(&mut predio, &estado.aparelho_id, &agora);
        banco.salvar_obra(&predio, None).map_err(banco_erro)?;
        let mut saida = vec![predio];
        for nome in &nomes {
            let apto = novo_apartamento(predio_id, nome, "pc", &estado.aparelho_id, &agora);
            banco.salvar_obra(&apto, None).map_err(banco_erro)?;
            saida.push(apto);
        }
        saida
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(saida)
}

/// Igual ao prédio, diferente ou sem o equipamento, neste apartamento.
pub fn marcar_equipamento_apartamento_impl(
    estado: &EstadoApp,
    apartamento_id: &str,
    equipamento_id: &str,
    modo: EquipamentoNoApartamento,
) -> Result<Obra, ErroDesktop> {
    let agora = agora_utc_iso();
    let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
    let mut apto = banco
        .ler_obra(apartamento_id)
        .map_err(banco_erro)?
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
    let predio = predio_de(&banco, &apto)?.ok_or_else(|| validacao("Esta obra não pertence a um prédio."))?;
    marcar_equipamento(&mut apto, &predio, equipamento_id, modo, &estado.aparelho_id, &agora).map_err(validacao)?;
    registrar_edicao_obra(&mut apto, &estado.aparelho_id, &agora);
    banco.salvar_obra(&apto, None).map_err(banco_erro)?;
    Ok(apto)
}

/// Converte prédios gravados até à versão 0.20 (apartamentos eram só nomes). Pode correr sempre.
pub fn converter_apartamentos_antigos(estado: &EstadoApp) -> Result<(), ErroDesktop> {
    let agora = agora_utc_iso();
    let banco = estado.banco.lock().map_err(|_| banco_erro("Falha ao travar banco"))?;
    for mut predio in banco.listar_obras().map_err(banco_erro)? {
        let novos = retirar_apartamentos_antigos(&mut predio, &estado.aparelho_id, &agora);
        if novos.is_empty() {
            continue;
        }
        for apto in novos {
            // Já convertido aqui ou por outro aparelho: fica o que existe.
            if banco.ler_obra(&apto.id).map_err(banco_erro)?.is_none() {
                banco.salvar_obra(&apto, None).map_err(banco_erro)?;
            }
        }
        // Só depois de os apartamentos estarem gravados é que a lista antiga sai do prédio.
        banco.salvar_obra(&predio, None).map_err(banco_erro)?;
    }
    Ok(())
}

/// Apaga uma obra de vez (dados, mídia e pasta do Drive); num prédio, também os apartamentos.
pub fn apagar_de_vez(estado: &EstadoApp, banco: &BancoLocal, lixeira: &mut IndiceLixeira, obra: &Obra) -> Result<(), ErroDesktop> {
    let mut todas = vec![obra.clone()];
    todas.extend(apartamentos_de(banco, &obra.id)?);
    for o in &todas {
        if !o.so_planilha || o.drive_pasta_id.is_some() {
            banco
                .enfileirar_exclusao_drive(o.drive_pasta_id.as_deref(), Some(&o.id), &agora_utc_iso())
                .map_err(banco_erro)?;
        }
        for sql in [
            "DELETE FROM obra_cache WHERE obra_id = ?1",
            "DELETE FROM rascunho_edicao WHERE obra_id = ?1",
            "DELETE FROM fila_envio WHERE obra_id = ?1",
        ] {
            banco.conexao().execute(sql, [&o.id]).map_err(banco_erro)?;
        }
        let pasta = estado.dir_midia.join(&o.id);
        if pasta.exists() {
            std::fs::remove_dir_all(&pasta).map_err(|e| ErroDesktop::Midia(e.to_string()))?;
        }
        lixeira.itens.retain(|i| i.obra_id != o.id);
    }
    Ok(())
}

#[tauri::command]
pub fn adicionar_apartamentos_cmd(estado: State<'_, EstadoApp>, obra_id: String, nomes: Vec<String>) -> Result<Vec<Obra>, String> {
    adicionar_apartamentos_impl(&estado, &obra_id, &nomes).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn marcar_equipamento_apartamento_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    equipamento_id: String,
    modo: EquipamentoNoApartamento,
) -> Result<Obra, String> {
    marcar_equipamento_apartamento_impl(&estado, &obra_id, &equipamento_id, modo).map_err(|e| e.to_string())
}

#[cfg(test)]
mod testes {
    use super::*;
    use crate::commands::{
        atualizar_dados_obra_impl, excluir_equipamento_impl, exportar_pasta_obra_pc_impl, mover_obra_lixeira_impl,
        obter_bootstrap_impl, responder_item_obra_impl, restaurar_itens_lixeira_impl, salvar_equipamento_impl,
        AtualizacaoObraInput, EquipamentoInput,
    };
    use crate::lifecycle::{aplicar_ciclo, apagar_lixeira_impl, arquivar_impl};
    use obra_core::items::Resposta;
    use obra_core::model::Apartamento;
    use obra_core::rules::job::criar_obra;

    fn preparar() -> (tempfile::TempDir, EstadoApp, Obra) {
        let dir = tempfile::tempdir().unwrap();
        let estado = EstadoApp::abrir_em(dir.path(), false).unwrap();
        let mut predio = criar_obra("PREDIO AZUL", TipoObra::Predio, "pc", "a", &agora_utc_iso());
        predio.dados.material.valor = "Granito".into();
        predio.so_planilha = true;
        estado.banco.lock().unwrap().salvar_obra(&predio, None).unwrap();
        (dir, estado, predio)
    }

    fn nomes(v: &[&str]) -> Vec<String> {
        v.iter().map(|s| s.to_string()).collect()
    }

    fn equipamento(obra_id: &str, modelo: &str) -> EquipamentoInput {
        serde_json::from_value(serde_json::json!({
            "jobId": obra_id, "category": "cuba", "label": "Cuba", "brand": "Teka", "model": modelo, "reference": "",
            "installation": "", "providedByCompany": false, "cutoutSize": "48.0", "notes": ""
        }))
        .unwrap()
    }

    fn mudar(obra_id: &str, campo: &str, valor: &str) -> AtualizacaoObraInput {
        serde_json::from_value(serde_json::json!({ "jobId": obra_id, campo: valor })).unwrap()
    }

    #[test]
    fn apartamento_e_obra_completa_que_segue_o_predio() {
        let (dir, estado, predio) = preparar();
        let v = adicionar_apartamentos_impl(&estado, &predio.id, &nomes(&["1A", "1B"])).unwrap();
        assert_eq!(v.len(), 3);
        assert!(!v[0].so_planilha, "o prédio da planilha passa a ser enviado ao Drive");
        let (a, b) = (v[1].id.clone(), v[2].id.clone());
        assert!(adicionar_apartamentos_impl(&estado, &predio.id, &nomes(&["2A", "1a"])).is_err());
        assert!(adicionar_apartamentos_impl(&estado, &a, &nomes(&["X"])).is_err(), "apartamento não tem apartamentos");
        assert_eq!(obter_bootstrap_impl(&estado).unwrap().obras.len(), 3, "o pedido recusado não criou nada");

        let p = salvar_equipamento_impl(&estado, equipamento(&predio.id, "Be Linea")).unwrap();
        let cuba = p.equipamentos[0].id.clone();
        let apto = marcar_equipamento_apartamento_impl(&estado, &a, &cuba, EquipamentoNoApartamento::Diferente).unwrap();
        assert!(marcar_equipamento_apartamento_impl(&estado, &predio.id, &cuba, EquipamentoNoApartamento::Igual).is_err());
        // Excluir o próprio devolve o do prédio, e a exclusão fica marcada para sincronizar.
        let apto = excluir_equipamento_impl(&estado, &a, &apto.equipamentos[0].id).unwrap();
        assert!(apto.equipamentos[0].excluido_em.is_some());
        let banco = estado.banco.lock().unwrap();
        assert_eq!(com_heranca(&banco, &apto).unwrap().equipamentos[0].modelo, "Be Linea");
        drop(banco);

        // Dados: diferente grava-se; igual ao prédio volta a segui-lo; o nome nunca é o automático.
        let ler = |id: &str| estado.banco.lock().unwrap().ler_obra(id).unwrap().unwrap();
        atualizar_dados_obra_impl(&estado, mudar(&a, "material", "Quartzo")).unwrap();
        atualizar_dados_obra_impl(&estado, mudar(&a, "client", "Maria")).unwrap();
        assert_eq!((ler(&a).dados.material.valor.as_str(), ler(&a).dados.nome.valor.as_str()), ("Quartzo", "1A"));
        atualizar_dados_obra_impl(&estado, mudar(&a, "material", " Granito ")).unwrap();
        assert_eq!(ler(&a).dados.material.valor, "");
        assert!(atualizar_dados_obra_impl(&estado, mudar(&a, "name", "1b")).is_err());
        assert!(atualizar_dados_obra_impl(&estado, mudar(&a, "name", "  ")).is_err());
        atualizar_dados_obra_impl(&estado, mudar(&a, "name", "R/C")).unwrap();

        // Checklist: responder igual ao prédio não fica como diferente.
        let sim = Resposta { tem: Some(true), ..Default::default() };
        responder_item_obra_impl(&estado, &predio.id, "rodatampos", sim.clone()).unwrap();
        responder_item_obra_impl(&estado, &b, "rodatampos", Resposta { tem: Some(false), ..Default::default() }).unwrap();
        assert_eq!(ler(&b).itens.respostas.len(), 1);
        responder_item_obra_impl(&estado, &b, "rodatampos", sim).unwrap();
        assert!(ler(&b).itens.respostas.is_empty());

        // Exportar o prédio leva os apartamentos, cada um com o que herda.
        let destino = dir.path().join("saida");
        let r = exportar_pasta_obra_pc_impl(&estado, &predio.id, &destino).unwrap();
        let resumo = std::fs::read_to_string(std::path::Path::new(&r.pasta_final).join("R-C").join("RESUMO-OBRA.txt")).unwrap();
        assert!(resumo.contains("Be Linea") && resumo.contains("OBRA: PREDIO AZUL · R/C"), "{resumo}");
        let so_um = exportar_pasta_obra_pc_impl(&estado, &b, &destino).unwrap();
        assert!(so_um.pasta_final.ends_with("PREDIO AZUL - 1B"), "{}", so_um.pasta_final);
    }

    #[test]
    fn lixeira_e_arquivo_mantem_predio_e_apartamentos_juntos() {
        let (_dir, estado, predio) = preparar();
        let v = adicionar_apartamentos_impl(&estado, &predio.id, &nomes(&["1A", "1B"])).unwrap();
        let (a, b) = (v[1].id.clone(), v[2].id.clone());
        let ler = |id: &str| estado.banco.lock().unwrap().ler_obra(id).unwrap();
        let ids = |e: &EstadoApp| obter_bootstrap_impl(e).unwrap().obras.into_iter().map(|o| o.id).collect::<Vec<_>>();

        assert!(arquivar_impl(&estado, &a).is_err(), "o apartamento segue o prédio");
        let mut antigo = ler(&b).unwrap();
        antigo.ciclo_em = Some("2020-01-01T00:00:00Z".into());
        estado.banco.lock().unwrap().salvar_obra(&antigo, None).unwrap();
        aplicar_ciclo(&estado).unwrap();
        assert!(ler(&b).unwrap().excluido_em.is_none(), "apartamento não vai sozinho para a Lixeira");

        let lix = mover_obra_lixeira_impl(&estado, &a).unwrap();
        assert_eq!(lix.itens[0].descricao, "PREDIO AZUL · 1A");
        mover_obra_lixeira_impl(&estado, &predio.id).unwrap();
        assert!(ids(&estado).is_empty(), "com o prédio na Lixeira, os apartamentos não aparecem soltos");
        // Restaurar um apartamento traz também o prédio, senão ficaria sem lugar.
        assert!(restaurar_itens_lixeira_impl(&estado, std::slice::from_ref(&a)).unwrap().itens.is_empty());
        assert_eq!(ids(&estado).len(), 3);

        mover_obra_lixeira_impl(&estado, &a).unwrap();
        mover_obra_lixeira_impl(&estado, &predio.id).unwrap();
        std::fs::create_dir_all(estado.dir_midia.join(&b)).unwrap();
        assert!(apagar_lixeira_impl(&estado, std::slice::from_ref(&predio.id), "nao").is_err());
        assert!(ler(&b).is_some());
        assert_eq!(apagar_lixeira_impl(&estado, std::slice::from_ref(&predio.id), "LIMPAR").unwrap(), 1);
        assert!([&predio.id, &a, &b].iter().all(|id| ler(id).is_none()));
        assert!(!estado.dir_midia.join(&b).exists());
        assert!(estado.banco.lock().unwrap().ler_lixeira().unwrap().itens.is_empty());
        assert_eq!(estado.banco.lock().unwrap().listar_exclusoes_drive().unwrap().len(), 3);
    }

    #[test]
    fn predio_da_versao_anterior_e_convertido_uma_vez() {
        let (_dir, estado, mut predio) = preparar();
        predio.predio.as_mut().unwrap().apartamentos.push(Apartamento {
            id: "apt-1".into(), nome: "1A".into(), ordem: "1A".into(), pasta_id: None, fotos: vec![], notas: vec![],
            conferencia: Default::default(), equipamentos: vec![], criado_em: agora_utc_iso(), atualizado_em: agora_utc_iso(),
            excluido_em: None,
        });
        estado.banco.lock().unwrap().salvar_obra(&predio, None).unwrap();
        assert_eq!(obter_bootstrap_impl(&estado).unwrap().obras.len(), 2);
        atualizar_dados_obra_impl(&estado, mudar("apt-1", "material", "Quartzo")).unwrap();
        // A lista antiga volta por um aparelho não atualizado: não duplica nem apaga o que mudou.
        estado.banco.lock().unwrap().salvar_obra(&predio, None).unwrap();
        let obras = obter_bootstrap_impl(&estado).unwrap().obras;
        assert_eq!(obras.len(), 2);
        assert_eq!(obras.iter().find(|o| o.id == "apt-1").unwrap().dados.material.valor, "Quartzo");
    }
}
