//! Regras de negócio da obra, limites, medidas, prédios, vínculos, nota-ponteiro,
//! CRUD de categorias de equipamentos e Lixeira.

use std::collections::BTreeMap;

use regex::Regex;
use thiserror::Error;

use crate::model::{
    agora_utc_iso, novo_id_v7, Apartamento, CategoriaEquipamento, ConclusaoObra, Conferencia,
    ContextoFoto, DadosObra, EntradaHistorico, Equipamento, EquipamentoSnapshot, EstadoObra, Foto,
    IndiceLixeira, ItemLixeira, Localizacao, ModoEquipamentosPredio, MotivoHistorico, Nota, Obra,
    OrigemNota, Predio, TipoNota, TipoObra, ESQUEMA_ATUAL,
};

pub const LIMITE_FOTOS_OBRA: usize = 50;
pub const LIMITE_FOTOS_EQUIPAMENTO: usize = 10;
pub const LIMITE_FOTOS_FACHADA: usize = 5;
pub const LIMITE_FOTOS_RASCUNHO: usize = 10;
pub const LIMITE_DESENHOS_TECNICOS: usize = 3;

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroRegraObra {
    #[error("Limite máximo de fotos atingido para este contexto ({0}).")]
    LimiteFotosAtingido(usize),
    #[error("Apartamento não encontrado.")]
    ApartamentoNaoEncontrado,
    #[error("Equipamento não encontrado.")]
    EquipamentoNaoEncontrado,
    #[error("Categoria de equipamento não encontrada.")]
    CategoriaNaoEncontrada,
    #[error("Item não encontrado na Lixeira.")]
    ItemLixeiraNaoEncontrado,
    #[error("Obra de origem ainda está na Lixeira. Confirme restaurar a obra junto.")]
    ObraOrigemNaLixeira,
}

pub fn limite_fotos_por_contexto(ctx: ContextoFoto) -> usize {
    match ctx {
        ContextoFoto::Obra => LIMITE_FOTOS_OBRA,
        ContextoFoto::Equipamento => LIMITE_FOTOS_EQUIPAMENTO,
        ContextoFoto::Fachada => LIMITE_FOTOS_FACHADA,
        ContextoFoto::Rascunho => LIMITE_FOTOS_RASCUNHO,
        ContextoFoto::AcessoObra => LIMITE_FOTOS_EQUIPAMENTO,
        ContextoFoto::Nota => LIMITE_FOTOS_OBRA,
        ContextoFoto::DesenhoTecnico => LIMITE_DESENHOS_TECNICOS,
    }
}

/// Valida se é possível adicionar uma nova foto no contexto informado (`T-022`).
pub fn validar_adicao_foto(fotos_ativas_no_contexto: usize, ctx: ContextoFoto) -> Result<(), ErroRegraObra> {
    let lim = limite_fotos_por_contexto(ctx);
    if fotos_ativas_no_contexto >= lim {
        return Err(ErroRegraObra::LimiteFotosAtingido(lim));
    }
    Ok(())
}

/// Normaliza medidas da obra para sempre usarem ponto decimal (`.`) em vez de vírgula (`T-032`).
pub fn normalizar_medida_cm(entrada: &str) -> String {
    let re = Regex::new(r"(\d+),(\d+)").unwrap();
    re.replace_all(entrada.trim(), "$1.$2").to_string()
}

/// Cria uma nova obra já com todos os campos versionados e timestamps obrigatórios.
pub fn criar_obra(
    nome: &str,
    tipo: TipoObra,
    origem_plataforma: &str,
    aparelho_id: &str,
    agora: &str,
) -> Obra {
    use crate::model::CampoVersionado;
    let estado = if origem_plataforma == "pc" {
        EstadoObra::Preparada
    } else {
        EstadoObra::EmObra
    };

    Obra {
        esquema: ESQUEMA_ATUAL,
        id: novo_id_v7(),
        tipo,
        estado,
        origem: origem_plataforma.to_string(),
        criado_em: agora.to_string(),
        atualizado_em: agora.to_string(),
        atualizado_por: aparelho_id.to_string(),
        versao: 1,
        dados: DadosObra {
            nome: CampoVersionado::novo(nome.to_string(), aparelho_id, agora),
            fo: CampoVersionado::novo(String::new(), aparelho_id, agora),
            orc: CampoVersionado::novo(String::new(), aparelho_id, agora),
            cliente: CampoVersionado::novo(String::new(), aparelho_id, agora),
            dono_da_obra: CampoVersionado::novo(String::new(), aparelho_id, agora),
            telefone: CampoVersionado::novo(String::new(), aparelho_id, agora),
            telefone_dono: CampoVersionado::novo(String::new(), aparelho_id, agora),
            contato: CampoVersionado::novo(String::new(), aparelho_id, agora),
            material: CampoVersionado::novo(String::new(), aparelho_id, agora),
            espessura: CampoVersionado::novo(String::new(), aparelho_id, agora),
            frentes: CampoVersionado::novo(String::new(), aparelho_id, agora),
            instalacao: CampoVersionado::novo(String::new(), aparelho_id, agora),
            pormenores: CampoVersionado::novo(String::new(), aparelho_id, agora),
            data_visita: CampoVersionado::novo(String::new(), aparelho_id, agora),
            tecnico: CampoVersionado::novo(String::new(), aparelho_id, agora),
            morada: CampoVersionado::novo(String::new(), aparelho_id, agora),
        },
        localizacao: Localizacao::default(),
        fotos: Vec::new(),
        videos_acesso: Vec::new(),
        equipamentos: Vec::new(),
        notas: Vec::new(),
        acesso_nota_ids: Vec::new(),
        conferencia: Conferencia::default(),
        itens: Default::default(),
        predio: if tipo == TipoObra::Predio {
            Some(Predio {
                equipamentos_no: ModoEquipamentosPredio::Apartamento,
                apartamentos: Vec::new(),
            })
        } else {
            None
        },
        anexos: Vec::new(),
        conclusao: ConclusaoObra::default(),
        ciclo_em: Some(agora.to_string()),
        arquivada_em: None,
        medida_em: None,
        drive_pasta_id: None,
        drive_obra_json_id: None,
        sincronizada_versao: 0,
        planilha: None,
        link_pasta_planilha: None,
        excluido_em: None,
        so_planilha: false,
        spreadsheet_key: None,
        predio_id: None,
        equipamentos_ocultos: None,
    }
}

/// Ao abrir no Android uma retificação `Preparada`, ela passa automaticamente para `EmObra` (`T-023`).
pub fn abrir_no_android(obra: &mut Obra, aparelho_id: &str, agora: &str) {
    if obra.estado == EstadoObra::Preparada {
        obra.estado = EstadoObra::EmObra;
        obra.so_planilha = false;
        obra.atualizado_em = agora.to_string();
        obra.atualizado_por = aparelho_id.to_string();
        obra.versao += 1;
    }
}

/// Conclui a retificação registrando pendências encontradas (`T-023`).
pub fn concluir_retificacao(obra: &mut Obra, pendencias: Vec<String>, aparelho_id: &str, agora: &str) {
    obra.estado = EstadoObra::Concluida;
    obra.so_planilha = false;
    obra.conclusao.concluida_em = Some(agora.to_string());
    obra.conclusao.pendencias_na_conclusao = pendencias;
    obra.atualizado_em = agora.to_string();
    obra.atualizado_por = aparelho_id.to_string();
    obra.versao += 1;
}

/// Ao editar uma obra já `Concluida`, ela continua `Concluida` e registra `editada_apos_conclusao_em` (`T-023`).
pub fn registrar_edicao_obra(obra: &mut Obra, aparelho_id: &str, agora: &str) {
    if obra.estado == EstadoObra::Concluida {
        obra.conclusao.editada_apos_conclusao_em = Some(agora.to_string());
    }
    obra.so_planilha = false;
    obra.atualizado_em = agora.to_string();
    obra.atualizado_por = aparelho_id.to_string();
    obra.versao += 1;
}

/// Gera chave de ordenação natural para apartamentos de prédio (`T-027`):
/// Bloco, depois andar (R/C = 0, cave = -1, 1º = 1, 2º = 2, 10º = 10...), depois lado (ESQ/DTO/FRT/letra).
pub fn chave_ordem_apartamento(nome: &str) -> (String, i32, String) {
    let up = nome.to_uppercase();
    let re_bloco = Regex::new(r"BLOCO\s+([A-Z0-9]+)").unwrap();
    let bloco = re_bloco
        .captures(&up)
        .map(|c| c[1].to_string())
        .unwrap_or_default();

    let andar = if up.contains("CV") || up.contains("CAVE") {
        -1
    } else if up.contains("R/C") || up.contains("RC") || up.contains("TÉRREO") || up.contains("TERREO") {
        0
    } else {
        let re_andar = Regex::new(r"(\d{1,3})\s*[º°]").unwrap();
        re_andar
            .captures(&up)
            .and_then(|c| c[1].parse::<i32>().ok())
            .unwrap_or(9999)
    };

    let lado = if up.contains("ESQ") {
        "1_ESQ".to_string()
    } else if up.contains("FRT") || up.contains("FRENTE") {
        "2_FRT".to_string()
    } else if up.contains("DTO") || up.contains("DIREITO") {
        "3_DTO".to_string()
    } else {
        format!("4_{up}")
    };

    (bloco, andar, lado)
}

pub fn ordenar_apartamentos(apartamentos: &mut [Apartamento]) {
    apartamentos.sort_by_key(|a| chave_ordem_apartamento(&a.nome));
}

/// Resolve um equipamento efetivo seguindo vínculos (`T-028`) e modo `Predio` vs `Apartamento` (`T-029`).
pub fn equipamentos_efetivos_apartamento<'a>(
    obra: &'a Obra,
    apartamento_id: &str,
) -> Vec<&'a Equipamento> {
    let Some(predio) = &obra.predio else {
        return obra
            .equipamentos
            .iter()
            .filter(|e| e.excluido_em.is_none())
            .collect();
    };
    if predio.equipamentos_no == ModoEquipamentosPredio::Predio {
        return obra
            .equipamentos
            .iter()
            .filter(|e| e.excluido_em.is_none())
            .collect();
    }

    let Some(apt) = predio.apartamentos.iter().find(|a| a.id == apartamento_id) else {
        return Vec::new();
    };

    apt.equipamentos
        .iter()
        .filter(|e| e.excluido_em.is_none())
        .filter_map(|e| {
            if let Some(vinc) = &e.vinculo_de {
                predio
                    .apartamentos
                    .iter()
                    .find(|orig| orig.id == vinc.apartamento_id)
                    .and_then(|orig| orig.equipamentos.iter().find(|x| x.id == vinc.equipamento_id))
                    .filter(|x| x.excluido_em.is_none())
            } else {
                Some(e)
            }
        })
        .collect()
}

/// Desvincula um equipamento no apartamento destino copiando os dados e IDs de foto do original (`T-028`).
pub fn desvincular_equipamento(
    obra: &mut Obra,
    apartamento_id: &str,
    equipamento_id: &str,
    aparelho_id: &str,
    agora: &str,
) -> Result<(), ErroRegraObra> {
    let predio = obra
        .predio
        .as_mut()
        .ok_or(ErroRegraObra::ApartamentoNaoEncontrado)?;

    let vinculo = predio
        .apartamentos
        .iter()
        .find(|a| a.id == apartamento_id)
        .and_then(|a| a.equipamentos.iter().find(|e| e.id == equipamento_id))
        .and_then(|e| e.vinculo_de.clone());

    let Some(v) = vinculo else {
        return Ok(());
    };

    let original = predio
        .apartamentos
        .iter()
        .find(|a| a.id == v.apartamento_id)
        .and_then(|a| a.equipamentos.iter().find(|e| e.id == v.equipamento_id))
        .cloned()
        .ok_or(ErroRegraObra::EquipamentoNaoEncontrado)?;

    let apt_dest = predio
        .apartamentos
        .iter_mut()
        .find(|a| a.id == apartamento_id)
        .ok_or(ErroRegraObra::ApartamentoNaoEncontrado)?;

    let eq_dest = apt_dest
        .equipamentos
        .iter_mut()
        .find(|e| e.id == equipamento_id)
        .ok_or(ErroRegraObra::EquipamentoNaoEncontrado)?;

    eq_dest.categoria = original.categoria;
    eq_dest.rotulo = original.rotulo;
    eq_dest.marca = original.marca;
    eq_dest.modelo = original.modelo;
    eq_dest.referencia = original.referencia;
    eq_dest.instalacao = original.instalacao;
    eq_dest.origem = original.origem;
    eq_dest.medida_corte = original.medida_corte;
    eq_dest.observacao = original.observacao;
    eq_dest.fotos = original.fotos;
    eq_dest.vinculo_de = None;
    eq_dest.atualizado_em = agora.to_string();
    eq_dest.atualizado_por = aparelho_id.to_string();
    eq_dest.versao += 1;
    Ok(())
}

/// Antes de mover um apartamento de origem para a Lixeira, converte vínculos dependentes em cópias (`T-028`).
pub fn converter_vinculos_antes_de_apagar_apartamento(
    obra: &mut Obra,
    apartamento_origem_id: &str,
    aparelho_id: &str,
    agora: &str,
) -> Vec<String> {
    let mut afetados = Vec::new();
    let Some(predio) = &obra.predio else {
        return afetados;
    };

    let mut pares = Vec::new();
    for apt in &predio.apartamentos {
        if apt.id == apartamento_origem_id || apt.excluido_em.is_some() {
            continue;
        }
        for eq in &apt.equipamentos {
            if let Some(v) = &eq.vinculo_de {
                if v.apartamento_id == apartamento_origem_id {
                    pares.push((apt.id.clone(), eq.id.clone(), apt.nome.clone()));
                }
            }
        }
    }

    for (apt_id, eq_id, apt_nome) in pares {
        if desvincular_equipamento(obra, &apt_id, &eq_id, aparelho_id, agora).is_ok() {
            afetados.push(apt_nome);
        }
    }
    afetados
}

/// Adiciona uma nota no Acesso à obra guardando o texto uma única vez em `obra.notas`
/// e mantendo apenas o ponteiro `nota_id` em `obra.acesso_nota_ids`.
pub fn adicionar_nota_acesso_como_ponteiro(
    obra: &mut Obra,
    tipo: TipoNota,
    texto: String,
    aparelho_id: &str,
    agora: &str,
) -> String {
    let id = novo_id_v7();
    obra.notas.push(Nota {
        id: id.clone(),
        tipo,
        origem: OrigemNota::AcessoObra,
        texto,
        desenho: None,
        midia: None,
        drive_midia_file_id: None,
        ordem: 0,
        criada_em: agora.to_string(),
        atualizado_em: agora.to_string(),
        atualizado_por: aparelho_id.to_string(),
        versao: 1,
        sincronizada_versao: 0,
        historico: Vec::new(),
        excluido_em: None,
    });
    obra.acesso_nota_ids.push(id.clone());
    registrar_edicao_obra(obra, aparelho_id, agora);
    id
}

pub fn notas_acesso_por_ponteiro(obra: &Obra) -> Vec<&Nota> {
    obra.acesso_nota_ids
        .iter()
        .filter_map(|id| {
            obra.notas
                .iter()
                .find(|n| &n.id == id && n.excluido_em.is_none())
        })
        .collect()
}

pub fn editar_nota_com_historico(
    nota: &mut Nota,
    novo_texto: String,
    aparelho_id: &str,
    agora: &str,
    motivo: MotivoHistorico,
) {
    nota.historico.insert(
        0,
        EntradaHistorico {
            versao: nota.versao,
            valor: nota.texto.clone(),
            atualizado_em: nota.atualizado_em.clone(),
            atualizado_por: nota.atualizado_por.clone(),
            motivo,
        },
    );
    nota.historico.truncate(3);
    nota.texto = novo_texto;
    nota.versao += 1;
    nota.atualizado_em = agora.to_string();
    nota.atualizado_por = aparelho_id.to_string();
}

pub fn atualizar_equipamento_com_historico(
    eq: &mut Equipamento,
    novo: EquipamentoSnapshot,
    aparelho_id: &str,
    agora: &str,
    motivo: MotivoHistorico,
) {
    let anterior = EquipamentoSnapshot {
        categoria: eq.categoria.clone(),
        rotulo: eq.rotulo.clone(),
        marca: eq.marca.clone(),
        modelo: eq.modelo.clone(),
        referencia: eq.referencia.clone(),
        instalacao: eq.instalacao.clone(),
        origem: eq.origem,
        medida_corte: eq.medida_corte.clone(),
        observacao: eq.observacao.clone(),
    };
    eq.historico.insert(
        0,
        EntradaHistorico {
            versao: eq.versao,
            valor: anterior,
            atualizado_em: eq.atualizado_em.clone(),
            atualizado_por: eq.atualizado_por.clone(),
            motivo,
        },
    );
    eq.historico.truncate(3);
    eq.categoria = novo.categoria;
    eq.rotulo = novo.rotulo;
    eq.marca = novo.marca;
    eq.modelo = novo.modelo;
    eq.referencia = novo.referencia;
    eq.instalacao = novo.instalacao;
    eq.origem = novo.origem;
    eq.medida_corte = novo.medida_corte;
    eq.observacao = novo.observacao;
    eq.versao += 1;
    eq.atualizado_em = agora.to_string();
    eq.atualizado_por = aparelho_id.to_string();
}

/// Catálogo padrão inicial de categorias (todas editáveis/excluíveis pelo usuário).
pub fn categorias_iniciais(aparelho_id: &str, agora: &str) -> Vec<CategoriaEquipamento> {
    let lista = [
        ("lava-loica", "Lava-loiça", "Cozinha"),
        ("placa", "Placa", "Cozinha"),
        ("placa-extra", "Placa extra (dominó)", "Cozinha"),
        ("exaustor-bancada", "Exaustor de bancada", "Cozinha"),
        ("torneira", "Torneira", "Cozinha"),
        ("doseador", "Doseador", "Cozinha"),
        ("triturador", "Triturador", "Cozinha"),
        ("filtro-agua", "Filtro de água", "Cozinha"),
        ("escorredor", "Escorredor", "Cozinha"),
        ("maquina-loica", "Máquina de lavar loiça", "Cozinha"),
        ("forno-coluna", "Forno / coluna", "Cozinha"),
        ("tomada-bancada", "Tomada de bancada", "Elétrica e instalações"),
        ("tomadas-forra", "Tomadas na forra", "Elétrica e instalações"),
        ("tubo-gas-agua", "Tubo de gás / água", "Elétrica e instalações"),
        ("janela-parapeito", "Janela / parapeito", "Elétrica e instalações"),
        ("lavatorio-wc", "Lavatório / cuba WC", "WC, lavandaria e outros"),
        ("tanque", "Tanque", "WC, lavandaria e outros"),
        ("base-duche", "Base de duche", "WC, lavandaria e outros"),
        ("lareira", "Lareira / recuperador", "WC, lavandaria e outros"),
        ("acesso-obra", "Acesso à obra", "WC, lavandaria e outros"),
    ];

    lista
        .into_iter()
        .enumerate()
        .map(|(i, (id, rotulo, grupo))| CategoriaEquipamento {
            id: id.to_string(),
            rotulo: rotulo.to_string(),
            grupo: grupo.to_string(),
            padrao_fabrica: true,
            ordem: (i + 1) as u32,
            criado_em: agora.to_string(),
            atualizado_em: agora.to_string(),
            atualizado_por: aparelho_id.to_string(),
            versao: 1,
            excluido_em: None,
        })
        .collect()
}

pub fn adicionar_categoria(
    catalogo: &mut Vec<CategoriaEquipamento>,
    rotulo: &str,
    grupo: &str,
    aparelho_id: &str,
    agora: &str,
) -> CategoriaEquipamento {
    let ordem = catalogo.iter().map(|c| c.ordem).max().unwrap_or(0) + 1;
    let cat = CategoriaEquipamento {
        id: format!("cat-{}", novo_id_v7()),
        rotulo: rotulo.trim().to_string(),
        grupo: grupo.trim().to_string(),
        padrao_fabrica: false,
        ordem,
        criado_em: agora.to_string(),
        atualizado_em: agora.to_string(),
        atualizado_por: aparelho_id.to_string(),
        versao: 1,
        excluido_em: None,
    };
    catalogo.push(cat.clone());
    cat
}

pub fn editar_categoria(
    catalogo: &mut [CategoriaEquipamento],
    id: &str,
    novo_rotulo: &str,
    novo_grupo: &str,
    aparelho_id: &str,
    agora: &str,
) -> Result<(), ErroRegraObra> {
    let cat = catalogo
        .iter_mut()
        .find(|c| c.id == id && c.excluido_em.is_none())
        .ok_or(ErroRegraObra::CategoriaNaoEncontrada)?;
    cat.rotulo = novo_rotulo.trim().to_string();
    cat.grupo = novo_grupo.trim().to_string();
    cat.atualizado_em = agora.to_string();
    cat.atualizado_por = aparelho_id.to_string();
    cat.versao += 1;
    Ok(())
}

pub fn excluir_categoria(
    catalogo: &mut [CategoriaEquipamento],
    id: &str,
    aparelho_id: &str,
    agora: &str,
) -> Result<(), ErroRegraObra> {
    let cat = catalogo
        .iter_mut()
        .find(|c| c.id == id && c.excluido_em.is_none())
        .ok_or(ErroRegraObra::CategoriaNaoEncontrada)?;
    cat.excluido_em = Some(agora.to_string());
    cat.atualizado_em = agora.to_string();
    cat.atualizado_por = aparelho_id.to_string();
    cat.versao += 1;
    Ok(())
}

/// Retorna até 4 categorias mais usadas no catálogo ativo (`T-073`).
pub fn categorias_mais_usadas<'a>(
    catalogo: &'a [CategoriaEquipamento],
    uso: &BTreeMap<String, u64>,
) -> Vec<&'a CategoriaEquipamento> {
    let mut ativas: Vec<&CategoriaEquipamento> = catalogo
        .iter()
        .filter(|c| c.excluido_em.is_none())
        .collect();
    if uso.is_empty() {
        let defaults = ["lava-loica", "placa", "tomada-bancada", "torneira"];
        let mut out = Vec::new();
        for d in defaults {
            if let Some(c) = ativas.iter().copied().find(|x| x.id == d) {
                out.push(c);
            }
        }
        return out;
    }
    ativas.sort_by(|a, b| {
        let ua = uso.get(&a.id).copied().unwrap_or(0);
        let ub = uso.get(&b.id).copied().unwrap_or(0);
        ub.cmp(&ua).then_with(|| a.ordem.cmp(&b.ordem))
    });
    ativas.truncate(4);
    ativas
}

/// Move uma foto para a Lixeira do app (`T-010`).
pub fn mover_foto_para_lixeira(
    obra: &mut Obra,
    lixeira: &mut IndiceLixeira,
    foto_id: &str,
    aparelho_id: &str,
    agora: &str,
) -> Result<(), ErroRegraObra> {
    let foto = obra
        .fotos
        .iter_mut()
        .find(|f| f.id == foto_id && f.excluido_em.is_none())
        .ok_or(ErroRegraObra::ItemLixeiraNaoEncontrado)?;
    foto.excluido_em = Some(agora.to_string());
    foto.atualizado_em = agora.to_string();

    lixeira.itens.push(ItemLixeira {
        item_id: foto.id.clone(),
        tipo: "foto".into(),
        obra_id: obra.id.clone(),
        obra_nome: obra.dados.nome.valor.clone(),
        descricao: foto.arquivo.clone(),
        caminho_original: foto.arquivo.clone(),
        pasta_original_id: None,
        nome_original: foto.arquivo.clone(),
        movido_em: agora.to_string(),
        movido_por: aparelho_id.to_string(),
    });
    lixeira.atualizado_em = agora.to_string();
    Ok(())
}

/// Restaura uma foto da Lixeira (`T-010`), adicionando `" (restaurado)"` se já houver conflito de nome.
pub fn restaurar_foto_da_lixeira(
    obra: &mut Obra,
    lixeira: &mut IndiceLixeira,
    item_id: &str,
    restaurar_obra_se_excluida: bool,
    agora: &str,
) -> Result<(), ErroRegraObra> {
    if obra.excluido_em.is_some() {
        if restaurar_obra_se_excluida {
            obra.excluido_em = None;
            obra.atualizado_em = agora.to_string();
        } else {
            return Err(ErroRegraObra::ObraOrigemNaLixeira);
        }
    }

    let pos = lixeira
        .itens
        .iter()
        .position(|i| i.item_id == item_id)
        .ok_or(ErroRegraObra::ItemLixeiraNaoEncontrado)?;
    lixeira.itens.remove(pos);
    lixeira.atualizado_em = agora.to_string();

    let nomes_ativos: Vec<String> = obra
        .fotos
        .iter()
        .filter(|f| f.excluido_em.is_none() && f.id != item_id)
        .map(|f| f.arquivo.clone())
        .collect();

    let foto = obra
        .fotos
        .iter_mut()
        .find(|f| f.id == item_id)
        .ok_or(ErroRegraObra::ItemLixeiraNaoEncontrado)?;
    foto.excluido_em = None;
    foto.atualizado_em = agora.to_string();
    if nomes_ativos.contains(&foto.arquivo) {
        foto.arquivo = acrescentar_sufixo_restaurado(&foto.arquivo);
    }
    Ok(())
}

fn acrescentar_sufixo_restaurado(nome: &str) -> String {
    if let Some((base, ext)) = nome.rsplit_once('.') {
        format!("{base} (restaurado).{ext}")
    } else {
        format!("{nome} (restaurado)")
    }
}

/// Limpa definitivamente os itens que permanecem na Lixeira (`T-010`), devolvendo os `file_id`s
/// que devem ser removidos do Drive e mantendo itens já restaurados intactos.
pub fn limpar_lixeira_definitivo(obra: &mut Obra, lixeira: &mut IndiceLixeira) -> Vec<Foto> {
    let ids_lixeira: Vec<String> = lixeira
        .itens
        .iter()
        .filter(|i| i.obra_id == obra.id && i.tipo == "foto")
        .map(|i| i.item_id.clone())
        .collect();

    let mut removidas = Vec::new();
    obra.fotos.retain(|f| {
        if ids_lixeira.contains(&f.id) && f.excluido_em.is_some() {
            removidas.push(f.clone());
            false
        } else {
            true
        }
    });

    lixeira
        .itens
        .retain(|i| !(i.obra_id == obra.id && i.tipo == "foto" && ids_lixeira.contains(&i.item_id)));
    lixeira.atualizado_em = agora_utc_iso();
    removidas
}

/// A data mais antiga entre as válidas.
pub fn mais_antiga<'a>(datas: impl IntoIterator<Item = &'a str>) -> Option<String> {
    datas.into_iter().filter_map(|d| crate::model::parse_utc(d).map(|t| (t, d))).min_by_key(|(t, _)| *t).map(|(_, d)| d.to_string())
}

/// Quando a obra foi medida: a data já guardada ou a primeira foto, vídeo ou desenho, o que vier antes.
pub fn quando_medida(obra: &Obra) -> Option<String> {
    let fotos = obra.fotos.iter().filter(|f| f.excluido_em.is_none()).map(|f| f.capturada_em.as_str());
    let videos = obra.videos_acesso.iter().filter(|v| v.excluido_em.is_none()).map(|v| v.criado_em.as_str());
    let desenhos = obra.notas.iter().filter(|n| n.excluido_em.is_none() && n.tipo == crate::model::TipoNota::Desenho).map(|n| n.criada_em.as_str());
    mais_antiga(obra.medida_em.as_deref().into_iter().chain(fotos).chain(videos).chain(desenhos))
}
