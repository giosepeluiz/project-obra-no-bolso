//! Checklist de cada obra: a lista de itens (editável) e as respostas.
//! Resposta ausente significa "ainda não respondido", diferente de "não".

use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

pub const GRUPOS: [&str; 2] = ["bancada", "logistica"];
/// "simNao", "lado" (sim/não e esquerda/direita) ou "nivel" (fácil/médio/difícil e observação).
pub const TIPOS: [&str; 3] = ["simNao", "lado", "nivel"];
/// Item que também cria um equipamento e aceita modelo e fotos.
pub const ID_TOMADA: &str = "tomada-bancada";

const ID_ESCADAS: &str = "dificuldade-escadas";
const ID_ESCADAS_ANTIGO: &str = "escadas";
const APOSENTADO_EM: &str = "2026-12-14T00:00:00Z";

const MAX_OBS: usize = 500;
const MAX_ROTULO: usize = 80;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ItemChecklist {
    pub id: String,
    /// Vazio nos itens de fábrica que não foram renomeados: a tela usa o nome traduzido.
    #[serde(rename = "label", alias = "rotulo")]
    pub rotulo: String,
    #[serde(rename = "group", alias = "grupo")]
    pub grupo: String,
    #[serde(rename = "type", alias = "tipo")]
    pub tipo: String,
    #[serde(rename = "factoryDefault", alias = "padraoFabrica")]
    pub padrao_fabrica: bool,
    #[serde(default, rename = "deletedAt", alias = "excluidoEm")]
    pub excluido_em: Option<String>,
}

const FABRICA: [(&str, &str, &str, &str); 14] = [
    ("rodatampos", "Rodatampos", "bancada", "simNao"),
    ("rasgos", "Rasgos de escorrimento", "bancada", "lado"),
    ("rebaixo", "Rebaixo de escorrimento", "bancada", "lado"),
    ("doseador", "Doseador", "bancada", "lado"),
    ("triturador", "Triturador", "bancada", "lado"),
    ("filtro-agua", "Filtro de água", "bancada", "lado"),
    (ID_TOMADA, "Tomada de bancada", "bancada", "simNao"),
    ("estacionamento", "Estacionamento", "logistica", "nivel"),
    ("mais-pessoas", "Precisa de mais pessoas", "logistica", "simNao"),
    ("carro", "Precisa de carro de transporte", "logistica", "simNao"),
    ("grua", "Precisa de grua ou plataforma elevatória", "logistica", "simNao"),
    ("elevador", "Cabe no elevador", "logistica", "simNao"),
    (ID_ESCADAS, "Dificuldade com as escadas", "logistica", "nivel"),
    // Aposentado: a pergunta era ao contrário, por isso as respostas antigas ficam nele.
    (ID_ESCADAS_ANTIGO, "Passa pelas escadas", "logistica", "simNao"),
];

pub fn itens_de_fabrica() -> Vec<ItemChecklist> {
    FABRICA
        .iter()
        .map(|(id, _, grupo, tipo)| ItemChecklist {
            id: id.to_string(),
            rotulo: String::new(),
            grupo: grupo.to_string(),
            tipo: tipo.to_string(),
            padrao_fabrica: true,
            excluido_em: (*id == ID_ESCADAS_ANTIGO).then(|| APOSENTADO_EM.to_string()),
        })
        .collect()
}

/// Acrescenta novos itens de fábrica (ex.: escadas e filtro de água) a uma lista já guardada.
pub fn atualizar_lista(mut lista: Vec<ItemChecklist>) -> Vec<ItemChecklist> {
    if !lista.iter().any(|i| i.id == "filtro-agua") {
        if let Some(filtro) = itens_de_fabrica().into_iter().find(|i| i.id == "filtro-agua") {
            let pos = lista
                .iter()
                .position(|i| i.id == "triturador")
                .map(|p| p + 1)
                .or_else(|| lista.iter().position(|i| i.id == ID_TOMADA));
            match pos {
                Some(p) => lista.insert(p, filtro),
                None => lista.push(filtro),
            }
        }
    }
    if lista.iter().any(|i| i.id == ID_ESCADAS) {
        return lista;
    }
    let posicao = lista.iter().position(|i| i.id == ID_ESCADAS_ANTIGO);
    if posicao.is_some_and(|p| lista[p].excluido_em.is_some() || !lista[p].rotulo.is_empty()) {
        return lista;
    }
    if let Some(novo) = itens_de_fabrica().into_iter().find(|i| i.id == ID_ESCADAS) {
        match posicao {
            Some(p) => {
                lista[p].excluido_em = Some(APOSENTADO_EM.into());
                lista.insert(p, novo);
            }
            None => lista.push(novo),
        }
    }
    lista
}

pub fn nome_do_item(item: &ItemChecklist) -> &str {
    if !item.rotulo.is_empty() {
        return &item.rotulo;
    }
    FABRICA.iter().find(|f| f.0 == item.id).map_or(item.id.as_str(), |f| f.1)
}

fn rotulo_valido(rotulo: &str) -> Result<String, String> {
    let r = rotulo.trim();
    if r.is_empty() || r.chars().count() > MAX_ROTULO {
        return Err(format!("O nome do item é obrigatório e pode ter até {MAX_ROTULO} letras."));
    }
    Ok(r.to_string())
}

pub fn adicionar_item(
    lista: &mut Vec<ItemChecklist>,
    id: String,
    rotulo: &str,
    grupo: &str,
    tipo: &str,
) -> Result<(), String> {
    if !GRUPOS.contains(&grupo) || !TIPOS.contains(&tipo) {
        return Err("Grupo ou tipo de item inválido.".into());
    }
    lista.push(ItemChecklist {
        id,
        rotulo: rotulo_valido(rotulo)?,
        grupo: grupo.into(),
        tipo: tipo.into(),
        padrao_fabrica: false,
        excluido_em: None,
    });
    Ok(())
}

/// Muda nome e grupo. O tipo não muda, porque as respostas já dadas dependem dele.
pub fn editar_item(lista: &mut [ItemChecklist], id: &str, rotulo: &str, grupo: &str) -> Result<(), String> {
    if !GRUPOS.contains(&grupo) {
        return Err("Grupo inválido.".into());
    }
    let item = lista.iter_mut().find(|i| i.id == id).ok_or("Item não encontrado.")?;
    let novo = rotulo_valido(rotulo)?;
    // Só mudar de grupo não transforma o nome traduzido em texto fixo.
    if novo != nome_do_item(item) {
        item.rotulo = novo;
    }
    item.grupo = grupo.into();
    Ok(())
}

/// Exclusão lógica: as respostas já gravadas nas obras continuam lá.
pub fn excluir_item(lista: &mut [ItemChecklist], id: &str, agora: &str) -> Result<(), String> {
    let item = lista.iter_mut().find(|i| i.id == id).ok_or("Item não encontrado.")?;
    item.excluido_em = Some(agora.into());
    Ok(())
}

/// Traz de volta os itens de fábrica, sem mexer nos criados pela pessoa.
pub fn restaurar_fabrica(lista: &mut Vec<ItemChecklist>) {
    for padrao in itens_de_fabrica() {
        match lista.iter_mut().find(|i| i.id == padrao.id) {
            Some(existente) if padrao.excluido_em.is_none() => existente.excluido_em = None,
            Some(_) => {}
            None => lista.push(padrao),
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct Resposta {
    #[serde(rename = "has", alias = "tem")]
    pub tem: Option<bool>,
    #[serde(rename = "side", alias = "lado")]
    pub lado: Option<String>,
    #[serde(rename = "level", alias = "nivel")]
    pub nivel: Option<String>,
    #[serde(rename = "notes", alias = "obs")]
    pub obs: String,
}

pub type Respostas = BTreeMap<String, Resposta>;

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct ItensObra {
    #[serde(rename = "answers", alias = "respostas")]
    pub respostas: Respostas,
    /// Até 3 versões anteriores, da mais recente para a mais antiga.
    #[serde(rename = "history", alias = "historico")]
    pub historico: Vec<Respostas>,
    /// Quando cada item foi respondido ou limpo: ao juntar dois aparelhos vale a resposta mais nova.
    #[serde(rename = "answeredAt", skip_serializing_if = "BTreeMap::is_empty")]
    pub respondido_em: BTreeMap<String, String>,
}

impl ItensObra {
    /// Valida e grava a resposta de um item, guardando o conjunto anterior no histórico.
    pub fn responder(&mut self, id: &str, mut r: Resposta) -> Result<(), String> {
        r.lado = match r.lado.as_deref() {
            None => None,
            Some("left" | "esquerda") => Some("left".into()),
            Some("right" | "direita") => Some("right".into()),
            Some(_) => return Err("O lado deve ser esquerda ou direita.".into()),
        };
        r.nivel = match r.nivel.as_deref() {
            None => None,
            Some("easy" | "facil") => Some("easy".into()),
            Some("medium" | "medio") => Some("medium".into()),
            Some("hard" | "dificil") => Some("hard".into()),
            Some(_) => return Err("Dificuldade inválida.".into()),
        };
        if r.tem != Some(true) {
            r.lado = None;
        }
        r.obs = r.obs.trim().to_string();
        if r.obs.chars().count() > MAX_OBS {
            return Err(format!("A observação pode ter até {MAX_OBS} letras."));
        }
        let mut novo = self.respostas.clone();
        if r == Resposta::default() {
            novo.remove(id);
        } else {
            novo.insert(id.to_string(), r);
        }
        if novo != self.respostas {
            self.historico.insert(0, std::mem::replace(&mut self.respostas, novo));
            self.historico.truncate(3);
            self.respondido_em.insert(id.to_string(), crate::model::agora_utc_iso());
        }
        Ok(())
    }

    /// Linhas "Nome: resposta" do que foi respondido (usadas no resumo exportado).
    pub fn linhas_resumo(&self, lista: &[ItemChecklist]) -> Vec<String> {
        lista
            .iter()
            .filter_map(|item| {
                let r = self.respostas.get(&item.id)?;
                let mut partes = Vec::new();
                if let Some(t) = r.tem {
                    partes.push(if t { "Sim" } else { "Não" }.to_string());
                }
                if let Some(l) = &r.lado {
                    partes.push(format!("({l})"));
                }
                if let Some(n) = &r.nivel {
                    partes.push(match n.as_str() {
                        "easy" | "facil" => "Fácil".into(),
                        "medium" | "medio" => "Médio".into(),
                        _ => "Difícil".into(),
                    });
                }
                if !r.obs.is_empty() {
                    partes.push(r.obs.clone());
                }
                Some(format!("{}: {}", nome_do_item(item), partes.join(" ")))
            })
            .collect()
    }
}

#[cfg(test)]
mod testes {
    use super::*;

    fn sim(lado: Option<&str>) -> Resposta {
        Resposta { tem: Some(true), lado: lado.map(Into::into), ..Default::default() }
    }

    #[test]
    fn escadas_nova_entra_sem_inverter_respostas_antigas() {
        let mut antiga = itens_de_fabrica();
        antiga.retain(|i| i.id != ID_ESCADAS);
        antiga.iter_mut().find(|i| i.id == ID_ESCADAS_ANTIGO).unwrap().excluido_em = None;
        let nova = atualizar_lista(antiga.clone());
        assert!(nova.iter().any(|i| i.id == ID_ESCADAS && i.excluido_em.is_none()));
        assert!(nova.iter().any(|i| i.id == ID_ESCADAS_ANTIGO && i.excluido_em.is_some()));
        assert_eq!(atualizar_lista(nova.clone()), nova);
        let mut renomeada = antiga;
        renomeada.iter_mut().find(|i| i.id == ID_ESCADAS_ANTIGO).unwrap().rotulo = "Escadas largas".into();
        assert_eq!(atualizar_lista(renomeada.clone()), renomeada);
        let mut restaurada = nova;
        restaurar_fabrica(&mut restaurada);
        assert!(restaurada.iter().any(|i| i.id == ID_ESCADAS_ANTIGO && i.excluido_em.is_some()));
    }

    #[test]
    fn respostas_validadas_com_tres_versoes() {
        let mut a = ItensObra::default();
        assert!(a.responder("doseador", sim(Some("cima"))).is_err());
        a.responder("triturador", Resposta { tem: Some(false), lado: Some("esquerda".into()), ..Default::default() }).unwrap();
        assert_eq!(a.respostas["triturador"].lado, None);
        for lado in ["esquerda", "direita", "esquerda", "direita", "direita"] {
            a.responder("doseador", sim(Some(lado))).unwrap();
        }
        assert_eq!(a.historico.len(), 3);
        // Repetir a mesma resposta não gasta uma versão.
        assert_eq!(a.historico[0]["doseador"].lado.as_deref(), Some("left"));
    }

    #[test]
    fn criar_renomear_excluir_e_restaurar_sem_perder_respostas() {
        let mut lista = itens_de_fabrica();
        let mut obra = ItensObra::default();
        adicionar_item(&mut lista, "x1".into(), " Torneira extraível ", "bancada", "simNao").unwrap();
        assert!(adicionar_item(&mut lista, "x2".into(), "  ", "bancada", "simNao").is_err());
        assert!(adicionar_item(&mut lista, "x3".into(), "A", "outro", "simNao").is_err());
        obra.responder("x1", sim(None)).unwrap();
        editar_item(&mut lista, "x1", "Torneira alta", "bancada").unwrap();
        editar_item(&mut lista, "grua", "Precisa de grua ou plataforma elevatória", "logistica").unwrap();
        assert!(lista.iter().find(|i| i.id == "grua").unwrap().rotulo.is_empty());
        excluir_item(&mut lista, "x1", "2026-12-13").unwrap();
        excluir_item(&mut lista, "rodatampos", "2026-12-13").unwrap();
        assert_eq!(obra.linhas_resumo(&lista), vec!["Torneira alta: Sim"]);
        restaurar_fabrica(&mut lista);
        assert!(lista.iter().find(|i| i.id == "rodatampos").unwrap().excluido_em.is_none());
        assert!(lista.iter().find(|i| i.id == "x1").unwrap().excluido_em.is_some());
    }
}
