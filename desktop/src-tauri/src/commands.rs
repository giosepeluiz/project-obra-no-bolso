//! Comandos IPC do aplicativo Desktop (`Tauri 2`), com toda regra de negócio delegada ao `obra_core`
//! e separação em funções puras testáveis sem janela gráfica.

use std::collections::{BTreeMap, HashMap};
use std::fs::File;
use std::io::Write;
use std::path::{Path, PathBuf};

use base64::engine::general_purpose::STANDARD as BASE64;
use base64::Engine;
use obra_core::catalog::{self, ItemCatalogo};
use obra_core::items::{
    adicionar_item, atualizar_lista, editar_item, excluir_item, itens_de_fabrica, restaurar_fabrica, ItemChecklist, Resposta, ID_TOMADA,
};
use obra_core::database::PacoteExportacaoLocal;
use obra_core::upload::md5_hex;
use obra_core::image::{
    aplicar_giro, gerar_miniatura_512, gerar_miniatura_com_lado, jxl_para_jpeg_original, normalizar_giro,
    preparar_imagem_segura,
    sha256_hex, ResultadoPreparoImagem,
};
use obra_core::model::{
    agora_utc_iso, novo_id_v7, Anexo, CategoriaEquipamento, Conferencia,
    ConfigSincronizada, ContextoFoto, CoordenadaPrevista, DesenhoMeta, Equipamento,
    EquipamentoSnapshot, Foto, IndiceLixeira, ItemLixeira, LogotipoConfig,
    MotivoHistorico, Nota, Obra, OrigemEquipamento, OrigemNota,
    OrigemPlanilhaObra, PlanilhaVinculada, TipoNota, MidiaNota, TipoObra, VideoAcesso,
};
use obra_core::spreadsheet::{
    chave_canonica_planilha, id_deterministico_planilha, interpretar_equipamento_planilha,
    LinhaObraPlanilha, TipoNotaPlanilha,
};
use obra_core::rules::coordinates::{
    extrair_coordenadas, gerar_link_canonico, validar_coordenadas, ParCoordenadas,
    ResultadoExtracao,
};
use obra_core::rules::name::{limpar_codigo_obra, nome_automatico_com_rotulo};
use obra_core::rules::job::{
    adicionar_categoria, adicionar_nota_acesso_como_ponteiro, atualizar_equipamento_com_historico,
    categorias_iniciais, concluir_retificacao, criar_obra,
    editar_categoria, editar_nota_com_historico, excluir_categoria,
    normalizar_medida_cm, registrar_edicao_obra,
    validar_adicao_foto,
};
use obra_core::rules::photo::nomes_das_fotos;
use obra_core::rules::building::{comparar_apartamentos, excluir_equipamento, valor_proprio};
use obra_core::rules::folder::normalizar_nome_pasta;
use obra_core::rules::security::{
    validar_e_higienizar_logotipo, validar_url_externa_segura, TipoLogotipo,
};
use obra_core::{APP_BETA, VERSAO_APP};
use serde::{Deserialize, Serialize};
use tauri::State;
use zip::write::SimpleFileOptions;
use zip::CompressionMethod;

use crate::update::{
    baixar_e_aplicar_atualizacao, validar_atualizacao_segura, verificar_atualizacao_remota,
    EstadoVerificacaoAtualizacao, ResultadoAplicacaoAtualizacao, ResultadoValidacaoAtualizacao,
};
use crate::state::{ErroDesktop, EstadoApp};

#[derive(Debug, Clone, Serialize)]
pub struct BootstrapApp {
    #[serde(rename = "version")]
    pub versao: String,
    pub beta: bool,
    #[serde(rename = "os")]
    pub sistema_operacional: String,
    #[serde(rename = "arch")]
    pub arquitetura: String,
    #[serde(rename = "isPortable")]
    pub eh_portatil: bool,
    #[serde(rename = "dataDir")]
    pub dir_dados: String,
    #[serde(rename = "googleConnectedEmail")]
    pub conta_google_conectada: Option<String>,
    #[serde(rename = "googleConfigured")]
    pub google_configurado: bool,
    /// Nome e foto (`data:`) da conta Google, quando conectada.
    #[serde(rename = "googleName")]
    pub google_nome: Option<String>,
    #[serde(rename = "googlePhoto")]
    pub google_foto: Option<String>,
    /// A conta continua ligada, mas o acesso caiu: mostrar "Reconectar".
    #[serde(rename = "googleNeedsReconnect")]
    pub google_reconectar: bool,
    #[serde(rename = "googleRootFolderId")]
    pub google_pasta_raiz_id: Option<String>,
    pub config: ConfigSincronizada,
    #[serde(rename = "jobs")]
    pub obras: Vec<Obra>,
    #[serde(rename = "trashCount")]
    pub total_lixeira: usize,
    #[serde(rename = "categoryUsage")]
    pub uso_categorias: BTreeMap<String, u64>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct NovaObraInput {
    #[serde(rename = "name", alias = "nome")]
    pub nome: String,
    #[serde(rename = "isBuilding", alias = "ehPredio")]
    pub eh_predio: bool,
    #[serde(default)]
    pub fo: String,
    #[serde(default, rename = "quote", alias = "orc")]
    pub orc: String,
    #[serde(default, rename = "client", alias = "cliente")]
    pub cliente: String,
    #[serde(default, rename = "owner", alias = "donoDaObra")]
    pub dono_da_obra: String,
    #[serde(default, rename = "phone", alias = "telefone")]
    pub telefone: String,
    #[serde(default, rename = "ownerPhone", alias = "telefoneDono")]
    pub telefone_dono: String,
    #[serde(default, rename = "contact", alias = "contato")]
    pub contato: String,
    #[serde(default)]
    pub material: String,
    #[serde(default, rename = "thickness", alias = "espessura")]
    pub espessura: String,
    #[serde(default, rename = "edges", alias = "frentes")]
    pub frentes: String,
    #[serde(default, rename = "installation", alias = "instalacao")]
    pub instalacao: String,
    #[serde(default, rename = "details", alias = "pormenores")]
    pub pormenores: String,
    #[serde(default, rename = "visitDate", alias = "dataVisita")]
    pub data_visita: String,
    #[serde(default, rename = "technician", alias = "tecnico")]
    pub tecnico: String,
    #[serde(default, rename = "address", alias = "morada")]
    pub morada: String,
    #[serde(default, rename = "coordinateOrLink", alias = "coordenadaOuLink")]
    pub coordenada_ou_link: String,
}

#[derive(Debug, Clone, Serialize)]
pub struct RespostaObra {
    #[serde(rename = "job")]
    pub obra: Obra,
    #[serde(rename = "coordinateWarning")]
    pub aviso_coordenada: Option<String>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct AtualizacaoObraInput {
    #[serde(rename = "jobId", alias = "obraId")]
    pub obra_id: String,
    #[serde(default, rename = "name", alias = "nome")]
    pub nome: Option<String>,
    pub fo: Option<String>,
    #[serde(default, rename = "quote", alias = "orc")]
    pub orc: Option<String>,
    #[serde(default, rename = "client", alias = "cliente")]
    pub cliente: Option<String>,
    #[serde(default, rename = "owner", alias = "donoDaObra")]
    pub dono_da_obra: Option<String>,
    #[serde(default, rename = "phone", alias = "telefone")]
    pub telefone: Option<String>,
    #[serde(default, rename = "ownerPhone", alias = "telefoneDono")]
    pub telefone_dono: Option<String>,
    #[serde(default, rename = "contact", alias = "contato")]
    pub contato: Option<String>,
    pub material: Option<String>,
    #[serde(default, rename = "thickness", alias = "espessura")]
    pub espessura: Option<String>,
    #[serde(default, rename = "edges", alias = "frentes")]
    pub frentes: Option<String>,
    #[serde(default, rename = "installation", alias = "instalacao")]
    pub instalacao: Option<String>,
    #[serde(default, rename = "details", alias = "pormenores")]
    pub pormenores: Option<String>,
    #[serde(default, rename = "visitDate", alias = "dataVisita")]
    pub data_visita: Option<String>,
    #[serde(default, rename = "technician", alias = "tecnico")]
    pub tecnico: Option<String>,
    #[serde(default, rename = "address", alias = "morada")]
    pub morada: Option<String>,
    #[serde(default, rename = "coordinateOrLink", alias = "coordenadaOuLink")]
    pub coordenada_ou_link: Option<String>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct EquipamentoInput {
    #[serde(rename = "jobId", alias = "obraId")]
    pub obra_id: String,
    #[serde(default, rename = "applianceId", alias = "equipamentoId")]
    pub equipamento_id: Option<String>,
    #[serde(rename = "category", alias = "categoria")]
    pub categoria: String,
    #[serde(rename = "label", alias = "rotulo")]
    pub rotulo: String,
    #[serde(rename = "brand", alias = "marca")]
    pub marca: String,
    #[serde(rename = "model", alias = "modelo")]
    pub modelo: String,
    #[serde(rename = "reference", alias = "referencia")]
    pub referencia: String,
    #[serde(rename = "installation", alias = "instalacao")]
    pub instalacao: String,
    #[serde(rename = "providedByCompany", alias = "origemFornecido")]
    pub origem_fornecido: bool,
    #[serde(rename = "cutoutSize", alias = "medidaCorte")]
    pub medida_corte: String,
    #[serde(rename = "notes", alias = "observacao")]
    pub observacao: String,
    #[serde(default, rename = "noteId")]
    pub nota_id: Option<String>,
    /// Versão do equipamento quando o formulário abriu: o que chegou do outro aparelho nesse meio-tempo não se perde.
    #[serde(default, rename = "openedVersion")]
    pub versao_aberta: Option<u64>,
}

#[derive(Debug, Clone, Serialize)]
pub struct RespostaUploadArquivos {
    #[serde(rename = "job")]
    pub obra: Obra,
    #[serde(rename = "warnings")]
    pub avisos: Vec<String>,
    #[serde(rename = "filesAdded")]
    pub arquivos_adicionados: usize,
}

#[derive(Debug, Clone, Serialize)]
pub struct RespostaCoordenada {
    #[serde(rename = "valid")]
    pub valida: bool,
    #[serde(rename = "found")]
    pub encontrada: bool,
    pub lat: Option<f64>,
    pub lng: Option<f64>,
    #[serde(rename = "canonicalLink")]
    pub link_canonico: Option<String>,
    #[serde(rename = "pendingShortLink")]
    pub link_curto_pendente: Option<String>,
    #[serde(rename = "warning")]
    pub aviso: Option<String>,
}

fn err_str(e: ErroDesktop) -> String {
    e.to_string()
}

pub fn obter_bootstrap_impl(estado: &EstadoApp) -> Result<BootstrapApp, ErroDesktop> {
    let config = estado.garantir_config()?;
    crate::building::converter_apartamentos_antigos(estado)?;
    crate::lifecycle::aplicar_ciclo(estado)?;
    let indice = estado.reconstruir_indice_local()?;
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let obras = banco
        .listar_obras()
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    // Com o prédio na Lixeira, os apartamentos dele não aparecem (voltam quando ele voltar).
    let na_lixeira: std::collections::HashSet<String> =
        obras.iter().filter(|o| o.excluido_em.is_some()).map(|o| o.id.clone()).collect();
    let ativas: Vec<Obra> = obras
        .into_iter()
        .filter(|o| o.excluido_em.is_none() && !o.predio_id.as_ref().is_some_and(|p| na_lixeira.contains(p)))
        .collect();
    let mut lixeira = banco
        .ler_lixeira()
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    lixeira.itens.retain(|i| i.tipo == "obra");

    let (conta_google, google_pasta_raiz_id) = banco
        .ler_sincronia_google()
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;

    let conectado = conta_google.as_deref().is_some_and(|e| !e.is_empty());
    let perfil = if conectado { crate::google::ler_perfil_google(estado) } else { Default::default() };
    Ok(BootstrapApp {
        google_nome: Some(perfil.nome).filter(|n| !n.is_empty()),
        google_foto: perfil.foto,
        google_reconectar: crate::google::precisa_reconectar(conectado),
        versao: VERSAO_APP.to_string(),
        beta: APP_BETA,
        sistema_operacional: std::env::consts::OS.to_string(),
        arquitetura: std::env::consts::ARCH.to_string(),
        eh_portatil: estado.eh_portatil,
        dir_dados: estado.dir_dados.to_string_lossy().to_string(),
        conta_google_conectada: conta_google,
        google_configurado: crate::google::google_esta_configurado(),
        google_pasta_raiz_id,
        config,
        obras: ativas,
        total_lixeira: lixeira.itens.len(),
        uso_categorias: indice.uso_categorias,
    })
}

fn aplicar_coordenada_se_informada(
    banco: &obra_core::database::BancoLocal,
    obra: &mut Obra,
    entrada: &str,
    agora: &str,
) -> Option<String> {
    let limpo = entrada.trim();
    if limpo.is_empty() {
        return None;
    }
    let resp = interpretar_coordenadas_com_banco(banco, &obra.id, limpo);
    if let (Some(lat), Some(lng), Some(link)) = (resp.lat, resp.lng, resp.link_canonico) {
        let criado_em = obra
            .localizacao
            .prevista
            .as_ref()
            .map(|p| p.criado_em.clone())
            .unwrap_or_else(|| agora.to_string());
        obra.localizacao.prevista = Some(CoordenadaPrevista {
            lat,
            lon: lng,
            fonte: "entrada_manual_pc".into(),
            link,
            criado_em,
            atualizado_em: agora.to_string(),
        });
        obra.localizacao.link_pendente_resolucao = None;
    } else if let Some(pendente) = resp.link_curto_pendente {
        obra.localizacao.link_pendente_resolucao = Some(pendente);
    }
    resp.aviso
}

fn coletar_outras_coordenadas(
    banco: &obra_core::database::BancoLocal,
    ignorar_obra_id: &str,
) -> Vec<ParCoordenadas> {
    let Ok(obras) = banco.listar_obras() else {
        return Vec::new();
    };
    obras
        .into_iter()
        .filter(|o| o.id != ignorar_obra_id && o.excluido_em.is_none())
        .filter_map(|o| {
            o.localizacao
                .capturada
                .map(|c| ParCoordenadas {
                    lat: c.lat,
                    lng: c.lon,
                })
                .or_else(|| {
                    o.localizacao.prevista.map(|p| ParCoordenadas {
                        lat: p.lat,
                        lng: p.lon,
                    })
                })
        })
        .collect()
}

pub fn interpretar_coordenadas_com_banco(
    banco: &obra_core::database::BancoLocal,
    ignorar_obra_id: &str,
    entrada: &str,
) -> RespostaCoordenada {
    match extrair_coordenadas(entrada) {
        Ok(ResultadoExtracao::Coordenadas { par, .. }) => {
            let outras = coletar_outras_coordenadas(banco, ignorar_obra_id);
            let val = validar_coordenadas(par.lat, par.lng, &outras);
            RespostaCoordenada {
                valida: val.valida,
                encontrada: true,
                lat: Some(par.lat),
                lng: Some(par.lng),
                link_canonico: Some(gerar_link_canonico(par.lat, par.lng)),
                link_curto_pendente: None,
                aviso: val.aviso,
            }
        }
        Ok(ResultadoExtracao::LinkCurtoPendente { url_curta }) => RespostaCoordenada {
            valida: true,
            encontrada: false,
            lat: None,
            lng: None,
            link_canonico: None,
            link_curto_pendente: Some(url_curta),
            aviso: Some("Link curto guardado para resolver quando houver conexão.".into()),
        },
        Err(e) => RespostaCoordenada {
            valida: false,
            encontrada: false,
            lat: None,
            lng: None,
            link_canonico: None,
            link_curto_pendente: None,
            aviso: Some(e.to_string()),
        },
    }
}

const MAX_NOME: usize = 200;
const MAX_TEXTO: usize = 4000;

/// Recusa textos absurdamente longos, que travam listas e nomes de pasta.
fn validar_tamanhos(nome: Option<&str>, textos: &[&String]) -> Result<(), ErroDesktop> {
    if nome.is_some_and(|n| n.trim().chars().count() > MAX_NOME) {
        return Err(ErroDesktop::Validacao(format!("O nome da obra pode ter até {MAX_NOME} letras.")));
    }
    if textos.iter().any(|t| t.chars().count() > MAX_TEXTO) {
        return Err(ErroDesktop::Validacao(format!("Cada campo pode ter até {MAX_TEXTO} letras.")));
    }
    Ok(())
}

const ESPESSURAS_CM: [&str; 6] = ["0.4", "0.6", "0.8", "1.2", "2", "3"];

fn validar_campos_obra(fo: Option<&str>, espessura: Option<&str>, frentes: Option<&str>) -> Result<(), ErroDesktop> {
    let erro = |m: &str| Err(ErroDesktop::Validacao(m.into()));
    if let Some(v) = fo.map(str::trim) {
        if !v.is_empty() && limpar_codigo_obra(v) != v {
            return erro("O código da obra aceita letras, algarismos, . - / _ e no máximo 12 caracteres.");
        }
    }
    if let Some(v) = espessura.map(str::trim) {
        if !v.is_empty() && !ESPESSURAS_CM.contains(&v) {
            return erro("Espessura fora da lista.");
        }
    }
    if let Some(v) = frentes.map(str::trim) {
        let valida = v.parse::<f64>().is_ok_and(|n| (2.5..=16.0).contains(&n) && (n * 2.0).fract() == 0.0);
        if !v.is_empty() && !valida {
            return erro("Frentes vão de 2.5 a 16 cm, de 0.5 em 0.5.");
        }
    }
    Ok(())
}

/// Nome do código da obra escolhido em Personalizar (padrão "FO"; vazio = só o número).
/// Lê a configuração antes de qualquer trava do banco.
pub fn rotulo_codigo_obra(estado: &EstadoApp) -> String {
    estado
        .garantir_config()
        .ok()
        .and_then(|c| c.rotulo_fo)
        .map(|r| r.valor)
        .unwrap_or_else(|| "FO".to_string())
}

pub fn criar_obra_impl(
    estado: &EstadoApp,
    input: NovaObraInput,
) -> Result<RespostaObra, ErroDesktop> {
    // O nome vem do FO, cliente e dono; o enviado só vale quando os três estão vazios.
    let rotulo = rotulo_codigo_obra(estado);
    let automatico = nome_automatico_com_rotulo(&input.fo, &input.cliente, &input.dono_da_obra, &rotulo);
    let nome = if automatico.is_empty() { input.nome.trim() } else { automatico.as_str() };
    if nome.is_empty() {
        return Err(ErroDesktop::Validacao("Informe o FO, o cliente ou o dono da obra.".into()));
    }
    validar_campos_obra(Some(&input.fo), Some(&input.espessura), Some(&input.frentes))?;
    gravar_nova_obra(estado, input)
}

/// Grava sem exigir os formatos do formulário: a planilha é guardada como está escrita.
pub(crate) fn gravar_nova_obra(
    estado: &EstadoApp,
    input: NovaObraInput,
) -> Result<RespostaObra, ErroDesktop> {
    let rotulo = rotulo_codigo_obra(estado);
    let automatico = nome_automatico_com_rotulo(&input.fo, &input.cliente, &input.dono_da_obra, &rotulo);
    let nome = if automatico.is_empty() { input.nome.trim() } else { automatico.as_str() };
    validar_tamanhos(Some(nome), &[&input.telefone_dono, &input.fo, &input.orc, &input.cliente, &input.dono_da_obra,
        &input.telefone, &input.contato, &input.material, &input.espessura, &input.frentes,
        &input.instalacao, &input.pormenores, &input.data_visita, &input.tecnico, &input.morada,
        &input.coordenada_ou_link])?;
    let agora = agora_utc_iso();
    let tipo = if input.eh_predio {
        TipoObra::Predio
    } else {
        TipoObra::Obra
    };
    let mut obra = criar_obra(nome, tipo, "pc", &estado.aparelho_id, &agora);

    let campos = [
        (&mut obra.dados.fo, input.fo),
        (&mut obra.dados.orc, input.orc),
        (&mut obra.dados.cliente, input.cliente),
        (&mut obra.dados.dono_da_obra, input.dono_da_obra),
        (&mut obra.dados.telefone, input.telefone),
        (&mut obra.dados.telefone_dono, input.telefone_dono),
        (&mut obra.dados.contato, input.contato),
        (&mut obra.dados.material, input.material),
        (&mut obra.dados.espessura, input.espessura),
        (&mut obra.dados.frentes, input.frentes),
        (&mut obra.dados.instalacao, input.instalacao),
        (&mut obra.dados.pormenores, input.pormenores),
        (&mut obra.dados.data_visita, input.data_visita),
        (&mut obra.dados.tecnico, input.tecnico),
        (&mut obra.dados.morada, input.morada),
    ];
    for (destino, val) in campos {
        let limpo = val.trim().to_string();
        if !limpo.is_empty() {
            destino.valor = limpo;
        }
    }

    let coord_src = if !input.coordenada_ou_link.trim().is_empty() {
        input.coordenada_ou_link.clone()
    } else {
        obra.dados.morada.valor.clone()
    };

    let aviso_coordenada = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let aviso = if !coord_src.trim().is_empty()
            && (!input.coordenada_ou_link.trim().is_empty()
                || coord_src.contains("coordenadas.arqueirover.de")
                || coord_src.contains("maps."))
        {
            aplicar_coordenada_se_informada(&banco, &mut obra, &coord_src, &agora)
        } else {
            None
        };
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        aviso
    };

    let _ = estado.reconstruir_indice_local()?;
    Ok(RespostaObra {
        obra,
        aviso_coordenada,
    })
}

pub fn atualizar_dados_obra_impl(
    estado: &EstadoApp,
    mut input: AtualizacaoObraInput,
) -> Result<RespostaObra, ErroDesktop> {
    let textos: Vec<&String> = [&input.telefone_dono, &input.fo, &input.orc, &input.cliente, &input.dono_da_obra,
        &input.telefone, &input.contato, &input.material, &input.espessura, &input.frentes,
        &input.instalacao, &input.pormenores, &input.data_visita, &input.tecnico, &input.morada,
        &input.coordenada_ou_link]
        .into_iter()
        .flatten()
        .collect();
    validar_tamanhos(input.nome.as_deref(), &textos)?;
    let rotulo = rotulo_codigo_obra(estado);
    let agora = agora_utc_iso();
    let mut aviso_coordenada = None;
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(&input.obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;

        // Apartamento: o que é igual ao prédio grava-se vazio, para continuar a acompanhá-lo.
        if let Some(predio) = crate::building::predio_de(&banco, &obra)? {
            let p = &predio.dados;
            for (campo, do_predio) in [
                (&mut input.fo, &p.fo), (&mut input.orc, &p.orc), (&mut input.cliente, &p.cliente),
                (&mut input.dono_da_obra, &p.dono_da_obra), (&mut input.telefone, &p.telefone),
                (&mut input.telefone_dono, &p.telefone_dono), (&mut input.contato, &p.contato),
                (&mut input.material, &p.material), (&mut input.espessura, &p.espessura),
                (&mut input.frentes, &p.frentes), (&mut input.instalacao, &p.instalacao),
                (&mut input.pormenores, &p.pormenores), (&mut input.data_visita, &p.data_visita),
                (&mut input.tecnico, &p.tecnico), (&mut input.morada, &p.morada),
            ] {
                if let Some(v) = campo {
                    *v = valor_proprio(v, &do_predio.valor);
                }
            }
        }
        if let Some(nome) = input.nome.as_mut().filter(|_| obra.predio_id.is_some()) {
            *nome = crate::building::validar_novo_nome(&banco, &obra, nome)?;
        }

        macro_rules! atualizar_se_mudou {
            ($campo:expr, $novo:expr) => {
                if let Some(val) = $novo {
                    let limpo = val.trim().to_string();
                    if $campo.valor != limpo {
                        $campo.atualizar(
                            limpo,
                            &estado.aparelho_id,
                            &agora,
                            MotivoHistorico::Edicao,
                        );
                    }
                }
            };
        }

        // Só o que mudou é validado: valores antigos continuam como estão.
        let mudou = |novo: &Option<String>, atual: &str| novo.clone().filter(|v| v.trim() != atual);
        validar_campos_obra(
            mudou(&input.fo, &obra.dados.fo.valor).as_deref(),
            mudou(&input.espessura, &obra.dados.espessura.valor).as_deref(),
            mudou(&input.frentes, &obra.dados.frentes.valor).as_deref(),
        )?;
        // O nome do apartamento é escolhido pela pessoa; só o das obras vem do FO, cliente e dono.
        let muda_nome = obra.predio_id.is_none() && (mudou(&input.fo, &obra.dados.fo.valor).is_some()
            || mudou(&input.cliente, &obra.dados.cliente.valor).is_some()
            || mudou(&input.dono_da_obra, &obra.dados.dono_da_obra.valor).is_some());
        atualizar_se_mudou!(obra.dados.nome, input.nome);
        atualizar_se_mudou!(obra.dados.fo, input.fo);
        atualizar_se_mudou!(obra.dados.orc, input.orc);
        atualizar_se_mudou!(obra.dados.cliente, input.cliente);
        atualizar_se_mudou!(obra.dados.dono_da_obra, input.dono_da_obra);
        atualizar_se_mudou!(obra.dados.telefone, input.telefone);
        atualizar_se_mudou!(obra.dados.telefone_dono, input.telefone_dono);
        atualizar_se_mudou!(obra.dados.contato, input.contato);
        atualizar_se_mudou!(obra.dados.material, input.material);
        atualizar_se_mudou!(obra.dados.espessura, input.espessura);
        atualizar_se_mudou!(obra.dados.frentes, input.frentes);
        atualizar_se_mudou!(obra.dados.instalacao, input.instalacao);
        atualizar_se_mudou!(obra.dados.pormenores, input.pormenores);
        atualizar_se_mudou!(obra.dados.data_visita, input.data_visita);
        atualizar_se_mudou!(obra.dados.tecnico, input.tecnico);
        atualizar_se_mudou!(obra.dados.morada, input.morada);

        if muda_nome {
            let d = &obra.dados;
            let automatico = nome_automatico_com_rotulo(&d.fo.valor, &d.cliente.valor, &d.dono_da_obra.valor, &rotulo);
            if !automatico.is_empty() {
                atualizar_se_mudou!(obra.dados.nome, Some(automatico));
            }
        }

        if let Some(coord) = input.coordenada_ou_link {
            aviso_coordenada = aplicar_coordenada_se_informada(&banco, &mut obra, &coord, &agora);
        }

        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(RespostaObra {
        obra,
        aviso_coordenada,
    })
}

pub fn concluir_obra_impl(
    estado: &EstadoApp,
    obra_id: &str,
    pendencias: Vec<String>,
) -> Result<Obra, ErroDesktop> {
    let agora = agora_utc_iso();
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        concluir_retificacao(&mut obra, pendencias, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

pub fn adicionar_nota_impl(
    estado: &EstadoApp,
    obra_id: &str,
    tipo: TipoNota,
    texto: String,
    como_acesso: bool,
) -> Result<Obra, ErroDesktop> {
    let limpo = texto.trim().to_string();
    if limpo.is_empty() {
        return Err(ErroDesktop::Validacao("O texto da nota não pode ficar vazio.".into()));
    }
    let agora = agora_utc_iso();
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;

        if como_acesso {
            adicionar_nota_acesso_como_ponteiro(
                &mut obra,
                tipo,
                limpo,
                &estado.aparelho_id,
                &agora,
            );
        } else {
            obra.notas.push(Nota {
                id: novo_id_v7(),
                tipo,
                origem: OrigemNota::Obra,
                texto: limpo,
                desenho: None,
                midia: None,
                drive_midia_file_id: None,
                ordem: 0,
                criada_em: agora.clone(),
                atualizado_em: agora.clone(),
                atualizado_por: estado.aparelho_id.clone(),
                versao: 1,
                sincronizada_versao: 0,
                historico: Vec::new(),
                excluido_em: None,
            });
            registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        }

        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

pub fn editar_nota_impl(
    estado: &EstadoApp,
    obra_id: &str,
    nota_id: &str,
    novo_texto: String,
) -> Result<Obra, ErroDesktop> {
    let limpo = novo_texto.trim().to_string();
    if limpo.is_empty() {
        return Err(ErroDesktop::Validacao("O texto da nota não pode ficar vazio.".into()));
    }
    let agora = agora_utc_iso();
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        let nota = obra
            .notas
            .iter_mut()
            .find(|n| n.id == nota_id && n.excluido_em.is_none())
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Nota não encontrada.".into()))?;
        editar_nota_com_historico(
            nota,
            limpo,
            &estado.aparelho_id,
            &agora,
            MotivoHistorico::Edicao,
        );
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    Ok(obra)
}

pub fn excluir_nota_impl(
    estado: &EstadoApp,
    obra_id: &str,
    nota_id: &str,
) -> Result<Obra, ErroDesktop> {
    let agora = agora_utc_iso();
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        let pos = obra
            .notas
            .iter()
            .position(|n| n.id == nota_id && n.excluido_em.is_none())
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Nota não encontrada.".into()))?;
        // Marcada, não retirada: assim a exclusão chega aos outros aparelhos em vez de voltar deles.
        let nota = &mut obra.notas[pos];
        nota.excluido_em = Some(agora.clone());
        nota.atualizado_em = agora.clone();
        nota.atualizado_por = estado.aparelho_id.clone();
        nota.versao += 1;
        let removida = nota.clone();
        obra.acesso_nota_ids.retain(|id| id != nota_id);
        let dir_obra = estado.dir_midia.join(obra_id);
        if let Some(desenho) = removida.desenho {
            let arq = dir_obra.join("desenhos").join(desenho.png);
            if arq.exists() {
                let _ = std::fs::remove_file(arq);
            }
        }
        if let Some(midia) = removida.midia {
            let arq = dir_obra.join("notas").join(midia.arquivo);
            if arq.exists() {
                let _ = std::fs::remove_file(arq);
            }
        }
        if removida.drive_midia_file_id.is_some() {
            banco
                .enfileirar_exclusao_drive(removida.drive_midia_file_id.as_deref(), None, &agora)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        }
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

pub fn salvar_equipamento_impl(
    estado: &EstadoApp,
    input: EquipamentoInput,
) -> Result<Obra, ErroDesktop> {
    let agora = agora_utc_iso();
    let origem = if input.origem_fornecido {
        OrigemEquipamento::Fornecido
    } else {
        OrigemEquipamento::Cliente
    };
    let medida_norm = normalizar_medida_cm(&input.medida_corte);
    let eh_tomada = input.categoria == ID_TOMADA;

    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(&input.obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;

        if let Some(eq_id) = input.equipamento_id.filter(|s| !s.is_empty()) {
            let eq = obra
                .equipamentos
                .iter_mut()
                .find(|e| e.id == eq_id && e.excluido_em.is_none())
                .ok_or_else(|| ErroDesktop::NaoEncontrado("Equipamento não encontrado.".into()))?;
            if let Some(nid) = input.nota_id {
                eq.nota_id = Some(nid).filter(|s| !s.is_empty());
            }
            let mut novo = EquipamentoSnapshot {
                categoria: input.categoria,
                rotulo: input.rotulo,
                marca: input.marca,
                modelo: input.modelo,
                referencia: input.referencia,
                instalacao: input.instalacao,
                origem,
                medida_corte: medida_norm,
                observacao: input.observacao,
            };
            if let Some(aberto) = input.versao_aberta.filter(|v| *v != eq.versao) {
                if let Some(base) = eq.historico.iter().find(|h| h.versao == aberto) {
                    novo = obra_core::sync::juntar_equipamento(&base.valor, &novo, &obra_core::sync::retrato(eq));
                }
            }
            atualizar_equipamento_com_historico(
                eq,
                novo,
                &estado.aparelho_id,
                &agora,
                MotivoHistorico::Edicao,
            );
        } else {
            obra.equipamentos.push(Equipamento {
                id: novo_id_v7(),
                categoria: input.categoria,
                rotulo: input.rotulo,
                marca: input.marca,
                modelo: input.modelo,
                referencia: input.referencia,
                instalacao: input.instalacao,
                origem,
                medida_corte: medida_norm,
                observacao: input.observacao,
                fotos: Vec::new(),
                nota_id: input.nota_id.filter(|s| !s.is_empty()),
                vinculo_de: None,
                substitui_id: None,
                criado_em: agora.clone(),
                atualizado_em: agora.clone(),
                atualizado_por: estado.aparelho_id.clone(),
                versao: 1,
                sincronizada_versao: 0,
                historico: Vec::new(),
                excluido_em: None,
            });
        }
        // Adicionar tomada de bancada nos equipamentos ativa automaticamente o item no checklist.
        if eh_tomada {
            let atual = obra.itens.respostas.get(ID_TOMADA).cloned().unwrap_or_default();
            if atual.tem != Some(true) {
                let mut novo = atual;
                novo.tem = Some(true);
                obra.itens.responder(ID_TOMADA, novo).map_err(ErroDesktop::Validacao)?;
            }
        }

        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    if eh_tomada {
        let mut cfg = estado.garantir_config()?;
        let precisa = !cfg
            .categorias_equipamento
            .valor
            .iter()
            .any(|c| c.id == ID_TOMADA && c.excluido_em.is_none());
        if precisa {
            if let Some(existente) = cfg
                .categorias_equipamento
                .valor
                .iter_mut()
                .find(|c| c.id == ID_TOMADA)
            {
                existente.excluido_em = None;
                existente.atualizado_em = agora.clone();
                existente.atualizado_por = estado.aparelho_id.clone();
                existente.versao += 1;
            } else if let Some(padrao) = categorias_iniciais(&estado.aparelho_id, &agora)
                .into_iter()
                .find(|c| c.id == ID_TOMADA)
            {
                cfg.categorias_equipamento.valor.push(padrao);
            }
            cfg.categorias_equipamento.atualizado_em = agora.clone();
            cfg.categorias_equipamento.atualizado_por = estado.aparelho_id.clone();
            cfg.categorias_equipamento.versao += 1;
            let banco = estado
                .banco
                .lock()
                .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
            banco
                .salvar_config(&cfg, &agora)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        }
    }
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

/// Lê a lista de itens do checklist (a de fábrica, se nunca foi alterada).
fn lista_checklist(cfg: &ConfigSincronizada) -> Vec<ItemChecklist> {
    cfg.itens_checklist.as_ref().map_or_else(itens_de_fabrica, |c| atualizar_lista(c.valor.clone()))
}

/// Aplica uma mudança na lista de itens e grava a configuração.
fn mudar_checklist(
    estado: &EstadoApp,
    mudanca: impl FnOnce(&mut Vec<ItemChecklist>, &str) -> Result<(), String>,
) -> Result<Vec<ItemChecklist>, ErroDesktop> {
    let mut cfg = estado.garantir_config()?;
    let agora = agora_utc_iso();
    let mut lista = lista_checklist(&cfg);
    mudanca(&mut lista, &agora).map_err(ErroDesktop::Validacao)?;
    cfg.itens_checklist = Some(obra_core::model::ChaveConfig {
        valor: lista.clone(),
        atualizado_em: agora,
        atualizado_por: estado.aparelho_id.clone(),
        versao: cfg.itens_checklist.as_ref().map_or(1, |c| c.versao + 1),
    });
    salvar_config_impl(estado, cfg)?;
    Ok(lista)
}

pub fn adicionar_item_checklist_impl(
    estado: &EstadoApp,
    rotulo: &str,
    grupo: &str,
    tipo: &str,
) -> Result<Vec<ItemChecklist>, ErroDesktop> {
    mudar_checklist(estado, |l, _| adicionar_item(l, novo_id_v7(), rotulo, grupo, tipo))
}

pub fn editar_item_checklist_impl(
    estado: &EstadoApp,
    id: &str,
    rotulo: &str,
    grupo: &str,
) -> Result<Vec<ItemChecklist>, ErroDesktop> {
    mudar_checklist(estado, |l, _| editar_item(l, id, rotulo, grupo))
}

pub fn excluir_item_checklist_impl(estado: &EstadoApp, id: &str) -> Result<Vec<ItemChecklist>, ErroDesktop> {
    mudar_checklist(estado, |l, agora| excluir_item(l, id, agora))
}

pub fn restaurar_itens_checklist_impl(estado: &EstadoApp) -> Result<Vec<ItemChecklist>, ErroDesktop> {
    mudar_checklist(estado, |l, _| {
        restaurar_fabrica(l);
        Ok(())
    })
}

/// Grava a resposta de um item. Marcar a tomada de bancada também a coloca nos equipamentos;
/// desmarcar não apaga o equipamento (nada se apaga sem pedido).
pub fn responder_item_obra_impl(
    estado: &EstadoApp,
    obra_id: &str,
    item_id: &str,
    mut resposta: Resposta,
) -> Result<Obra, ErroDesktop> {
    if !lista_checklist(&estado.garantir_config()?).iter().any(|i| i.id == item_id) {
        return Err(ErroDesktop::NaoEncontrado("Item do checklist não encontrado.".into()));
    }
    let agora = agora_utc_iso();
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        // Apartamento que responde o mesmo que o prédio volta a segui-lo.
        if crate::building::predio_de(&banco, &obra)?.is_some_and(|p| p.itens.respostas.get(item_id) == Some(&resposta)) {
            resposta = Resposta::default();
        }
        obra.itens.responder(item_id, resposta).map_err(ErroDesktop::Validacao)?;
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

/// Anexa fotos a um equipamento (por exemplo, a tomada de bancada).
pub fn enviar_fotos_equipamento_impl(
    estado: &EstadoApp,
    obra_id: &str,
    equipamento_id: &str,
    caminhos: Vec<String>,
) -> Result<RespostaUploadArquivos, ErroDesktop> {
    let existe = |o: &Obra| o.equipamentos.iter().any(|e| e.id == equipamento_id && e.excluido_em.is_none());
    let ler = || -> Result<Obra, ErroDesktop> {
        estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))
    };
    let antes = ler()?;
    if !existe(&antes) {
        return Err(ErroDesktop::NaoEncontrado("Equipamento não encontrado.".into()));
    }
    // Só imagens: documentos e vídeos não são "foto do equipamento".
    let (imagens, outros): (Vec<String>, Vec<String>) = caminhos.into_iter().partition(|c| {
        let c = c.to_ascii_lowercase();
        [".jpg", ".jpeg", ".png"].iter().any(|e| c.ends_with(e))
    });
    let mut resp = enviar_arquivos_obra_impl(estado, obra_id, ContextoFoto::Equipamento, imagens, false)?;
    resp.avisos.extend(outros.iter().map(|c| format!("Não é uma foto e ficou de fora: {c}")));
    let novas: Vec<String> = resp
        .obra
        .fotos
        .iter()
        .filter(|f| !antes.fotos.iter().any(|a| a.id == f.id))
        .map(|f| f.id.clone())
        .collect();
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    if let Some(eq) = resp.obra.equipamentos.iter_mut().find(|e| e.id == equipamento_id) {
        eq.fotos.extend(novas);
    }
    resp.obra.so_planilha = false;
    banco
        .salvar_obra(&resp.obra, None)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(resp)
}

pub fn excluir_equipamento_impl(
    estado: &EstadoApp,
    obra_id: &str,
    equipamento_id: &str,
) -> Result<Obra, ErroDesktop> {
    let agora = agora_utc_iso();
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        // Marcado, não retirado: assim a exclusão chega aos outros aparelhos em vez de voltar deles.
        let eq = obra
            .equipamentos
            .iter_mut()
            .find(|e| e.id == equipamento_id && e.excluido_em.is_none())
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Equipamento não encontrado.".into()))?;
        excluir_equipamento(eq, &estado.aparelho_id, &agora);
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

pub fn adicionar_categoria_impl(
    estado: &EstadoApp,
    rotulo: &str,
    grupo: &str,
) -> Result<Vec<CategoriaEquipamento>, ErroDesktop> {
    if rotulo.trim().is_empty() {
        return Err(ErroDesktop::Validacao("O nome da categoria é obrigatório.".into()));
    }
    let mut cfg = estado.garantir_config()?;
    let agora = agora_utc_iso();
    let _ = adicionar_categoria(
        &mut cfg.categorias_equipamento.valor,
        rotulo,
        if grupo.trim().is_empty() { "Outros" } else { grupo },
        &estado.aparelho_id,
        &agora,
    );
    cfg.categorias_equipamento.atualizado_em = agora.clone();
    cfg.categorias_equipamento.atualizado_por = estado.aparelho_id.clone();
    cfg.categorias_equipamento.versao += 1;

    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    banco
        .salvar_config(&cfg, &agora)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(cfg.categorias_equipamento.valor)
}

pub fn editar_categoria_impl(
    estado: &EstadoApp,
    id: &str,
    novo_rotulo: &str,
    novo_grupo: &str,
) -> Result<Vec<CategoriaEquipamento>, ErroDesktop> {
    if novo_rotulo.trim().is_empty() {
        return Err(ErroDesktop::Validacao("O nome da categoria é obrigatório.".into()));
    }
    let mut cfg = estado.garantir_config()?;
    let agora = agora_utc_iso();
    editar_categoria(
        &mut cfg.categorias_equipamento.valor,
        id,
        novo_rotulo,
        if novo_grupo.trim().is_empty() { "Outros" } else { novo_grupo },
        &estado.aparelho_id,
        &agora,
    )
    .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
    cfg.categorias_equipamento.atualizado_em = agora.clone();
    cfg.categorias_equipamento.atualizado_por = estado.aparelho_id.clone();
    cfg.categorias_equipamento.versao += 1;

    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    banco
        .salvar_config(&cfg, &agora)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(cfg.categorias_equipamento.valor)
}

pub fn excluir_categoria_impl(
    estado: &EstadoApp,
    id: &str,
) -> Result<Vec<CategoriaEquipamento>, ErroDesktop> {
    let mut cfg = estado.garantir_config()?;
    let agora = agora_utc_iso();
    excluir_categoria(
        &mut cfg.categorias_equipamento.valor,
        id,
        &estado.aparelho_id,
        &agora,
    )
    .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
    cfg.categorias_equipamento.atualizado_em = agora.clone();
    cfg.categorias_equipamento.atualizado_por = estado.aparelho_id.clone();
    cfg.categorias_equipamento.versao += 1;

    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    banco
        .salvar_config(&cfg, &agora)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(cfg.categorias_equipamento.valor)
}

pub fn restaurar_categorias_padrao_impl(
    estado: &EstadoApp,
) -> Result<Vec<CategoriaEquipamento>, ErroDesktop> {
    let mut cfg = estado.garantir_config()?;
    let agora = agora_utc_iso();
    let iniciais = categorias_iniciais(&estado.aparelho_id, &agora);

    for padrao in iniciais {
        if let Some(ex) = cfg
            .categorias_equipamento
            .valor
            .iter_mut()
            .find(|c| c.id == padrao.id)
        {
            ex.excluido_em = None;
            ex.atualizado_em = agora.clone();
            ex.atualizado_por = estado.aparelho_id.clone();
            ex.versao += 1;
        } else {
            cfg.categorias_equipamento.valor.push(padrao);
        }
    }
    cfg.categorias_equipamento.atualizado_em = agora.clone();
    cfg.categorias_equipamento.atualizado_por = estado.aparelho_id.clone();
    cfg.categorias_equipamento.versao += 1;

    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    banco
        .salvar_config(&cfg, &agora)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(cfg.categorias_equipamento.valor)
}

pub fn enviar_arquivos_obra_impl(
    estado: &EstadoApp,
    obra_id: &str,
    contexto: ContextoFoto,
    caminhos: Vec<String>,
    mutar_audio_video: bool,
) -> Result<RespostaUploadArquivos, ErroDesktop> {
    let dir_obra = estado.dir_midia.join(obra_id);
    let dir_thumbs = dir_obra.join("_thumbnails");
    let dir_anexos = dir_obra.join("anexos");
    std::fs::create_dir_all(&dir_thumbs).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    std::fs::create_dir_all(&dir_anexos).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;

    let mut avisos = Vec::new();
    let mut adicionados = 0usize;

    let obra_atualizada = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;

        for caminho_str in caminhos {
            let src = Path::new(&caminho_str);
            if !src.is_file() {
                avisos.push(format!("Arquivo não encontrado: {caminho_str}"));
                continue;
            }
            let ext = src
                .extension()
                .and_then(|e| e.to_str())
                .unwrap_or("")
                .to_ascii_lowercase();
            let agora = agora_utc_iso();

            if matches!(ext.as_str(), "jpg" | "jpeg" | "png") {
                let ativas_ctx = obra
                    .fotos
                    .iter()
                    .filter(|f| f.excluido_em.is_none() && f.contexto == contexto)
                    .count();
                if let Err(e) = validar_adicao_foto(ativas_ctx, contexto) {
                    avisos.push(e.to_string());
                    continue;
                }

                let bytes =
                    std::fs::read(src).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                // Só entra como foto o que realmente abre como imagem.
                if gerar_miniatura_512(&bytes).is_err() {
                    avisos.push(format!("Não é uma imagem válida e ficou de fora: {caminho_str}"));
                    continue;
                }
                let id = novo_id_v7();

                if ext == "png" {
                    let nome_arq = format!("foto_{id}.png");
                    let dst = dir_obra.join(&nome_arq);
                    std::fs::write(&dst, &bytes).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                    if let Ok((thumb, _, _)) = gerar_miniatura_com_lado(&bytes, 320) {
                        let _ = std::fs::write(dir_thumbs.join(format!("{id}.jpg")), &thumb);
                    }
                    obra.fotos.push(Foto {
                        id,
                        contexto,
                        arquivo: nome_arq,
                        file_id: None,
                        sha256: sha256_hex(&bytes),
                        md5: md5_hex(&bytes),
                        bytes: bytes.len() as u64,
                        formato: "png".into(),
                        jpeg_original_bytes: None,
                        capturada_em: agora.clone(),
                        atualizado_em: agora.clone(),
                        aparelho: estado.aparelho_id.clone(),
                        estado_envio: "SO_NO_APARELHO".into(),
                        excluido_em: None,
                    });
                } else {
                    if let Ok((thumb, _, _)) = gerar_miniatura_com_lado(&bytes, 320) {
                        let _ = std::fs::write(dir_thumbs.join(format!("{id}.jpg")), &thumb);
                    }
                    match preparar_imagem_segura(&bytes) {
                        ResultadoPreparoImagem::JpegXlVerificado {
                            jxl_bytes,
                            sha256_jxl,
                            bytes_original,
                            bytes_jxl,
                            ..
                        } => {
                            let nome_arq = format!("foto_{id}.jxl");
                            std::fs::write(dir_obra.join(&nome_arq), &jxl_bytes)
                                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                            obra.fotos.push(Foto {
                                id,
                                contexto,
                                arquivo: nome_arq,
                                file_id: None,
                                sha256: sha256_jxl,
                                md5: md5_hex(&jxl_bytes),
                                bytes: bytes_jxl as u64,
                                formato: "jxl".into(),
                                jpeg_original_bytes: Some(bytes_original as u64),
                                capturada_em: agora.clone(),
                                atualizado_em: agora.clone(),
                                aparelho: estado.aparelho_id.clone(),
                                estado_envio: "SO_NO_APARELHO".into(),
                                excluido_em: None,
                            });
                        }
                        ResultadoPreparoImagem::FallbackJpegOriginal {
                            jpeg_bytes,
                            sha256_jpeg,
                            motivo_fallback,
                            ..
                        } => {
                            avisos.push(format!("Fallback JPEG usado: {motivo_fallback}"));
                            let nome_arq = format!("foto_{id}.jpg");
                            std::fs::write(dir_obra.join(&nome_arq), &jpeg_bytes)
                                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                            obra.fotos.push(Foto {
                                id,
                                contexto,
                                arquivo: nome_arq,
                                file_id: None,
                                sha256: sha256_jpeg,
                                md5: md5_hex(&jpeg_bytes),
                                bytes: jpeg_bytes.len() as u64,
                                formato: "jpg".into(),
                                jpeg_original_bytes: Some(jpeg_bytes.len() as u64),
                                capturada_em: agora.clone(),
                                atualizado_em: agora.clone(),
                                aparelho: estado.aparelho_id.clone(),
                                estado_envio: "SO_NO_APARELHO".into(),
                                excluido_em: None,
                            });
                        }
                    }
                }
                adicionados += 1;
            } else if matches!(ext.as_str(), "mp4" | "mov" | "mkv" | "webm") {
                let id = novo_id_v7();
                let nome_arq = format!("acesso_{id}.mp4");
                let dst = dir_obra.join(&nome_arq);
                let (comprimido, msg) = comprimir_video_se_possivel(src, &dst, mutar_audio_video)?;
                if let Some(av) = msg {
                    avisos.push(av);
                }
                let final_bytes =
                    std::fs::read(&dst).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                obra.videos_acesso.push(VideoAcesso {
                    id,
                    arquivo: nome_arq,
                    file_id: None,
                    sha256: sha256_hex(&final_bytes),
                    md5: md5_hex(&final_bytes),
                    bytes: final_bytes.len() as u64,
                    duracao_ms: 0,
                    comprimido,
                    audio_mutado: mutar_audio_video,
                    criado_em: agora.clone(),
                    atualizado_em: agora.clone(),
                    aparelho: estado.aparelho_id.clone(),
                    estado_envio: "SO_NO_APARELHO".into(),
                    excluido_em: None,
                });
                adicionados += 1;
            } else {
                let id = novo_id_v7();
                let nome_orig = src
                    .file_name()
                    .and_then(|n| n.to_str())
                    .unwrap_or("anexo.bin")
                    .to_string();
                let nome_seguro = nome_orig.replace(['/', '\\', ':', '*', '?', '"', '<', '>', '|'], "_");
                let nome_arq = format!("{id}_{nome_seguro}");
                let dst = dir_anexos.join(&nome_arq);
                let bytes =
                    std::fs::read(src).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                std::fs::write(&dst, &bytes).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                obra.anexos.push(Anexo {
                    id,
                    arquivo: nome_arq,
                    nome_original: nome_orig,
                    file_id: None,
                    sha256: sha256_hex(&bytes),
                    bytes: bytes.len() as u64,
                    criado_em: agora.clone(),
                    atualizado_em: agora.clone(),
                    excluido_em: None,
                    tipo: None,
                    equipamento_id: None,
                });
                adicionados += 1;
            }
        }

        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora_utc_iso());
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };

    let _ = estado.reconstruir_indice_local()?;
    Ok(RespostaUploadArquivos {
        obra: obra_atualizada,
        avisos,
        arquivos_adicionados: adicionados,
    })
}

fn comprimir_video_se_possivel(
    src: &Path,
    dst: &Path,
    mutar_audio: bool,
) -> Result<(bool, Option<String>), ErroDesktop> {
    let mut cmd = std::process::Command::new("ffmpeg");
    cmd.arg("-y").arg("-i").arg(src);
    cmd.args(["-c:v", "libx264", "-preset", "fast", "-crf", "28"]);
    cmd.args(["-vf", "scale='min(1280,iw)':-2"]);
    if mutar_audio {
        cmd.arg("-an");
    } else {
        cmd.args(["-c:a", "aac", "-b:a", "96k"]);
    }
    cmd.arg(dst);

    match cmd.output() {
        Ok(out) if out.status.success() && dst.exists() => Ok((true, None)),
        _ => {
            std::fs::copy(src, dst).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            let aviso = if mutar_audio {
                "FFmpeg não encontrado neste PC; vídeo anexado sem compressão nem remoção de áudio."
            } else {
                "FFmpeg não encontrado neste PC; vídeo anexado em cópia original."
            };
            Ok((false, Some(aviso.into())))
        }
    }
}

/// Miniatura de um anexo PDF. O caminho vem sempre do banco, nunca da tela.
pub fn ler_miniatura_anexo_impl(estado: &EstadoApp, obra_id: &str, anexo_id: &str) -> Result<String, ErroDesktop> {
    ler_pagina_anexo_impl(estado, obra_id, anexo_id, 320)
}

/// Primeira página do PDF na largura pedida (miniatura ou visor), limitada a 160–1600 px.
pub fn ler_pagina_anexo_impl(estado: &EstadoApp, obra_id: &str, anexo_id: &str, largura: u32) -> Result<String, ErroDesktop> {
    let arquivo = {
        let banco = estado.banco.lock().map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        obra.anexos
            .iter()
            .find(|a| a.id == anexo_id)
            .map(|a| a.arquivo.clone())
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Anexo não encontrado.".into()))?
    };
    if Path::new(&arquivo).file_name().and_then(|n| n.to_str()) != Some(arquivo.as_str())
        || !arquivo.to_ascii_lowercase().ends_with(".pdf")
    {
        return Err(ErroDesktop::Validacao("Este anexo não é um PDF.".into()));
    }
    let origem = estado.dir_midia.join(obra_id).join("anexos").join(&arquivo);
    let png = crate::pdf::primeira_pagina_png(&origem, largura.clamp(160, 1600)).map_err(ErroDesktop::Validacao)?;
    Ok(format!("data:image/png;base64,{}", BASE64.encode(png)))
}

#[tauri::command]
pub async fn ler_pagina_anexo_cmd(app: tauri::AppHandle, obra_id: String, anexo_id: String, largura: u32) -> Result<String, String> {
    tokio::task::spawn_blocking(move || {
        ler_pagina_anexo_impl(&tauri::Manager::state::<EstadoApp>(&app), &obra_id, &anexo_id, largura).map_err(err_str)
    })
    .await
    .map_err(|e| e.to_string())?
}

// Assíncrono: desenhar a página não pode ocupar a linha da janela.
#[tauri::command]
pub async fn ler_miniatura_anexo_cmd(app: tauri::AppHandle, obra_id: String, anexo_id: String) -> Result<String, String> {
    tokio::task::spawn_blocking(move || {
        ler_miniatura_anexo_impl(&tauri::Manager::state::<EstadoApp>(&app), &obra_id, &anexo_id).map_err(err_str)
    })
    .await
    .map_err(|e| e.to_string())?
}

pub fn ler_foto_data_url_impl(
    estado: &EstadoApp,
    obra_id: &str,
    foto_id: &str,
    miniatura: bool,
) -> Result<String, ErroDesktop> {
    let foto = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        obra.fotos
            .iter()
            .find(|f| f.id == foto_id)
            .cloned()
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Foto não encontrada.".into()))?
    };

    let dir_obra = estado.dir_midia.join(obra_id);
    let dir_thumbs = dir_obra.join("_thumbnails");
    if miniatura {
        let thumb_atual = dir_thumbs.join(format!("{foto_id}.jpg"));
        let thumb_legado = dir_obra.join("thumbs").join(format!("{foto_id}.jpg"));
        for candidato in [&thumb_atual, &thumb_legado] {
            if candidato.exists() {
                let bytes =
                    std::fs::read(candidato).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                return Ok(format!("data:image/jpeg;base64,{}", BASE64.encode(bytes)));
            }
        }
    }

    let orig = dir_obra.join(&foto.arquivo);
    let dados = std::fs::read(&orig).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let jpeg_ou_png = if foto.formato == "jxl" {
        jxl_para_jpeg_original(&dados).map_err(|e| ErroDesktop::Midia(e.to_string()))?
    } else {
        dados
    };

    if miniatura {
        // Gera miniatura leve sob demanda na pasta `_thumbnails` para evitar carregar imagens inteiras na grade.
        let (thumb, _, _) =
            gerar_miniatura_com_lado(&jpeg_ou_png, 320).map_err(|e| ErroDesktop::Midia(e.to_string()))?;
        if std::fs::create_dir_all(&dir_thumbs).is_ok() {
            let _ = std::fs::write(dir_thumbs.join(format!("{foto_id}.jpg")), &thumb);
        }
        return Ok(format!("data:image/jpeg;base64,{}", BASE64.encode(thumb)));
    }

    if foto.formato == "png" {
        return Ok(format!("data:image/png;base64,{}", BASE64.encode(jpeg_ou_png)));
    }
    Ok(format!("data:image/jpeg;base64,{}", BASE64.encode(jpeg_ou_png)))
}

pub fn exportar_fotos_selecionadas_impl(
    estado: &EstadoApp,
    obra_id: &str,
    foto_ids: &[String],
    destino: &Path,
    em_zip: bool,
) -> Result<usize, ErroDesktop> {
    let obras = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        // A galeria do prédio mostra também as fotos dos apartamentos; sem escolha, só as da própria obra.
        let apartamentos = if foto_ids.is_empty() { Vec::new() } else { crate::building::apartamentos_de(&banco, obra_id)? };
        std::iter::once(obra).chain(apartamentos.into_iter().filter(|a| a.excluido_em.is_none())).collect::<Vec<_>>()
    };

    let selecionadas: Vec<(PathBuf, &Foto)> = obras
        .iter()
        .flat_map(|o| o.fotos.iter().map(move |f| (o, f)))
        .filter(|(_, f)| f.excluido_em.is_none() && (foto_ids.is_empty() || foto_ids.contains(&f.id)))
        .map(|(o, f)| (estado.dir_midia.join(&o.id).join(&f.arquivo), f))
        .collect();
    // PDFs entram na seleção da galeria como "pdf:<id do anexo>" e saem com o nome original.
    let pdfs: Vec<(String, PathBuf)> = obras
        .iter()
        .flat_map(|o| o.anexos.iter().map(move |a| (o, a)))
        .filter(|(_, a)| a.excluido_em.is_none() && foto_ids.contains(&format!("pdf:{}", a.id)))
        .map(|(o, a)| {
            let (caminho, _) = resolver_arquivo_original_temp(estado, &o.id, "attachment", &a.id)?;
            let nome = nome_amigavel_anexo(estado, &o.id, &a.id).unwrap_or_else(|| a.arquivo.clone());
            Ok((nome, caminho))
        })
        .collect::<Result<_, ErroDesktop>>()?;
    if selecionadas.is_empty() && pdfs.is_empty() {
        return Err(ErroDesktop::Validacao("Nenhuma foto selecionada para exportar.".into()));
    }

    let nomes: HashMap<String, String> = obras.iter().flat_map(nomes_das_fotos).collect();
    // Dois PDFs com o mesmo nome não se sobrescrevem: o segundo ganha " (2)".
    let mut usados = std::collections::HashSet::new();
    let mut nome_livre = |nome: &str, existe: &dyn Fn(&str) -> bool| {
        let (base, ext) = nome.rsplit_once('.').map_or((nome.to_string(), String::new()), |(b, e)| (b.to_string(), format!(".{e}")));
        let mut candidato = nome.to_string();
        let mut n = 2;
        while usados.contains(&candidato.to_lowercase()) || existe(&candidato) {
            candidato = format!("{base} ({n}){ext}");
            n += 1;
        }
        usados.insert(candidato.to_lowercase());
        candidato
    };
    let mut exportadas = 0usize;

    if em_zip {
        if let Some(pai) = destino.parent() {
            std::fs::create_dir_all(pai).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
        }
        let arq = File::create(destino).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
        let mut zip = zip::ZipWriter::new(arq);
        let opcoes = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

        for (caminho, foto) in selecionadas {
            let dados = std::fs::read(&caminho)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            let (nome_saida, bytes_saida) = reconstruir_saida_foto(foto, dados, &nomes)?;
            zip.start_file(&nome_saida, opcoes)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            zip.write_all(&bytes_saida)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            exportadas += 1;
        }
        for (nome, caminho) in &pdfs {
            let dados = std::fs::read(caminho).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            zip.start_file(nome_livre(nome, &|_| false), opcoes)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            zip.write_all(&dados).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            exportadas += 1;
        }
        zip.finish().map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    } else {
        std::fs::create_dir_all(destino).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
        for (caminho, foto) in selecionadas {
            let dados = std::fs::read(&caminho)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            let (nome_saida, bytes_saida) = reconstruir_saida_foto(foto, dados, &nomes)?;
            std::fs::write(destino.join(&nome_saida), &bytes_saida)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            exportadas += 1;
        }
        for (nome, caminho) in &pdfs {
            let livre = nome_livre(nome, &|c| destino.join(c).exists());
            std::fs::copy(caminho, destino.join(livre)).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            exportadas += 1;
        }
    }

    Ok(exportadas)
}

/// Bytes do JPEG original (ou o PNG) e o nome "obra_data_hora" com que sai do app.
pub(crate) fn reconstruir_saida_foto(
    foto: &Foto,
    dados: Vec<u8>,
    nomes: &HashMap<String, String>,
) -> Result<(String, Vec<u8>), ErroDesktop> {
    let (extensao, bytes) = match foto.formato.as_str() {
        "jxl" => (
            "jpg",
            jxl_para_jpeg_original(&dados).map_err(|e| ErroDesktop::Midia(e.to_string()))?,
        ),
        "png" => ("png", dados),
        _ => ("jpg", dados),
    };
    let base = nomes.get(&foto.id).cloned().unwrap_or_else(|| foto.id.clone());
    Ok((format!("{base}.{extensao}"), bytes))
}

pub fn listar_lixeira_impl(estado: &EstadoApp) -> Result<IndiceLixeira, ErroDesktop> {
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let mut lixeira = banco
        .ler_lixeira()
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    let antes = lixeira.itens.len();
    lixeira.itens.retain(|i| i.tipo == "obra");
    if lixeira.itens.len() != antes {
        lixeira.atualizado_em = agora_utc_iso();
        let _ = banco.salvar_lixeira(&lixeira);
    }
    Ok(lixeira)
}

/// Fotos são excluídas diretamente sem passar pela Lixeira (somente obras inteiras vão para Lixeira/Arquivo).
pub fn mover_foto_lixeira_impl(
    estado: &EstadoApp,
    obra_id: &str,
    foto_id: &str,
) -> Result<(Obra, IndiceLixeira), ErroDesktop> {
    let agora = agora_utc_iso();
    let res = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        let pos = obra
            .fotos
            .iter()
            .position(|f| f.id == foto_id && f.excluido_em.is_none())
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Foto não encontrada.".into()))?;
        // Marcada, não retirada: assim a exclusão chega aos outros aparelhos em vez de voltar deles.
        obra.fotos[pos].excluido_em = Some(agora.clone());
        obra.fotos[pos].atualizado_em = agora.clone();
        let foto = obra.fotos[pos].clone();
        if foto.file_id.is_some() {
            banco
                .enfileirar_exclusao_drive(foto.file_id.as_deref(), None, &agora)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        }
        for eq in &mut obra.equipamentos {
            eq.fotos.retain(|id| id != foto_id);
        }
        let dir_obra = estado.dir_midia.join(obra_id);
        let arq = dir_obra.join(&foto.arquivo);
        if arq.exists() {
            let _ = std::fs::remove_file(&arq);
        }
        for subpasta in ["_thumbnails", "thumbs"] {
            let thumb = dir_obra.join(subpasta).join(format!("{}.jpg", foto.id));
            if thumb.exists() {
                let _ = std::fs::remove_file(&thumb);
            }
        }
        let mut lixeira = banco
            .ler_lixeira()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        lixeira.itens.retain(|i| i.tipo == "obra");
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        banco
            .salvar_lixeira(&lixeira)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        (obra, lixeira)
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(res)
}

pub fn mover_obra_lixeira_impl(
    estado: &EstadoApp,
    obra_id: &str,
) -> Result<IndiceLixeira, ErroDesktop> {
    let agora = agora_utc_iso();
    let lixeira = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        if obra.excluido_em.is_some() {
            return Err(ErroDesktop::Validacao("Esta obra já está na Lixeira.".into()));
        }
        obra.excluido_em = Some(agora.clone());
        obra.atualizado_em = agora.clone();
        obra.versao += 1;

        let mut lixeira = banco
            .ler_lixeira()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        lixeira.itens.push(ItemLixeira {
            item_id: obra.id.clone(),
            tipo: "obra".into(),
            obra_id: obra.id.clone(),
            obra_nome: crate::building::nome_na_lixeira(&banco, &obra)?,
            descricao: crate::building::nome_na_lixeira(&banco, &obra)?,
            caminho_original: obra.dados.nome.valor.clone(),
            pasta_original_id: None,
            nome_original: obra.dados.nome.valor.clone(),
            movido_em: agora.clone(),
            movido_por: estado.aparelho_id.clone(),
        });
        lixeira.atualizado_em = agora;

        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        banco
            .salvar_lixeira(&lixeira)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        lixeira
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(lixeira)
}

pub fn restaurar_itens_lixeira_impl(
    estado: &EstadoApp,
    item_ids: &[String],
) -> Result<IndiceLixeira, ErroDesktop> {
    let agora = agora_utc_iso();
    let lixeira_atualizada = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut lixeira = banco
            .ler_lixeira()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;

        // Apartamento de um prédio que também está na Lixeira: volta com o prédio.
        let mut pedidos = item_ids.to_vec();
        for id in item_ids {
            if let Some(apto) = banco.ler_obra(id).map_err(|e| ErroDesktop::Banco(e.to_string()))? {
                pedidos.extend(apto.predio_id.filter(|p| !item_ids.contains(p)));
            }
        }
        for id in &pedidos {
            let Some(item) = lixeira.itens.iter().find(|i| &i.item_id == id).cloned() else {
                continue;
            };
            if item.tipo != "obra" {
                lixeira.itens.retain(|i| i.item_id != *id);
                continue;
            }
            if let Some(mut obra) = banco
                .ler_obra(&item.obra_id)
                .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            {
                obra.excluido_em = None;
                obra.ciclo_em = Some(agora.clone());
                obra.arquivada_em = None;
                obra.atualizado_em = agora.clone();
                obra.versao += 1;
                lixeira.itens.retain(|i| i.item_id != *id);
                lixeira.atualizado_em = agora.clone();
                banco
                    .salvar_obra(&obra, None)
                    .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
            }
        }
        banco
            .salvar_lixeira(&lixeira)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        lixeira
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(lixeira_atualizada)
}

/// Exige confirmação exata `"LIMPAR"` validada no backend Rust (`T-010` / regra de dupla confirmação).
pub fn limpar_lixeira_definitivo_impl(
    estado: &EstadoApp,
    confirmacao_texto: &str,
) -> Result<usize, ErroDesktop> {
    if confirmacao_texto.trim() != "LIMPAR" {
        return Err(ErroDesktop::Validacao(
            "Confirmação recusada: digite exatamente LIMPAR para apagar definitivamente.".into(),
        ));
    }

    let mut total_removidos = 0usize;
    {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut lixeira = banco
            .ler_lixeira()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        let obras = banco
            .listar_obras()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;

        for obra in obras {
            let na_lixeira_obra = lixeira
                .itens
                .iter()
                .any(|i| i.item_id == obra.id && i.tipo == "obra");
            if na_lixeira_obra && obra.excluido_em.is_some() {
                crate::building::apagar_de_vez(estado, &banco, &mut lixeira, &obra)?;
                total_removidos += 1;
            }
        }
        lixeira.itens.retain(|i| i.tipo == "obra");

        lixeira.atualizado_em = agora_utc_iso();
        banco
            .salvar_lixeira(&lixeira)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    }

    let _ = estado.reconstruir_indice_local()?;
    Ok(total_removidos)
}

/// Intervalos de sincronia aceitos, em minutos (`0` = só manual; `1440` = uma vez por dia, ao abrir).
pub const INTERVALOS_SINCRONIA_MIN: [u32; 6] = [0, 5, 15, 30, 60, 1440];

/// Intervalos aceitos para atualizar a base de encastres (`0` = só a pedido; sem valor = ao abrir).
pub const INTERVALOS_BASE_MIN: [u32; 3] = [0, 1440, 10080];

/// Ordens dos apartamentos além da crescente (sem valor).
pub const ORDENS_APARTAMENTOS: [&str; 3] = ["desc", "measured", "pending"];

/// Confere o que a pessoa pode personalizar: rótulo do código, sincronia e checklist de conferência.
pub(crate) fn validar_personalizacao(config: &ConfigSincronizada) -> Result<(), ErroDesktop> {
    let erro = |m: &str| Err(ErroDesktop::Validacao(m.into()));
    if let Some(r) = &config.rotulo_fo {
        if r.valor.chars().count() > obra_core::rules::name::MAX_ROTULO_FO || r.valor.chars().any(char::is_control) {
            return erro("O nome do código da obra pode ter até 16 letras.");
        }
    }
    if let Some(i) = &config.intervalo_sincronia_min {
        if !INTERVALOS_SINCRONIA_MIN.contains(&i.valor) {
            return erro("Intervalo de sincronia inválido.");
        }
    }
    if let Some(i) = &config.intervalo_base_min {
        if !INTERVALOS_BASE_MIN.contains(&i.valor) {
            return erro("Intervalo de atualização da base inválido.");
        }
    }
    if let Some(o) = &config.ordem_apartamentos {
        if !ORDENS_APARTAMENTOS.contains(&o.valor.as_str()) {
            return erro("Ordem dos apartamentos inválida.");
        }
    }
    if let Some(d) = &config.dias_arquivo {
        if !obra_core::lifecycle::OPCOES_DIAS_ARQUIVO.contains(&d.valor) {
            return erro("Prazo para ir ao Arquivo inválido.");
        }
    }
    if let Some(c) = &config.itens_conferencia {
        let itens = &c.valor;
        if itens.len() > 120 {
            return erro("O checklist de conferência pode ter até 120 itens.");
        }
        let mut ids = std::collections::HashSet::new();
        for it in itens {
            let valido = !it.id.trim().is_empty()
                && it.id.chars().count() <= 64
                && it.rotulo.chars().count() <= 120
                && it.grupo.chars().count() <= 60
                && !it.rotulo.chars().any(char::is_control)
                && !it.grupo.chars().any(char::is_control);
            if !valido || (!it.de_fabrica && it.rotulo.trim().is_empty()) {
                return erro("Item do checklist de conferência inválido (texto vazio ou longo demais).");
            }
            if !ids.insert(it.id.as_str()) {
                return erro("O checklist de conferência tem itens repetidos.");
            }
        }
    }
    Ok(())
}

pub fn salvar_config_impl(
    estado: &EstadoApp,
    config: ConfigSincronizada,
) -> Result<ConfigSincronizada, ErroDesktop> {
    let tecnicos = config.tecnicos.as_ref().map(|c| c.valor.as_slice()).unwrap_or_default();
    if tecnicos.len() > 200 || tecnicos.iter().any(|t| t.nome.trim().is_empty() || t.nome.chars().count() > 80) {
        return Err(ErroDesktop::Validacao("O nome do técnico é obrigatório e pode ter até 80 letras.".into()));
    }
    validar_personalizacao(&config)?;
    // Anota quando cada opção sincronizada mudou, para a junção com o Android.
    if let Ok(antes) = estado.garantir_config() {
        crate::preferencias::registrar_mudancas(estado, &antes, &config);
    }
    let agora = agora_utc_iso();
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    banco
        .salvar_config(&config, &agora)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(config)
}

pub fn adicionar_planilha_config_impl(
    estado: &EstadoApp,
    spreadsheet_id_ou_url: &str,
    nome: &str,
) -> Result<ConfigSincronizada, ErroDesktop> {
    let limpo = extrair_id_planilha(spreadsheet_id_ou_url).ok_or_else(|| {
        ErroDesktop::Validacao("Informe um ID ou URL válida do Google Sheets.".into())
    })?;
    let mut cfg = estado.garantir_config()?;
    let agora = agora_utc_iso();
    if !cfg
        .planilhas
        .valor
        .iter()
        .any(|p| p.spreadsheet_id == limpo)
    {
        cfg.planilhas.valor.push(PlanilhaVinculada {
            spreadsheet_id: limpo.clone(),
            nome: if nome.trim().is_empty() {
                format!("Planilha {limpo}")
            } else {
                nome.trim().to_string()
            },
            dono: "conta_google".into(),
            ativa: true,
            adicionada_em: agora.clone(),
            ultima_leitura_em: None,
        });
        cfg.planilhas.atualizado_em = agora.clone();
        cfg.planilhas.atualizado_por = estado.aparelho_id.clone();
        cfg.planilhas.versao += 1;
    }
    salvar_config_impl(estado, cfg)
}

pub fn remover_planilha_config_impl(
    estado: &EstadoApp,
    spreadsheet_id: &str,
) -> Result<ConfigSincronizada, ErroDesktop> {
    let mut cfg = estado.garantir_config()?;
    let agora = agora_utc_iso();
    cfg.planilhas
        .valor
        .retain(|p| p.spreadsheet_id != spreadsheet_id);
    cfg.planilhas.atualizado_em = agora;
    cfg.planilhas.atualizado_por = estado.aparelho_id.clone();
    cfg.planilhas.versao += 1;
    salvar_config_impl(estado, cfg)
}

pub(crate) fn extrair_id_planilha(entrada: &str) -> Option<String> {
    let s = entrada.trim();
    if s.is_empty() {
        return None;
    }
    if let Some(idx) = s.find("/spreadsheets/d/") {
        let resto = &s[idx + "/spreadsheets/d/".len()..];
        let id = resto.split(['/', '?', '#']).next().unwrap_or("").trim();
        if !id.is_empty() {
            return Some(id.to_string());
        }
    }
    if s.chars()
        .all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '_')
        && s.len() >= 10
    {
        return Some(s.to_string());
    }
    None
}

pub fn exportar_dados_locais_impl(estado: &EstadoApp, destino: &Path) -> Result<usize, ErroDesktop> {
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let pacote = banco
        .exportar_dados(&agora_utc_iso())
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    let json =
        serde_json::to_string_pretty(&pacote).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    std::fs::write(destino, json).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    Ok(pacote.obras.len())
}

pub fn importar_dados_locais_impl(estado: &EstadoApp, origem: &Path) -> Result<usize, ErroDesktop> {
    let raw = std::fs::read_to_string(origem).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let pacote: PacoteExportacaoLocal =
        serde_json::from_str(&raw).map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
    let n = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .importar_dados(&pacote, &agora_utc_iso())
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(n)
}

pub fn apagar_dados_locais_seguro_impl(estado: &EstadoApp) -> Result<(), ErroDesktop> {
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    banco
        .apagar_dados_locais_se_seguro()
        .map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
    Ok(())
}

// ---------- Wrappers Tauri IPC ----------

#[tauri::command]
pub fn obter_bootstrap(estado: State<'_, EstadoApp>) -> Result<BootstrapApp, String> {
    obter_bootstrap_impl(&estado).map_err(err_str)
}

#[tauri::command]
pub fn criar_obra_cmd(
    estado: State<'_, EstadoApp>,
    input: NovaObraInput,
) -> Result<RespostaObra, String> {
    criar_obra_impl(&estado, input).map_err(err_str)
}

#[tauri::command]
pub fn atualizar_dados_obra_cmd(
    estado: State<'_, EstadoApp>,
    input: AtualizacaoObraInput,
) -> Result<RespostaObra, String> {
    atualizar_dados_obra_impl(&estado, input).map_err(err_str)
}

#[tauri::command]
pub fn concluir_obra_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    pendencias: Vec<String>,
) -> Result<Obra, String> {
    concluir_obra_impl(&estado, &obra_id, pendencias).map_err(err_str)
}

#[tauri::command]
pub fn adicionar_nota_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    tipo: TipoNota,
    texto: String,
    como_acesso: bool,
) -> Result<Obra, String> {
    adicionar_nota_impl(&estado, &obra_id, tipo, texto, como_acesso).map_err(err_str)
}

#[tauri::command]
pub fn editar_nota_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    nota_id: String,
    novo_texto: String,
) -> Result<Obra, String> {
    editar_nota_impl(&estado, &obra_id, &nota_id, novo_texto).map_err(err_str)
}

#[tauri::command]
pub fn excluir_nota_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    nota_id: String,
) -> Result<Obra, String> {
    excluir_nota_impl(&estado, &obra_id, &nota_id).map_err(err_str)
}

#[tauri::command]
pub fn salvar_equipamento_cmd(
    estado: State<'_, EstadoApp>,
    input: EquipamentoInput,
) -> Result<Obra, String> {
    salvar_equipamento_impl(&estado, input).map_err(err_str)
}

#[tauri::command]
pub fn excluir_equipamento_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    equipamento_id: String,
) -> Result<Obra, String> {
    excluir_equipamento_impl(&estado, &obra_id, &equipamento_id).map_err(err_str)
}

#[tauri::command]
pub fn adicionar_categoria_cmd(
    estado: State<'_, EstadoApp>,
    rotulo: String,
    grupo: String,
) -> Result<Vec<CategoriaEquipamento>, String> {
    adicionar_categoria_impl(&estado, &rotulo, &grupo).map_err(err_str)
}

#[tauri::command]
pub fn editar_categoria_cmd(
    estado: State<'_, EstadoApp>,
    id: String,
    novo_rotulo: String,
    novo_grupo: String,
) -> Result<Vec<CategoriaEquipamento>, String> {
    editar_categoria_impl(&estado, &id, &novo_rotulo, &novo_grupo).map_err(err_str)
}

#[tauri::command]
pub fn excluir_categoria_cmd(
    estado: State<'_, EstadoApp>,
    id: String,
) -> Result<Vec<CategoriaEquipamento>, String> {
    excluir_categoria_impl(&estado, &id).map_err(err_str)
}

#[tauri::command]
pub fn restaurar_categorias_padrao_cmd(
    estado: State<'_, EstadoApp>,
) -> Result<Vec<CategoriaEquipamento>, String> {
    restaurar_categorias_padrao_impl(&estado).map_err(err_str)
}

#[tauri::command]
pub fn enviar_arquivos_obra_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    contexto: ContextoFoto,
    caminhos: Vec<String>,
    mutar_audio_video: bool,
) -> Result<RespostaUploadArquivos, String> {
    enviar_arquivos_obra_impl(&estado, &obra_id, contexto, caminhos, mutar_audio_video)
        .map_err(err_str)
}

#[tauri::command]
pub fn ler_foto_data_url_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    foto_id: String,
    miniatura: bool,
) -> Result<String, String> {
    ler_foto_data_url_impl(&estado, &obra_id, &foto_id, miniatura).map_err(err_str)
}

#[tauri::command]
pub fn exportar_fotos_selecionadas_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    foto_ids: Vec<String>,
    destino: String,
    em_zip: bool,
) -> Result<usize, String> {
    exportar_fotos_selecionadas_impl(&estado, &obra_id, &foto_ids, Path::new(&destino), em_zip)
        .map_err(err_str)
}

#[tauri::command]
pub fn interpretar_coordenadas_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: Option<String>,
    entrada: String,
) -> Result<RespostaCoordenada, String> {
    let banco = estado
        .banco
        .lock()
        .map_err(|_| "Falha ao travar banco".to_string())?;
    Ok(interpretar_coordenadas_com_banco(
        &banco,
        obra_id.as_deref().unwrap_or(""),
        &entrada,
    ))
}

#[tauri::command]
pub fn listar_lixeira_cmd(estado: State<'_, EstadoApp>) -> Result<IndiceLixeira, String> {
    listar_lixeira_impl(&estado).map_err(err_str)
}

/// Arquivo novo de uma foto girada, pronto para entrar no lugar do antigo.
struct FotoGirada {
    id: String,
    arquivo_antigo: String,
    arquivo: String,
    formato: String,
    sha256: String,
    md5: String,
    bytes: u64,
    jpeg_original_bytes: Option<u64>,
    miniatura: Option<Vec<u8>>,
}

/// Gira o arquivo de uma foto. JPEG e JPEG XL giram sem perda: só a tag EXIF de orientação
/// muda e o JPEG XL é refeito e conferido byte a byte. PNG é redesenhado (também sem perda).
fn girar_arquivo_foto(dir_obra: &Path, foto: &Foto, passo: u16) -> Result<FotoGirada, ErroDesktop> {
    let dados = std::fs::read(dir_obra.join(&foto.arquivo)).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let midia = |e: obra_core::image::ErroImagem| ErroDesktop::Midia(e.to_string());
    let original = if foto.formato == "jxl" { jxl_para_jpeg_original(&dados).map_err(midia)? } else { dados };
    let girada = aplicar_giro(&original, passo).map_err(midia)?;
    let miniatura = gerar_miniatura_com_lado(&girada, 320).ok().map(|(t, _, _)| t);
    // Nome novo a cada giro: os outros aparelhos percebem que o arquivo mudou e baixam de novo.
    let sufixo: String = novo_id_v7().chars().rev().take(8).collect();
    let (arquivo, formato, conteudo, jpeg_original_bytes) = if foto.formato == "png" {
        (format!("foto_{}_{sufixo}.png", foto.id), "png".to_string(), girada, None)
    } else {
        match preparar_imagem_segura(&girada) {
            ResultadoPreparoImagem::JpegXlVerificado { jxl_bytes, bytes_original, .. } => (
                format!("foto_{}_{sufixo}.jxl", foto.id),
                "jxl".to_string(),
                jxl_bytes,
                Some(bytes_original as u64),
            ),
            ResultadoPreparoImagem::FallbackJpegOriginal { jpeg_bytes, .. } => {
                let n = jpeg_bytes.len() as u64;
                (format!("foto_{}_{sufixo}.jpg", foto.id), "jpg".to_string(), jpeg_bytes, Some(n))
            }
        }
    };
    // Grava num temporário e só então dá o nome final: nunca fica um arquivo pela metade.
    let tmp = dir_obra.join(format!("{arquivo}.tmp"));
    std::fs::write(&tmp, &conteudo).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let lido = std::fs::read(&tmp).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    if sha256_hex(&lido) != sha256_hex(&conteudo) {
        let _ = std::fs::remove_file(&tmp);
        return Err(ErroDesktop::Arquivo("A foto girada não foi gravada direito; nada mudou.".into()));
    }
    std::fs::rename(&tmp, dir_obra.join(&arquivo)).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    Ok(FotoGirada {
        id: foto.id.clone(),
        arquivo_antigo: foto.arquivo.clone(),
        arquivo,
        formato,
        sha256: sha256_hex(&conteudo),
        md5: md5_hex(&conteudo),
        bytes: conteudo.len() as u64,
        jpeg_original_bytes,
        miniatura,
    })
}

/// Gira fotos da obra (uma ou várias) em quartos de volta: o arquivo e a miniatura giram de verdade.
/// O arquivo novo sobe ao Drive na próxima sincronização; o antigo só vai para a lixeira do Drive
/// depois de o novo ser confirmado.
pub fn girar_fotos_impl(
    estado: &EstadoApp,
    obra_id: &str,
    foto_ids: &[String],
    graus: i32,
) -> Result<Obra, ErroDesktop> {
    if foto_ids.is_empty() {
        return Err(ErroDesktop::Validacao("Nenhuma foto escolhida para girar.".into()));
    }
    if graus % 90 != 0 || normalizar_giro(graus) == 0 {
        return Err(ErroDesktop::Validacao("A foto só gira em quartos de volta.".into()));
    }
    let passo = normalizar_giro(graus);
    let ler = |estado: &EstadoApp| -> Result<Obra, ErroDesktop> {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))
    };
    let obra = ler(estado)?;
    let escolhidas: Vec<Foto> = obra
        .fotos
        .iter()
        .filter(|f| f.excluido_em.is_none() && foto_ids.contains(&f.id))
        .cloned()
        .collect();
    if escolhidas.is_empty() {
        return Err(ErroDesktop::NaoEncontrado("Foto não encontrada.".into()));
    }

    // Trabalho pesado fora da trava do banco.
    let dir_obra = estado.dir_midia.join(obra_id);
    let mut giradas = Vec::new();
    let mut erro = None;
    for foto in &escolhidas {
        match girar_arquivo_foto(&dir_obra, foto, passo) {
            Ok(g) => giradas.push(g),
            Err(e) => {
                erro = Some(e);
                break;
            }
        }
    }
    if let Some(e) = erro {
        // Desfaz o que já foi gravado: as fotos continuam como estavam.
        for g in &giradas {
            let _ = std::fs::remove_file(dir_obra.join(&g.arquivo));
        }
        return Err(e);
    }

    let agora = agora_utc_iso();
    let (obra, trocadas) = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        let mut trocadas = Vec::new();
        for g in &giradas {
            // Só troca se a foto não mudou enquanto girava (outra sincronização, por exemplo).
            match obra.fotos.iter_mut().find(|f| f.id == g.id && f.arquivo == g.arquivo_antigo) {
                Some(f) => {
                    f.arquivo = g.arquivo.clone();
                    f.formato = g.formato.clone();
                    f.sha256 = g.sha256.clone();
                    f.md5 = g.md5.clone();
                    f.bytes = g.bytes;
                    f.jpeg_original_bytes = g.jpeg_original_bytes;
                    f.atualizado_em = agora.clone();
                    // Mantém o file_id antigo: depois do envio, ele vai para a lixeira do Drive.
                    f.estado_envio = "SO_NO_APARELHO".into();
                    trocadas.push(g);
                }
                None => {
                    let _ = std::fs::remove_file(dir_obra.join(&g.arquivo));
                }
            }
        }
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        (obra, trocadas)
    };
    // Só agora, com o banco já apontando para o arquivo novo, sai o antigo local e a miniatura velha.
    let dir_thumbs = dir_obra.join("_thumbnails");
    let _ = std::fs::create_dir_all(&dir_thumbs);
    for g in trocadas {
        let _ = std::fs::remove_file(dir_obra.join(&g.arquivo_antigo));
        let _ = std::fs::remove_file(dir_obra.join("thumbs").join(format!("{}.jpg", g.id)));
        let thumb = dir_thumbs.join(format!("{}.jpg", g.id));
        match &g.miniatura {
            Some(m) => {
                let _ = std::fs::write(&thumb, m);
            }
            None => {
                let _ = std::fs::remove_file(&thumb);
            }
        }
    }
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

#[tauri::command]
pub async fn girar_fotos_cmd(
    app: tauri::AppHandle,
    obra_id: String,
    foto_ids: Vec<String>,
    graus: i32,
) -> Result<Obra, String> {
    // Refazer o JPEG XL leva um tempo: roda fora da thread da janela.
    tauri::async_runtime::spawn_blocking(move || {
        girar_fotos_impl(&tauri::Manager::state::<EstadoApp>(&app), &obra_id, &foto_ids, graus).map_err(err_str)
    })
    .await
    .map_err(|e| e.to_string())?
}

#[tauri::command]
pub async fn mover_foto_lixeira_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    foto_id: String,
) -> Result<(Obra, IndiceLixeira), String> {
    let res = mover_foto_lixeira_impl(&estado, &obra_id, &foto_id).map_err(err_str)?;
    crate::google::processar_exclusoes_drive_se_conectado(&estado).await;
    Ok(res)
}

#[tauri::command]
pub fn mover_obra_lixeira_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
) -> Result<IndiceLixeira, String> {
    mover_obra_lixeira_impl(&estado, &obra_id).map_err(err_str)
}

#[tauri::command]
pub fn restaurar_itens_lixeira_cmd(
    estado: State<'_, EstadoApp>,
    item_ids: Vec<String>,
) -> Result<IndiceLixeira, String> {
    restaurar_itens_lixeira_impl(&estado, &item_ids).map_err(err_str)
}

#[tauri::command]
pub async fn limpar_lixeira_definitivo_cmd(
    estado: State<'_, EstadoApp>,
    confirmacao_texto: String,
) -> Result<usize, String> {
    let removidos = limpar_lixeira_definitivo_impl(&estado, &confirmacao_texto).map_err(err_str)?;
    crate::google::processar_exclusoes_drive_se_conectado(&estado).await;
    Ok(removidos)
}

#[tauri::command]
pub fn salvar_config_cmd(
    estado: State<'_, EstadoApp>,
    config: ConfigSincronizada,
) -> Result<ConfigSincronizada, String> {
    salvar_config_impl(&estado, config).map_err(err_str)
}

#[tauri::command]
pub fn adicionar_planilha_config_cmd(
    estado: State<'_, EstadoApp>,
    spreadsheet_id_ou_url: String,
    nome: String,
) -> Result<ConfigSincronizada, String> {
    adicionar_planilha_config_impl(&estado, &spreadsheet_id_ou_url, &nome).map_err(err_str)
}

#[tauri::command]
pub fn remover_planilha_config_cmd(
    estado: State<'_, EstadoApp>,
    spreadsheet_id: String,
) -> Result<ConfigSincronizada, String> {
    remover_planilha_config_impl(&estado, &spreadsheet_id).map_err(err_str)
}

#[tauri::command]
pub fn exportar_dados_locais_cmd(
    estado: State<'_, EstadoApp>,
    destino: String,
) -> Result<usize, String> {
    exportar_dados_locais_impl(&estado, PathBuf::from(destino).as_path()).map_err(err_str)
}

#[tauri::command]
pub fn importar_dados_locais_cmd(
    estado: State<'_, EstadoApp>,
    origem: String,
) -> Result<usize, String> {
    importar_dados_locais_impl(&estado, PathBuf::from(origem).as_path()).map_err(err_str)
}

#[tauri::command]
pub fn apagar_dados_locais_seguro_cmd(estado: State<'_, EstadoApp>) -> Result<(), String> {
    apagar_dados_locais_seguro_impl(&estado).map_err(err_str)
}

#[tauri::command]
pub fn abrir_link_externo_cmd(url: String) -> Result<(), String> {
    let validada = validar_url_externa_segura(&url).map_err(|e| e.to_string())?;
    open::that_detached(validada).map_err(|e| format!("Não foi possível abrir o link: {e}"))
}

// ---------- Fase 2 e Fase 3: Conferência, Prédio, Desenho, Logotipo, Planilha, Exportação de Pasta e Atualização ----------

#[derive(Debug, Clone, Deserialize)]
pub struct NotaDesenhoInput {
    #[serde(rename = "jobId", alias = "obraId")]
    pub obra_id: String,
    #[serde(default, rename = "noteId", alias = "notaId")]
    pub nota_id: Option<String>,
    #[serde(rename = "title", alias = "titulo")]
    pub titulo: String,
    #[serde(rename = "pngBase64")]
    pub png_base64: String,
    #[serde(rename = "strokesJson", alias = "tracosJson")]
    pub tracos_json: String,
    #[serde(default, rename = "backgroundPhotoId", alias = "fundoFotoId")]
    pub fundo_foto_id: Option<String>,
    #[serde(rename = "grid", alias = "quadriculado")]
    pub quadriculado: bool,
    #[serde(rename = "clearWithHistory", alias = "limparComHistorico")]
    pub limpar_com_historico: bool,
}

#[derive(Debug, Clone, Serialize)]
pub struct RespostaExportacaoPasta {
    #[serde(rename = "finalFolder")]
    pub pasta_final: String,
    #[serde(rename = "exportedPhotos")]
    pub fotos_exportadas: usize,
    #[serde(rename = "totalFiles")]
    pub arquivos_totais: usize,
}

pub fn atualizar_conferencia_impl(
    estado: &EstadoApp,
    obra_id: &str,
    mut conferencia: Conferencia,
) -> Result<Obra, ErroDesktop> {
    if let Some(ref ass) = conferencia.assinatura_cliente {
        const MAX_ASSINATURA_BYTES: usize = 300 * 1024;
        if !ass.starts_with("data:image/png;base64,") || ass.len() > MAX_ASSINATURA_BYTES {
            return Err(ErroDesktop::Validacao("Assinatura inválida.".into()));
        }
    }
    let agora = agora_utc_iso();
    conferencia.atualizado_em = Some(agora.clone());
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        obra.conferencia = conferencia;
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

/// Antes de gravar por cima, copia o desenho atual para `.vN` e mantém as 3 versões anteriores.
pub(crate) fn guardar_versao_desenho(pasta: &Path, nota_id: &str) -> Result<(), ErroDesktop> {
    for ext in ["png", "json"] {
        let atual = pasta.join(format!("desenho_{nota_id}.{ext}"));
        if !atual.exists() {
            continue;
        }
        let versao = |n: u8| pasta.join(format!("desenho_{nota_id}.v{n}.{ext}"));
        // v1 é a mais recente; a v3 é substituída pela v2.
        for n in [2u8, 1] {
            if versao(n).exists() {
                std::fs::rename(versao(n), versao(n + 1))
                    .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            }
        }
        std::fs::copy(&atual, versao(1)).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    }
    Ok(())
}

pub fn salvar_nota_desenho_impl(
    estado: &EstadoApp,
    input: NotaDesenhoInput,
) -> Result<Obra, ErroDesktop> {
    let raw_b64 = input
        .png_base64
        .split(',')
        .next_back()
        .unwrap_or(&input.png_base64);
    let png_bytes = BASE64
        .decode(raw_b64.trim())
        .map_err(|e| ErroDesktop::Validacao(format!("PNG de desenho inválido: {e}")))?;

    let dir_desenhos = estado.dir_midia.join(&input.obra_id).join("desenhos");
    std::fs::create_dir_all(&dir_desenhos).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;

    let agora = agora_utc_iso();
    let nota_id = input
        .nota_id
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(novo_id_v7);
    let nome_png = format!("desenho_{nota_id}.png");
    let nome_tracos = format!("desenho_{nota_id}.json");
    guardar_versao_desenho(&dir_desenhos, &nota_id)?;
    std::fs::write(dir_desenhos.join(&nome_png), &png_bytes)
        .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    std::fs::write(dir_desenhos.join(&nome_tracos), input.tracos_json.as_bytes())
        .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;

    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(&input.obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;

        let meta = DesenhoMeta {
            png: nome_png,
            tracos: nome_tracos,
            fundo_foto_id: input.fundo_foto_id,
            quadriculado: input.quadriculado,
        };

        if let Some(ex) = obra.notas.iter_mut().find(|n| n.id == nota_id) {
            let motivo = if input.limpar_com_historico {
                MotivoHistorico::LimpezaDesenho
            } else {
                MotivoHistorico::Edicao
            };
            editar_nota_com_historico(
                ex,
                if input.titulo.trim().is_empty() {
                    ex.texto.clone()
                } else {
                    input.titulo.trim().to_string()
                },
                &estado.aparelho_id,
                &agora,
                motivo,
            );
            ex.desenho = Some(meta);
        } else {
            obra.notas.push(Nota {
                id: nota_id,
                tipo: TipoNota::Desenho,
                origem: OrigemNota::Obra,
                texto: if input.titulo.trim().is_empty() {
                    "Desenho da obra".into()
                } else {
                    input.titulo.trim().to_string()
                },
                desenho: Some(meta),
                midia: None,
                drive_midia_file_id: None,
                ordem: 0,
                criada_em: agora.clone(),
                atualizado_em: agora.clone(),
                atualizado_por: estado.aparelho_id.clone(),
                versao: 1,
                sincronizada_versao: 0,
                historico: Vec::new(),
                excluido_em: None,
            });
        }

        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

pub fn ler_desenho_data_url_impl(
    estado: &EstadoApp,
    obra_id: &str,
    nome_png: &str,
) -> Result<String, ErroDesktop> {
    if nome_png.contains("..") || nome_png.contains('/') || nome_png.contains('\\') {
        return Err(ErroDesktop::Validacao("Nome de arquivo de desenho inválido.".into()));
    }
    let path = estado.dir_midia.join(obra_id).join("desenhos").join(nome_png);
    let bytes = std::fs::read(&path).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    Ok(format!("data:image/png;base64,{}", BASE64.encode(bytes)))
}

const MAX_GRAVACAO: usize = 200 * 1024 * 1024;

/// Guarda uma gravação feita no app (WebM) e cria a nota. O arquivo é conferido no disco
/// antes de a nota existir.
pub fn salvar_nota_midia_impl(
    estado: &EstadoApp,
    obra_id: &str,
    tipo: TipoNota,
    titulo: &str,
    base64: &str,
    duracao_ms: u64,
) -> Result<Obra, ErroDesktop> {
    if !matches!(tipo, TipoNota::Audio | TipoNota::Video) {
        return Err(ErroDesktop::Validacao("Tipo de gravação inválido.".into()));
    }
    if base64.len() > MAX_GRAVACAO / 3 * 4 + 200 {
        return Err(ErroDesktop::Validacao("A gravação é grande demais.".into()));
    }
    let bytes = BASE64
        .decode(base64.split(',').next_back().unwrap_or(base64).trim())
        .map_err(|_| ErroDesktop::Validacao("Gravação inválida.".into()))?;
    // Cabeçalho EBML, comum a todo arquivo WebM.
    if !bytes.starts_with(&[0x1A, 0x45, 0xDF, 0xA3]) {
        return Err(ErroDesktop::Validacao("A gravação veio vazia ou em formato não aceito.".into()));
    }

    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let mut obra = banco
        .ler_obra(obra_id)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;

    let id = novo_id_v7();
    let arquivo = format!("nota_{id}.webm");
    let pasta = estado.dir_midia.join(&obra.id).join("notas");
    std::fs::create_dir_all(&pasta).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    std::fs::write(pasta.join(&arquivo), &bytes).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let soma = sha256_hex(&bytes);
    let gravado = std::fs::read(pasta.join(&arquivo)).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    if sha256_hex(&gravado) != soma {
        return Err(ErroDesktop::Arquivo("A gravação não foi gravada por inteiro.".into()));
    }

    let agora = agora_utc_iso();
    let texto: String = titulo.trim().chars().take(200).collect();
    obra.notas.push(Nota {
        id,
        tipo,
        origem: OrigemNota::Obra,
        texto,
        desenho: None,
        midia: Some(MidiaNota {
            arquivo,
            sha256: soma,
            bytes: bytes.len() as u64,
            duracao_ms,
        }),
        drive_midia_file_id: None,
        ordem: 0,
        criada_em: agora.clone(),
        atualizado_em: agora.clone(),
        atualizado_por: estado.aparelho_id.clone(),
        versao: 1,
        sincronizada_versao: 0,
        historico: Vec::new(),
        excluido_em: None,
    });
    registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
    banco
        .salvar_obra(&obra, None)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    drop(banco);
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

/// Só entrega arquivos que pertencem a uma nota da própria obra.
pub fn ler_midia_nota_impl(estado: &EstadoApp, obra_id: &str, nota_id: &str) -> Result<String, ErroDesktop> {
    let obra = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?
        .ler_obra(obra_id)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
    let nota = obra
        .notas
        .iter()
        .find(|n| n.id == nota_id && n.excluido_em.is_none())
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Nota não encontrada.".into()))?;
    let midia = nota
        .midia
        .as_ref()
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Nota sem gravação.".into()))?;
    let bytes = std::fs::read(estado.dir_midia.join(&obra.id).join("notas").join(&midia.arquivo))
        .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let mime = if nota.tipo == TipoNota::Audio { "audio/webm" } else { "video/webm" };
    Ok(format!("data:{mime};base64,{}", BASE64.encode(bytes)))
}

/// Arquivo antigo (texto) e arquivo atual (JSON) da base própria da pessoa.
const ARQUIVO_CATALOGO: &str = "catalogo_equipamentos.txt";
const ARQUIVO_CATALOGO_PROPRIO: &str = "catalogo_personalizado.json";

/// Itens que a pessoa importou (soma de todas as importações; o mesmo modelo é atualizado).
fn ler_catalogo_proprio(estado: &EstadoApp) -> Vec<ItemCatalogo> {
    let antigo = std::fs::read_to_string(estado.dir_dados.join(ARQUIVO_CATALOGO))
        .ok()
        .and_then(|t| catalog::ler(&t).ok())
        .unwrap_or_default();
    let atual = std::fs::read_to_string(estado.dir_dados.join(ARQUIVO_CATALOGO_PROPRIO))
        .ok()
        .and_then(|t| catalog::ler(&t).ok())
        .unwrap_or_default();
    catalog::mesclar_catalogos(&antigo, &atual)
}

/// Base oficial mais a base própria: a própria soma, nunca substitui.
fn ler_catalogo(estado: &EstadoApp) -> Vec<ItemCatalogo> {
    catalog::mesclar_catalogos(&crate::base::ler(estado), &ler_catalogo_proprio(estado))
}

/// Lê um arquivo de equipamentos (.json, .csv, .txt ou .xlsx) e SOMA à base própria.
/// Devolve quantos equipamentos o arquivo trouxe.
pub fn importar_catalogo_impl(estado: &EstadoApp, origem: &Path) -> Result<usize, ErroDesktop> {
    let erro = |e: std::io::Error| ErroDesktop::Arquivo(e.to_string());
    if std::fs::metadata(origem).map_err(erro)?.len() > catalog::MAX_BYTES as u64 {
        return Err(ErroDesktop::Validacao("A lista é grande demais (máximo 5 MB).".into()));
    }
    let nome = origem.to_string_lossy().to_ascii_lowercase();
    let novos = if nome.ends_with(".xlsx") {
        let bytes = std::fs::read(origem).map_err(erro)?;
        let linhas = crate::xlsx_simples::ler_primeira_aba(&bytes).map_err(ErroDesktop::Validacao)?;
        catalog::itens_de_tabela(&linhas).map_err(ErroDesktop::Validacao)?
    } else if nome.ends_with(".json") || nome.ends_with(".csv") || nome.ends_with(".txt") {
        let texto = std::fs::read_to_string(origem)
            .map_err(|_| ErroDesktop::Validacao("A lista precisa ser um texto em UTF-8 (JSON ou CSV).".into()))?;
        catalog::ler(&texto).map_err(ErroDesktop::Validacao)?
    } else {
        return Err(ErroDesktop::Validacao("Use um arquivo .json, .csv ou .xlsx.".into()));
    };
    let total = novos.len();
    let soma = catalog::mesclar_catalogos(&ler_catalogo_proprio(estado), &novos);
    let destino = estado.dir_dados.join(ARQUIVO_CATALOGO_PROPRIO);
    if destino.exists() {
        let _ = std::fs::copy(&destino, destino.with_extension("anterior.json"));
    }
    let json = serde_json::to_string_pretty(&soma).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    std::fs::write(destino, json).map_err(erro)?;
    Ok(total)
}

/// Quantos equipamentos a pessoa já importou.
pub fn total_catalogo_proprio_impl(estado: &EstadoApp) -> usize {
    ler_catalogo_proprio(estado).len()
}

/// Remove só a base própria; a base oficial não é tocada.
pub fn limpar_catalogo_proprio_impl(estado: &EstadoApp) -> Result<(), ErroDesktop> {
    for nome in [ARQUIVO_CATALOGO, ARQUIVO_CATALOGO_PROPRIO] {
        let caminho = estado.dir_dados.join(nome);
        if caminho.exists() {
            std::fs::remove_file(caminho).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
        }
    }
    Ok(())
}

/// Arquivo de exemplo da base de equipamentos (`json` ou `xlsx`), no idioma do app.
pub fn exportar_exemplo_catalogo_impl(formato: &str, idioma: &str, destino: &Path) -> Result<(), ErroDesktop> {
    use crate::xlsx_simples::{c, escrever, Aba, Estilo};
    let erro = |e: std::io::Error| ErroDesktop::Arquivo(e.to_string());
    match formato {
        "json" => std::fs::write(destino, catalog::gerar_exemplo_json(idioma)).map_err(erro),
        "xlsx" => {
            let mut linhas = vec![catalog::cabecalhos_exemplo_catalogo(idioma)
                .iter()
                .map(|h| c(*h, Estilo::Cabecalho))
                .collect::<Vec<_>>()];
            for i in catalog::itens_exemplo_catalogo(idioma) {
                linhas.push(
                    [i.categoria, i.marca, i.modelo, i.referencia, i.medida, i.tipo, i.info]
                        .into_iter()
                        .map(|t| c(t, Estilo::Borda))
                        .collect(),
                );
            }
            let aba = Aba {
                nome: "Equipamentos".into(),
                linhas,
                larguras: vec![14.0, 16.0, 22.0, 14.0, 18.0, 16.0, 40.0],
                congelar: 1,
                imagem: None,
                ocultar_grade: false,
            };
            let bytes = escrever(&[aba]).map_err(ErroDesktop::Validacao)?;
            std::fs::write(destino, bytes).map_err(erro)
        }
        _ => Err(ErroDesktop::Validacao("Formato de exemplo desconhecido.".into())),
    }
}

const CABECALHO_PLANILHA: [&str; 19] = [
    "FO", "CLIENTE", "ORC / FP", "MATERIAL", "ESP", "PORMENORES", "LINK", "PLACA", "LAVA-LOIÇAS", "INSTALAÇÃO",
    "MEDIDA DE CORTE", "TOMADA", "TÉCNICO", "ESTADO", "TELEFONE", "MORADA", "PREVISÃO DE ENTREGA", "NOTA 1", "NOTA 2",
];

/// Monta uma aba semanal crua: título, seis blocos de dia (2ª a sábado) com cabeçalho e 12 linhas vazias.
fn aba_semana_exemplo(nome: &str, titulo: &str, dias: &[String]) -> crate::xlsx_simples::Aba {
    use crate::xlsx_simples::{c, Aba, Estilo};
    let cabecalho = || CABECALHO_PLANILHA.iter().map(|h| c(*h, Estilo::Cabecalho)).collect::<Vec<_>>();
    let vazia = || (0..19).map(|_| c("", Estilo::Borda)).collect::<Vec<_>>();
    let mut linhas = vec![cabecalho(), vec![c("", Estilo::Titulo), c("", Estilo::Titulo), c(titulo, Estilo::Titulo)], vec![]];
    for dia in dias {
        linhas.push(vec![c("DIA:", Estilo::Dia), c(dia.as_str(), Estilo::Dia)]);
        linhas.push(vec![]);
        linhas.push(cabecalho());
        for _ in 0..12 {
            linhas.push(vazia());
        }
    }
    Aba {
        nome: nome.into(),
        linhas,
        larguras: vec![8.0, 28.0, 12.0, 22.0, 7.0, 36.0, 28.0, 18.0, 18.0, 14.0, 16.0, 16.0, 16.0, 14.0, 14.0, 36.0, 16.0, 24.0, 24.0],
        congelar: 2,
        imagem: Some((include_bytes!("../icons/128x128.png").to_vec(), 0, 1, 34, 34)),
        ocultar_grade: true,
    }
}

/// Planilha de retificações crua (sem dados, sem nomes, sem scripts) com as colunas que o app lê.
pub fn exportar_exemplo_planilha_impl(destino: &Path) -> Result<(), ErroDesktop> {
    use chrono::{Datelike, Duration, Local};
    let hoje = Local::now().date_naive();
    let segunda = hoje - Duration::days(hoje.weekday().num_days_from_monday() as i64);
    let nomes_dia = ["2ª FEIRA", "3ª FEIRA", "4ª FEIRA", "5ª FEIRA", "6ª FEIRA", "SÁBADO"];
    let titulo = format!("   AGENDA - RETIFICAÇÃO DE MEDIDAS {}", hoje.year());
    let mut abas = Vec::new();
    for semana in 0..4i64 {
        let ini = segunda + Duration::days(7 * semana);
        let fim = ini + Duration::days(5);
        let nome = format!(
            "SEMANA {:02} \u{2022} {} A {}",
            ini.iso_week().week(),
            ini.format("%d.%m"),
            fim.format("%d.%m")
        );
        let dias: Vec<String> = (0..6)
            .map(|i| format!("{} - {}", (ini + Duration::days(i)).format("%d-%m-%Y"), nomes_dia[i as usize]))
            .collect();
        abas.push(aba_semana_exemplo(&nome, &titulo, &dias));
    }
    let modelo_dias: Vec<String> = (1..=6).map(|i| format!("{{D{i}}}")).collect();
    abas.push(aba_semana_exemplo("MODELO", &titulo, &modelo_dias));
    let bytes = crate::xlsx_simples::escrever(&abas).map_err(ErroDesktop::Validacao)?;
    std::fs::write(destino, bytes).map_err(|e| ErroDesktop::Arquivo(e.to_string()))
}

#[derive(Debug, serde::Serialize)]
pub struct LeituraFoto {
    /// Vazio quando a imagem veio da câmera e ainda não foi guardada.
    #[serde(rename = "path")]
    pub caminho: String,
    #[serde(rename = "words")]
    pub palavras: Vec<crate::ocr::Palavra>,
    /// Equipamento da lista de encastres que aparece na etiqueta, sem margem para dúvida.
    #[serde(rename = "match")]
    pub encontrado: Option<ItemCatalogo>,
    /// A própria foto, para escolher o texto em cima dela.
    #[serde(rename = "image")]
    pub imagem: String,
}

pub fn ler_foto_equipamento_impl(estado: &EstadoApp, caminho: &str) -> Result<LeituraFoto, ErroDesktop> {
    let baixo = caminho.to_ascii_lowercase();
    if ![".jpg", ".jpeg", ".png"].iter().any(|e| baixo.ends_with(e)) {
        return Err(ErroDesktop::Validacao("Escolha uma foto JPG ou PNG.".into()));
    }
    let bytes = std::fs::read(caminho).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    if bytes.len() > MAX_ETIQUETA {
        return Err(ErroDesktop::Validacao("A imagem é grande demais (máximo 30 MB).".into()));
    }
    let tipo = if baixo.ends_with(".png") { "png" } else { "jpeg" };
    let mut leitura = ler_etiqueta(estado, &bytes)?;
    leitura.caminho = caminho.to_string();
    leitura.imagem = format!("data:image/{tipo};base64,{}", BASE64.encode(&bytes));
    Ok(leitura)
}

const MAX_ETIQUETA: usize = 30_000_000;

fn ler_etiqueta(estado: &EstadoApp, bytes: &[u8]) -> Result<LeituraFoto, ErroDesktop> {
    let palavras = crate::ocr::ler_palavras(bytes).map_err(ErroDesktop::Validacao)?;
    let encontrado = catalog::na_lista(&ler_catalogo(estado), &crate::ocr::em_linhas(&palavras));
    Ok(LeituraFoto { caminho: String::new(), palavras, encontrado, imagem: String::new() })
}

fn jpeg_da_camera(base64: &str) -> Result<Vec<u8>, ErroDesktop> {
    let invalida = || ErroDesktop::Validacao("A imagem da câmera não é válida.".into());
    if base64.len() > 14_000_000 {
        return Err(invalida());
    }
    let bytes = BASE64.decode(base64).map_err(|_| invalida())?;
    if bytes.starts_with(&[0xFF, 0xD8]) { Ok(bytes) } else { Err(invalida()) }
}

/// Um quadro da câmera, lido na memória: nada é gravado enquanto se aponta.
pub fn ler_quadro_etiqueta_impl(estado: &EstadoApp, base64: &str) -> Result<LeituraFoto, ErroDesktop> {
    ler_etiqueta(estado, &jpeg_da_camera(base64)?)
}

#[tauri::command(async)]
pub fn ler_quadro_etiqueta_cmd(estado: State<'_, EstadoApp>, base64: String) -> Result<LeituraFoto, String> {
    ler_quadro_etiqueta_impl(&estado, &base64).map_err(err_str)
}

/// O quadro escolhido vira arquivo provisório, para entrar nas fotos do equipamento ao salvar.
#[tauri::command(async)]
pub fn guardar_quadro_etiqueta_cmd(base64: String) -> Result<String, String> {
    let bytes = jpeg_da_camera(&base64).map_err(err_str)?;
    let pasta = std::env::temp_dir().join("obra-no-bolso-etiqueta");
    std::fs::create_dir_all(&pasta).map_err(|e| e.to_string())?;
    let destino = pasta.join(format!("etiqueta_{}.jpg", obra_core::model::novo_id_v7()));
    std::fs::write(&destino, bytes).map_err(|e| e.to_string())?;
    Ok(destino.to_string_lossy().into_owned())
}

/// Imagem captada pela câmara: só entra se for mesmo um JPEG e dentro do limite.
pub fn salvar_digitalizacao_impl(estado: &EstadoApp, obra_id: &str, base64: &str) -> Result<RespostaUploadArquivos, ErroDesktop> {
    let invalida = || ErroDesktop::Validacao("A digitalização não é uma imagem válida.".into());
    if base64.len() > 14_000_000 {
        return Err(ErroDesktop::Validacao("A imagem é grande demais (máximo 10 MB).".into()));
    }
    let bytes = BASE64.decode(base64).map_err(|_| invalida())?;
    if !bytes.starts_with(&[0xFF, 0xD8]) {
        return Err(invalida());
    }
    let provisorio = estado.dir_dados.join(format!("digitalizacao_{}.jpg", obra_core::model::novo_id_v7()));
    std::fs::write(&provisorio, bytes).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let resposta = enviar_arquivos_obra_impl(estado, obra_id, ContextoFoto::DesenhoTecnico, vec![provisorio.to_string_lossy().into_owned()], false);
    let _ = std::fs::remove_file(&provisorio);
    let resposta = resposta?;
    match (resposta.arquivos_adicionados, resposta.avisos.first()) {
        (0, Some(aviso)) => Err(ErroDesktop::Validacao(aviso.clone())),
        _ => Ok(resposta),
    }
}

#[tauri::command]
pub fn salvar_digitalizacao_cmd(estado: State<'_, EstadoApp>, obra_id: String, base64: String) -> Result<RespostaUploadArquivos, String> {
    salvar_digitalizacao_impl(&estado, &obra_id, &base64).map_err(err_str)
}

/// A lista inteira: a interface filtra sem voltar a ler o arquivo a cada tecla.
#[tauri::command]
pub fn listar_equipamentos_cmd(estado: State<'_, EstadoApp>) -> Vec<ItemCatalogo> {
    ler_catalogo(&estado)
}

#[tauri::command]
pub fn sugerir_equipamentos_cmd(estado: State<'_, EstadoApp>, consulta: String) -> Vec<ItemCatalogo> {
    catalog::sugerir(&ler_catalogo(&estado), &consulta, 8)
}

#[tauri::command]
pub fn importar_catalogo_cmd(estado: State<'_, EstadoApp>, origem: String) -> Result<usize, String> {
    importar_catalogo_impl(&estado, Path::new(&origem)).map_err(err_str)
}

#[tauri::command]
pub fn total_catalogo_proprio_cmd(estado: State<'_, EstadoApp>) -> usize {
    total_catalogo_proprio_impl(&estado)
}

#[tauri::command]
pub fn limpar_catalogo_proprio_cmd(estado: State<'_, EstadoApp>) -> Result<(), String> {
    limpar_catalogo_proprio_impl(&estado).map_err(err_str)
}

#[tauri::command]
pub fn exportar_exemplo_catalogo_cmd(formato: String, idioma: String, destino: String) -> Result<(), String> {
    exportar_exemplo_catalogo_impl(&formato, &idioma, Path::new(&destino)).map_err(err_str)
}

#[tauri::command]
pub fn exportar_exemplo_planilha_cmd(destino: String) -> Result<(), String> {
    exportar_exemplo_planilha_impl(Path::new(&destino)).map_err(err_str)
}

// Assíncrono: a espera pelo OCR do Windows não pode ocupar a linha da janela.
#[tauri::command]
pub async fn ler_foto_equipamento_cmd(app: tauri::AppHandle, caminho: String) -> Result<LeituraFoto, String> {
    tokio::task::spawn_blocking(move || {
        ler_foto_equipamento_impl(&tauri::Manager::state::<EstadoApp>(&app), &caminho).map_err(err_str)
    })
    .await
    .map_err(|e| e.to_string())?
}

pub fn salvar_logotipo_empresa_impl(
    estado: &EstadoApp,
    caminho: &Path,
) -> Result<ConfigSincronizada, ErroDesktop> {
    let raw = std::fs::read(caminho).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let validado =
        validar_e_higienizar_logotipo(&raw).map_err(|e| ErroDesktop::Validacao(e.to_string()))?;
    let ext = match validado.tipo {
        TipoLogotipo::Png => "png",
        TipoLogotipo::Jpeg => "jpg",
        TipoLogotipo::Svg => "svg",
    };
    let nome_arquivo = format!("logotipo_empresa.{ext}");
    let dst = estado.dir_dados.join(&nome_arquivo);
    std::fs::write(&dst, &validado.bytes).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;

    let agora = agora_utc_iso();
    let mut cfg = estado.garantir_config()?;
    cfg.logotipo.valor = Some(LogotipoConfig {
        arquivo: nome_arquivo,
        file_id: None,
        sha256: sha256_hex(&validado.bytes),
    });
    cfg.logotipo.atualizado_em = agora.clone();
    cfg.logotipo.atualizado_por = estado.aparelho_id.clone();
    cfg.logotipo.versao += 1;

    salvar_config_impl(estado, cfg)
}

pub fn ler_logotipo_empresa_data_url_impl(estado: &EstadoApp) -> Result<Option<String>, ErroDesktop> {
    let cfg = estado.garantir_config()?;
    let Some(logo) = cfg.logotipo.valor else {
        return Ok(None);
    };
    if logo.arquivo.contains("..") || logo.arquivo.contains('/') || logo.arquivo.contains('\\') {
        return Err(ErroDesktop::Validacao("Nome de logotipo inválido.".into()));
    }
    let path = estado.dir_dados.join(&logo.arquivo);
    if !path.exists() {
        return Ok(None);
    }
    let bytes = std::fs::read(&path).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let mime = if logo.arquivo.ends_with(".svg") {
        "image/svg+xml"
    } else if logo.arquivo.ends_with(".jpg") {
        "image/jpeg"
    } else {
        "image/png"
    };
    Ok(Some(format!("data:{mime};base64,{}", BASE64.encode(bytes))))
}

/// Pré-preenche placa, lava-loiça e tomada de bancada a partir da linha da planilha.
/// Id fixo do que nasce da planilha (notas e equipamentos): o mesmo no PC e no Android.
/// Assim, quando os dois importam a mesma obra, o Drive junta os itens em vez de duplicar.
pub(crate) fn id_item_planilha(obra_id: &str, tipo: &str, indice: usize) -> String {
    format!("{obra_id}-{tipo}-{indice}")
}

pub(crate) fn preencher_equipamentos_planilha(
    obra: &mut Obra,
    linha: &LinhaObraPlanilha,
    aparelho_id: &str,
    agora: &str,
) {
    let placa_bruto = if linha.placa_texto.trim().is_empty() && linha.placa_do_cliente {
        "OBRA"
    } else {
        linha.placa_texto.as_str()
    };
    let lava_bruto = if linha.lava_loica_texto.trim().is_empty() && linha.lava_loica_do_cliente {
        "OBRA"
    } else {
        linha.lava_loica_texto.as_str()
    };

    let specs = [
        ("placa", "Placa", interpretar_equipamento_planilha(placa_bruto, "", "")),
        (
            "lava-loica",
            "Lava-loiça",
            interpretar_equipamento_planilha(lava_bruto, &linha.instalacao, &linha.medida_corte),
        ),
        (
            "tomada-bancada",
            "Tomada de bancada",
            interpretar_equipamento_planilha(&linha.tomada, "", ""),
        ),
    ];

    for (cat, rotulo, info) in specs {
        if !info.presente {
            continue;
        }
        // A tomada mencionada (mesmo só "SIM") marca "tem tomada"; o item de equipamento
        // só nasce quando há dado de verdade. "OBRA" ou "DO CLIENTE" não criam item vazio.
        if cat == "tomada-bancada" {
            obra.itens.respostas.entry(ID_TOMADA.into()).or_default().tem = Some(true);
        }
        if !info.tem_informacao {
            continue;
        }
        obra.equipamentos.push(Equipamento {
            id: id_item_planilha(&obra.id, cat, 0),
            categoria: cat.into(),
            rotulo: rotulo.into(),
            marca: String::new(),
            modelo: info.modelo,
            referencia: String::new(),
            instalacao: info.instalacao,
            origem: if info.fornecido_empresa {
                OrigemEquipamento::Fornecido
            } else {
                OrigemEquipamento::Cliente
            },
            medida_corte: info.medida_corte,
            observacao: String::new(),
            fotos: Vec::new(),
            nota_id: None,
            vinculo_de: None,
            substitui_id: None,
            criado_em: agora.to_string(),
            atualizado_em: agora.to_string(),
            atualizado_por: aparelho_id.to_string(),
            versao: 1,
            sincronizada_versao: 0,
            historico: Vec::new(),
            excluido_em: None,
        });
    }
}

pub fn importar_linha_planilha_impl(
    estado: &EstadoApp,
    linha: LinhaObraPlanilha,
    spreadsheet_id: &str,
) -> Result<RespostaObra, ErroDesktop> {
    let nome_base = if !linha.cliente.trim().is_empty() {
        linha.cliente.clone()
    } else if !linha.fo.trim().is_empty() {
        linha.fo.clone()
    } else {
        format!("Linha {}", linha.linha_numero)
    };
    let eh_predio = linha.apartamento_negrito.is_some();
    let input = NovaObraInput {
        nome: nome_base,
        eh_predio,
        fo: linha.fo.clone(),
        orc: linha.orc.clone(),
        cliente: linha.cliente.clone(),
        dono_da_obra: String::new(),
        telefone: linha.telefone.clone(),
        telefone_dono: String::new(),
        contato: linha.contato.clone(),
        material: linha.material.clone(),
        espessura: linha.espessura.clone(),
        frentes: String::new(),
        instalacao: linha.instalacao.clone(),
        pormenores: linha.pormenores.clone(),
        data_visita: linha.dia_bloco.clone(),
        tecnico: linha.tecnico.clone(),
        morada: linha.morada.clone(),
        coordenada_ou_link: linha.link_morada.clone().unwrap_or_default(),
    };
    let mut res = gravar_nova_obra(estado, input)?;
    let chave_canon = chave_canonica_planilha(spreadsheet_id, &linha.fo, &linha.cliente, &linha.dia_bloco);
    let id_det = id_deterministico_planilha(spreadsheet_id, &linha.fo, &linha.cliente, &linha.dia_bloco);
    let id_tmp = std::mem::replace(&mut res.obra.id, id_det);
    res.obra.spreadsheet_key = Some(chave_canon);
    let agora = agora_utc_iso();
    for (i, np) in linha.notas.iter().enumerate() {
        res.obra.notas.push(Nota {
            id: id_item_planilha(&res.obra.id, "nota", i),
            tipo: match np.tipo {
                TipoNotaPlanilha::Nota => TipoNota::Nota,
                TipoNotaPlanilha::SolicitarCliente => TipoNota::SolicitarCliente,
                TipoNotaPlanilha::Alerta => TipoNota::Alerta,
            },
            origem: OrigemNota::Obra,
            texto: np.texto.clone(),
            desenho: None,
            midia: None,
            drive_midia_file_id: None,
            ordem: 0,
            criada_em: agora.clone(),
            atualizado_em: agora.clone(),
            atualizado_por: estado.aparelho_id.clone(),
            versao: 1,
            sincronizada_versao: 0,
            historico: Vec::new(),
            excluido_em: None,
        });
    }
    preencher_equipamentos_planilha(&mut res.obra, &linha, &estado.aparelho_id, &agora);
    res.obra.link_pasta_planilha = linha.link_pasta_planilha.as_deref().and_then(obra_core::spreadsheet::link_pasta_drive);
    res.obra.planilha = Some(OrigemPlanilhaObra {
        spreadsheet_id: spreadsheet_id.to_string(),
        aba: linha.aba,
        linha: linha.linha_numero,
        importada_em: agora,
    });
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let _ = banco.remover_obra_local(&id_tmp);
    banco
        .salvar_obra(&res.obra, None)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    Ok(res)
}

pub fn listar_agenda_hoje_impl(
    estado: &EstadoApp,
    tecnico_filtro: &str,
    data_hoje: &str,
) -> Result<Vec<Obra>, ErroDesktop> {
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let obras = banco
        .listar_obras()
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
    let tec_low = tecnico_filtro.trim().to_ascii_lowercase();
    let dia_low = data_hoje.trim().to_ascii_lowercase();
    Ok(obras
        .into_iter()
        .filter(|o| {
            o.excluido_em.is_none()
                && (tec_low.is_empty()
                    || o.dados.tecnico.valor.to_ascii_lowercase().contains(&tec_low))
                && (dia_low.is_empty()
                    || o.dados.data_visita.valor.to_ascii_lowercase().contains(&dia_low))
        })
        .collect())
}

/// Fase 3: exporta toda a obra para uma pasta local no PC escolhida pelo usuário,
/// reconstruindo todas as fotos `.jxl` para `.jpg` original e gerando `RESUMO-OBRA.txt`.
/// Nome para copiar `origem` para `pasta` sem sobrescrever um arquivo diferente.
/// Usa só o nome final (sem pastas) e acrescenta " (2)", " (3)"… se preciso.
fn nome_livre(pasta: &Path, nome: &str, origem: &Path) -> Result<String, ErroDesktop> {
    let erro = |e: std::io::Error| ErroDesktop::Arquivo(e.to_string());
    let base = Path::new(nome).file_name().and_then(|n| n.to_str()).unwrap_or("anexo");
    let (raiz, ext) = match base.rsplit_once('.') {
        Some((r, e)) if !r.is_empty() => (r, format!(".{e}")),
        _ => (base, String::new()),
    };
    let conteudo = std::fs::read(origem).map_err(erro)?;
    let mut candidato = base.to_string();
    let mut n = 1;
    loop {
        let destino = pasta.join(&candidato);
        if !destino.exists() || std::fs::read(&destino).map_err(erro)? == conteudo {
            return Ok(candidato);
        }
        n += 1;
        candidato = format!("{raiz} ({n}){ext}");
    }
}

pub fn exportar_pasta_obra_pc_impl(
    estado: &EstadoApp,
    obra_id: &str,
    pasta_destino_raiz: &Path,
) -> Result<RespostaExportacaoPasta, ErroDesktop> {
    let (obra, predio, mut apartamentos) = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
        let predio = crate::building::predio_de(&banco, &obra)?;
        let apartamentos = crate::building::apartamentos_de(&banco, obra_id)?;
        (crate::building::com_heranca(&banco, &obra)?, predio, apartamentos)
    };
    let itens_checklist = lista_checklist(&estado.garantir_config()?);

    let pasta_obra = pasta_destino_raiz.join(match &predio {
        Some(p) => normalizar_nome_pasta(None, None, &format!("{} - {}", p.dados.nome.valor, obra.dados.nome.valor)).nome,
        None => normalizar_nome_pasta(Some(&obra.dados.fo.valor), Some(&obra.dados.cliente.valor), &obra.dados.nome.valor).nome,
    });
    let nome = match &predio {
        Some(p) => format!("{} · {}", p.dados.nome.valor, obra.dados.nome.valor),
        None => obra.dados.nome.valor.clone(),
    };
    let (mut fotos_exportadas, mut arquivos_totais) = exportar_uma_obra(estado, &obra, &nome, &pasta_obra, &itens_checklist)?;
    // Prédio: cada apartamento na sua pasta, já com o que herda.
    apartamentos.retain(|a| a.excluido_em.is_none());
    apartamentos.sort_by(|a, b| comparar_apartamentos(&a.dados.nome.valor, &b.dados.nome.valor));
    let mut usadas = std::collections::HashSet::new();
    for apto in &apartamentos {
        let base = normalizar_nome_pasta(None, None, &apto.dados.nome.valor).nome;
        // "R/C" e "R-C" dão o mesmo nome de pasta: o segundo ganha número.
        let pasta = (1..).map(|n| if n == 1 { base.clone() } else { format!("{base} ({n})") }).find(|p| usadas.insert(p.clone())).unwrap_or(base.clone());
        let efetivo = obra_core::rules::building::obra_efetiva(apto, &obra);
        let titulo = format!("{} · {}", obra.dados.nome.valor, apto.dados.nome.valor);
        let (f, a) = exportar_uma_obra(estado, &efetivo, &titulo, &pasta_obra.join(pasta), &itens_checklist)?;
        fotos_exportadas += f;
        arquivos_totais += a;
    }

    Ok(RespostaExportacaoPasta {
        pasta_final: pasta_obra.to_string_lossy().to_string(),
        fotos_exportadas,
        arquivos_totais,
    })
}

/// Copia as mídias e escreve o resumo de uma obra; devolve (fotos, arquivos).
fn exportar_uma_obra(
    estado: &EstadoApp,
    obra: &Obra,
    nome_obra: &str,
    pasta_obra: &Path,
    itens_checklist: &[ItemChecklist],
) -> Result<(usize, usize), ErroDesktop> {
    let pasta_fotos = pasta_obra.join("FOTOS");
    let pasta_acesso = pasta_obra.join("ACESSO A OBRA");
    let pasta_anexos = pasta_obra.join("ANEXOS");
    let pasta_desenhos = pasta_obra.join("DESENHOS");

    std::fs::create_dir_all(&pasta_fotos).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let dir_midia_obra = estado.dir_midia.join(&obra.id);

    let nomes = nomes_das_fotos(obra);
    let mut fotos_exportadas = 0usize;
    let mut arquivos_totais = 0usize;

    for foto in obra.fotos.iter().filter(|f| f.excluido_em.is_none()) {
        let src = dir_midia_obra.join(&foto.arquivo);
        if !src.exists() {
            continue;
        }
        let dados = std::fs::read(&src).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
        let (nome_saida, bytes_saida) = reconstruir_saida_foto(foto, dados, &nomes)?;
        let pasta_desenho = pasta_fotos.with_file_name("DESENHO TÉCNICO");
        let dir_alvo = if foto.contexto == ContextoFoto::DesenhoTecnico {
            std::fs::create_dir_all(&pasta_desenho)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            &pasta_desenho
        } else if foto.contexto == ContextoFoto::AcessoObra {
            std::fs::create_dir_all(&pasta_acesso)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            &pasta_acesso
        } else {
            &pasta_fotos
        };
        std::fs::write(dir_alvo.join(&nome_saida), &bytes_saida)
            .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
        fotos_exportadas += 1;
        arquivos_totais += 1;
    }

    for video in obra.videos_acesso.iter().filter(|v| v.excluido_em.is_none()) {
        let src = dir_midia_obra.join(&video.arquivo);
        if src.exists() {
            std::fs::create_dir_all(&pasta_acesso)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            std::fs::copy(&src, pasta_acesso.join(&video.arquivo))
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            arquivos_totais += 1;
        }
    }

    for anexo in obra.anexos.iter().filter(|a| a.excluido_em.is_none()) {
        let src = dir_midia_obra.join("anexos").join(&anexo.arquivo);
        if src.exists() {
            std::fs::create_dir_all(&pasta_anexos)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            let nome = nome_livre(&pasta_anexos, &anexo.nome_original, &src)?;
            std::fs::copy(&src, pasta_anexos.join(nome))
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            arquivos_totais += 1;
        }
    }

    for nota in obra.notas.iter().filter(|n| n.excluido_em.is_none()) {
        if let Some(ref d) = nota.desenho {
            let src = dir_midia_obra.join("desenhos").join(&d.png);
            if src.exists() {
                std::fs::create_dir_all(&pasta_desenhos)
                    .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                std::fs::copy(&src, pasta_desenhos.join(&d.png))
                    .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                arquivos_totais += 1;
            }
        }
    }

    for nota in obra.notas.iter().filter(|n| n.excluido_em.is_none()) {
        if let Some(ref m) = nota.midia {
            let src = dir_midia_obra.join("notas").join(&m.arquivo);
            if src.exists() {
                let destino = pasta_obra.join("GRAVACOES");
                std::fs::create_dir_all(&destino).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                std::fs::copy(&src, destino.join(&m.arquivo))
                    .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                arquivos_totais += 1;
            }
        }
    }

    let link_loc = obra
        .localizacao
        .capturada
        .as_ref()
        .map(|c| c.link.as_str())
        .or_else(|| obra.localizacao.prevista.as_ref().map(|p| p.link.as_str()))
        .unwrap_or("(sem localização)");

    let mut resumo = String::new();
    resumo.push_str(&format!("OBRA: {nome_obra}\n"));
    resumo.push_str(&format!("FO: {}\n", obra.dados.fo.valor));
    resumo.push_str(&format!("CLIENTE: {}\n", obra.dados.cliente.valor));
    resumo.push_str(&format!("MORADA: {}\n", obra.dados.morada.valor));
    resumo.push_str(&format!("LOCALIZAÇÃO CANÔNICA: {link_loc}\n\n"));
    let itens = obra.itens.linhas_resumo(itens_checklist);
    if !itens.is_empty() {
        resumo.push_str("BANCADA E LOGÍSTICA:\n");
        for linha in itens {
            resumo.push_str(&format!("- {linha}\n"));
        }
        resumo.push('\n');
    }
    resumo.push_str("NOTAS:\n");
    for n in obra.notas.iter().filter(|n| n.excluido_em.is_none()) {
        let origem = if n.origem == OrigemNota::AcessoObra {
            " [Acesso à obra]"
        } else {
            ""
        };
        resumo.push_str(&format!("- [{}]{}: {}\n", n.criada_em, origem, obra_core::rules::rich_text::sem_formato(&n.texto)));
    }
    resumo.push_str("\nEQUIPAMENTOS:\n");
    for eq in obra.equipamentos.iter().filter(|e| e.excluido_em.is_none()) {
        resumo.push_str(&format!(
            "- {} | {} {} | corte: {} cm | {}\n",
            eq.rotulo, eq.marca, eq.modelo, eq.medida_corte, eq.observacao
        ));
    }
    std::fs::write(pasta_obra.join("RESUMO-OBRA.txt"), resumo.as_bytes())
        .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    arquivos_totais += 1;

    Ok((fotos_exportadas, arquivos_totais))
}

#[tauri::command]
pub fn atualizar_conferencia_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    conferencia: Conferencia,
) -> Result<Obra, String> {
    atualizar_conferencia_impl(&estado, &obra_id, conferencia).map_err(err_str)
}

#[tauri::command]
pub fn salvar_nota_desenho_cmd(
    estado: State<'_, EstadoApp>,
    input: NotaDesenhoInput,
) -> Result<Obra, String> {
    salvar_nota_desenho_impl(&estado, input).map_err(err_str)
}

#[tauri::command]
pub fn salvar_nota_midia_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    tipo: TipoNota,
    titulo: String,
    base64: String,
    duracao_ms: u64,
) -> Result<Obra, String> {
    salvar_nota_midia_impl(&estado, &obra_id, tipo, &titulo, &base64, duracao_ms).map_err(err_str)
}

#[tauri::command]
pub fn ler_midia_nota_cmd(estado: State<'_, EstadoApp>, obra_id: String, nota_id: String) -> Result<String, String> {
    ler_midia_nota_impl(&estado, &obra_id, &nota_id).map_err(err_str)
}

#[tauri::command]
pub fn ler_desenho_data_url_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    nome_png: String,
) -> Result<String, String> {
    ler_desenho_data_url_impl(&estado, &obra_id, &nome_png).map_err(err_str)
}

#[tauri::command]
pub fn salvar_logotipo_empresa_cmd(
    estado: State<'_, EstadoApp>,
    caminho: String,
) -> Result<ConfigSincronizada, String> {
    salvar_logotipo_empresa_impl(&estado, Path::new(&caminho)).map_err(err_str)
}

#[tauri::command]
pub fn ler_logotipo_empresa_data_url_cmd(
    estado: State<'_, EstadoApp>,
) -> Result<Option<String>, String> {
    ler_logotipo_empresa_data_url_impl(&estado).map_err(err_str)
}

#[tauri::command]
pub fn importar_linha_planilha_cmd(
    estado: State<'_, EstadoApp>,
    linha: LinhaObraPlanilha,
    spreadsheet_id: String,
) -> Result<RespostaObra, String> {
    importar_linha_planilha_impl(&estado, linha, &spreadsheet_id).map_err(err_str)
}

#[tauri::command]
pub fn listar_agenda_hoje_cmd(
    estado: State<'_, EstadoApp>,
    tecnico_filtro: String,
    data_hoje: String,
) -> Result<Vec<Obra>, String> {
    listar_agenda_hoje_impl(&estado, &tecnico_filtro, &data_hoje).map_err(err_str)
}

#[tauri::command]
pub fn exportar_pasta_obra_pc_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    pasta_destino_raiz: String,
) -> Result<RespostaExportacaoPasta, String> {
    exportar_pasta_obra_pc_impl(&estado, &obra_id, Path::new(&pasta_destino_raiz)).map_err(err_str)
}

#[tauri::command]
pub fn verificar_atualizacao_local_cmd(
    versao_candidata: String,
    sha256_esperado: String,
    caminho_pacote: String,
) -> Result<ResultadoValidacaoAtualizacao, String> {
    let bytes = std::fs::read(&caminho_pacote)
        .map_err(|e| format!("Falha ao ler pacote de atualização: {e}"))?;
    Ok(validar_atualizacao_segura(
        VERSAO_APP,
        &versao_candidata,
        &sha256_esperado,
        &bytes,
    ))
}

#[tauri::command]
pub async fn verificar_atualizacao_remota_cmd(
    estado: State<'_, EstadoApp>,
) -> Result<EstadoVerificacaoAtualizacao, String> {
    verificar_atualizacao_remota(VERSAO_APP, estado.eh_portatil).await
}

#[tauri::command]
pub async fn baixar_e_aplicar_atualizacao_cmd(
    estado: State<'_, EstadoApp>,
    versao_candidata: String,
    url_asset: String,
    nome_asset: String,
    sha256_esperado: String,
) -> Result<ResultadoAplicacaoAtualizacao, String> {
    baixar_e_aplicar_atualizacao(
        VERSAO_APP,
        &versao_candidata,
        &url_asset,
        &nome_asset,
        &sha256_esperado,
        estado.eh_portatil,
        &estado.dir_dados,
    )
    .await
}

#[tauri::command]
pub fn responder_item_obra_cmd(estado: State<'_, EstadoApp>, obra_id: String, item_id: String, resposta: Resposta) -> Result<Obra, String> {
    responder_item_obra_impl(&estado, &obra_id, &item_id, resposta).map_err(err_str)
}

#[tauri::command]
pub fn adicionar_item_checklist_cmd(estado: State<'_, EstadoApp>, rotulo: String, grupo: String, tipo: String) -> Result<Vec<ItemChecklist>, String> {
    adicionar_item_checklist_impl(&estado, &rotulo, &grupo, &tipo).map_err(err_str)
}

#[tauri::command]
pub fn editar_item_checklist_cmd(estado: State<'_, EstadoApp>, id: String, rotulo: String, grupo: String) -> Result<Vec<ItemChecklist>, String> {
    editar_item_checklist_impl(&estado, &id, &rotulo, &grupo).map_err(err_str)
}

#[tauri::command]
pub fn excluir_item_checklist_cmd(estado: State<'_, EstadoApp>, id: String) -> Result<Vec<ItemChecklist>, String> {
    excluir_item_checklist_impl(&estado, &id).map_err(err_str)
}

#[tauri::command]
pub fn restaurar_itens_checklist_cmd(estado: State<'_, EstadoApp>) -> Result<Vec<ItemChecklist>, String> {
    restaurar_itens_checklist_impl(&estado).map_err(err_str)
}

#[tauri::command]
pub fn enviar_fotos_equipamento_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    equipamento_id: String,
    caminhos: Vec<String>,
) -> Result<RespostaUploadArquivos, String> {
    enviar_fotos_equipamento_impl(&estado, &obra_id, &equipamento_id, caminhos).map_err(err_str)
}

pub fn reordenar_notas_impl(
    estado: &EstadoApp,
    obra_id: &str,
    nota_ids: &[String],
) -> Result<Obra, ErroDesktop> {
    let agora = agora_utc_iso();
    let obra = {
        let banco = estado
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let mut obra = banco
            .ler_obra(obra_id)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
            .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;

        let posicoes: HashMap<&str, usize> = nota_ids
            .iter()
            .enumerate()
            .map(|(i, id)| (id.as_str(), i))
            .collect();
        let base_extra = nota_ids.len();
        let mut extra_idx = 0usize;
        for n in &mut obra.notas {
            if n.excluido_em.is_some() {
                continue;
            }
            let nova_ordem = match posicoes.get(n.id.as_str()) {
                Some(&idx) => idx as i32,
                None => {
                    let o = (base_extra + extra_idx) as i32;
                    extra_idx += 1;
                    o
                }
            };
            if n.ordem != nova_ordem {
                n.ordem = nova_ordem;
                n.atualizado_em = agora.clone();
                n.atualizado_por = estado.aparelho_id.clone();
                n.versao += 1;
            }
        }
        obra.notas.sort_by(|a, b| {
            a.ordem
                .cmp(&b.ordem)
                .then_with(|| a.criada_em.cmp(&b.criada_em))
                .then_with(|| a.id.cmp(&b.id))
        });
        registrar_edicao_obra(&mut obra, &estado.aparelho_id, &agora);
        banco
            .salvar_obra(&obra, None)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        obra
    };
    let _ = estado.reconstruir_indice_local()?;
    Ok(obra)
}

#[tauri::command]
pub fn reordenar_notas_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    nota_ids: Vec<String>,
) -> Result<Obra, String> {
    reordenar_notas_impl(&estado, &obra_id, &nota_ids).map_err(err_str)
}

pub fn ler_video_acesso_impl(
    estado: &EstadoApp,
    obra_id: &str,
    video_id: &str,
) -> Result<String, ErroDesktop> {
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let obra = banco
        .ler_obra(obra_id)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
    let video = obra
        .videos_acesso
        .iter()
        .find(|v| v.id == video_id && v.excluido_em.is_none())
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Vídeo não encontrado.".into()))?;
    let arq = Path::new(&video.arquivo)
        .file_name()
        .and_then(|n| n.to_str())
        .ok_or_else(|| ErroDesktop::Validacao("Nome de vídeo inválido.".into()))?;
    let caminho = estado.dir_midia.join(&obra.id).join(arq);
    let bytes = std::fs::read(&caminho).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    let ext = arq.rsplit('.').next().unwrap_or("mp4").to_ascii_lowercase();
    let mime = match ext.as_str() {
        "webm" => "video/webm",
        "mov" => "video/quicktime",
        _ => "video/mp4",
    };
    Ok(format!("data:{mime};base64,{}", BASE64.encode(bytes)))
}

#[tauri::command]
pub fn ler_video_acesso_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    video_id: String,
) -> Result<String, String> {
    ler_video_acesso_impl(&estado, &obra_id, &video_id).map_err(err_str)
}

fn resolver_arquivo_original_temp(
    estado: &EstadoApp,
    obra_id: &str,
    tipo: &str,
    item_id: &str,
) -> Result<(PathBuf, bool), ErroDesktop> {
    let banco = estado
        .banco
        .lock()
        .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
    let obra = banco
        .ler_obra(obra_id)
        .map_err(|e| ErroDesktop::Banco(e.to_string()))?
        .ok_or_else(|| ErroDesktop::NaoEncontrado("Obra não encontrada.".into()))?;
    let dir_obra = estado.dir_midia.join(&obra.id);

    match tipo {
        "photo" => {
            let foto = obra
                .fotos
                .iter()
                .find(|f| f.id == item_id && f.excluido_em.is_none())
                .ok_or_else(|| ErroDesktop::NaoEncontrado("Foto não encontrada.".into()))?;
            let orig = dir_obra.join(&foto.arquivo);
            let dados = std::fs::read(&orig).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            if foto.formato == "jxl" {
                let jpeg = jxl_para_jpeg_original(&dados).map_err(|e| ErroDesktop::Midia(e.to_string()))?;
                let tmp = std::env::temp_dir().join(format!("obra_clip_{}.jpg", novo_id_v7()));
                std::fs::write(&tmp, jpeg).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
                Ok((tmp, true))
            } else {
                Ok((orig, false))
            }
        }
        "video" => {
            let video = obra
                .videos_acesso
                .iter()
                .find(|v| v.id == item_id && v.excluido_em.is_none())
                .ok_or_else(|| ErroDesktop::NaoEncontrado("Vídeo não encontrado.".into()))?;
            let arq = Path::new(&video.arquivo)
                .file_name()
                .and_then(|n| n.to_str())
                .ok_or_else(|| ErroDesktop::Validacao("Nome de vídeo inválido.".into()))?;
            let orig = dir_obra.join(arq);
            if !orig.is_file() {
                return Err(ErroDesktop::Arquivo("Arquivo de vídeo não encontrado localmente.".into()));
            }
            Ok((orig, false))
        }
        "attachment" => {
            let anexo = obra
                .anexos
                .iter()
                .find(|a| a.id == item_id && a.excluido_em.is_none())
                .ok_or_else(|| ErroDesktop::NaoEncontrado("Anexo não encontrado.".into()))?;
            // O nome vem do banco, mas só vale se for um nome simples (sem pasta).
            if Path::new(&anexo.arquivo).file_name().and_then(|n| n.to_str()) != Some(anexo.arquivo.as_str()) {
                return Err(ErroDesktop::Validacao("Nome de anexo inválido.".into()));
            }
            let orig = dir_obra.join("anexos").join(&anexo.arquivo);
            if !orig.is_file() {
                return Err(ErroDesktop::Arquivo("O PDF ainda não está neste PC. Aguarde a sincronização.".into()));
            }
            Ok((orig, false))
        }
        _ => Err(ErroDesktop::Validacao("Tipo de arquivo inválido.".into())),
    }
}

/// Roda um script do PowerShell sem abrir janela de console (CREATE_NO_WINDOW) e diz se deu certo.
#[cfg(target_os = "windows")]
pub(crate) fn powershell_oculto(script: &str, sta: bool, envs: &[(&str, &std::ffi::OsStr)]) -> Result<bool, ErroDesktop> {
    use std::os::windows::process::CommandExt;
    const CREATE_NO_WINDOW: u32 = 0x0800_0000;
    let mut cmd = std::process::Command::new("powershell.exe");
    cmd.args(["-NoProfile", "-NonInteractive"]);
    if sta {
        cmd.arg("-STA");
    }
    cmd.args(["-Command", script]).creation_flags(CREATE_NO_WINDOW);
    for (k, v) in envs {
        cmd.env(k, v);
    }
    let status = cmd.status().map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    Ok(status.success())
}

/// Copia o original para a área de transferência. Roda fora da thread da janela (ver o comando),
/// então a interface não trava enquanto o PowerShell carrega.
pub fn copiar_arquivo_clipboard_impl(
    estado: &EstadoApp,
    obra_id: &str,
    tipo: &str,
    item_id: &str,
) -> Result<(), ErroDesktop> {
    let (caminho, apagar_tmp) = resolver_arquivo_original_temp(estado, obra_id, tipo, item_id)?;
    copiar_caminho_clipboard(&caminho, apagar_tmp, tipo == "photo")
}

fn copiar_caminho_clipboard(caminho: &Path, apagar_tmp: bool, eh_foto: bool) -> Result<(), ErroDesktop> {
    #[cfg(target_os = "windows")]
    {
        let script = if eh_foto {
            "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; $img = [System.Drawing.Image]::FromFile($env:OBRA_CLIP_PATH); try { [System.Windows.Forms.Clipboard]::SetImage($img) } finally { $img.Dispose() }"
        } else {
            "Add-Type -AssemblyName System.Windows.Forms; $sc = New-Object System.Collections.Specialized.StringCollection; $null = $sc.Add($env:OBRA_CLIP_PATH); [System.Windows.Forms.Clipboard]::SetFileDropList($sc)"
        };
        let ok = powershell_oculto(script, true, &[("OBRA_CLIP_PATH", caminho.as_os_str())]);
        if apagar_tmp {
            let _ = std::fs::remove_file(caminho);
        }
        if !ok? {
            return Err(ErroDesktop::Arquivo("Não foi possível copiar para a área de transferência.".into()));
        }
        Ok(())
    }
    #[cfg(not(target_os = "windows"))]
    {
        let _ = (caminho, apagar_tmp, eh_foto);
        Err(ErroDesktop::Validacao("Cópia de arquivo disponível apenas no Windows.".into()))
    }
}

#[tauri::command]
pub async fn copiar_arquivo_clipboard_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    tipo: String,
    item_id: String,
) -> Result<(), String> {
    // Comando assíncrono: a parte lenta (PowerShell) vai para uma thread de trabalho.
    let (caminho, apagar_tmp) = resolver_arquivo_original_temp(&estado, &obra_id, &tipo, &item_id).map_err(err_str)?;
    let eh_foto = tipo == "photo";
    tauri::async_runtime::spawn_blocking(move || copiar_caminho_clipboard(&caminho, apagar_tmp, eh_foto))
        .await
        .map_err(|e| e.to_string())?
        .map_err(err_str)
}

/// Copia o vídeo original para a pasta escolhida, sem sobrescrever (acrescenta " (2)", " (3)"...).
pub fn exportar_video_impl(estado: &EstadoApp, obra_id: &str, video_id: &str, destino: &Path) -> Result<PathBuf, ErroDesktop> {
    exportar_original_impl(estado, obra_id, "video", video_id, destino)
}

/// Copia o PDF original para a pasta escolhida, com o nome com que foi anexado.
pub fn exportar_anexo_impl(estado: &EstadoApp, obra_id: &str, anexo_id: &str, destino: &Path) -> Result<PathBuf, ErroDesktop> {
    exportar_original_impl(estado, obra_id, "attachment", anexo_id, destino)
}

/// Nome do anexo como a pessoa o conhece, sem caracteres proibidos no Windows; se não servir, o do arquivo.
fn nome_amigavel_anexo(estado: &EstadoApp, obra_id: &str, anexo_id: &str) -> Option<String> {
    let banco = estado.banco.lock().ok()?;
    let obra = banco.ler_obra(obra_id).ok()??;
    let a = obra.anexos.iter().find(|a| a.id == anexo_id)?;
    let limpo: String = a
        .nome_original
        .chars()
        .map(|c| if c.is_control() || "\\/:*?\"<>|".contains(c) { '-' } else { c })
        .collect::<String>()
        .trim()
        .trim_matches('.')
        .chars()
        .take(120)
        .collect();
    let limpo = limpo.trim().to_string();
    if limpo.is_empty() { return None; }
    Some(if limpo.to_ascii_lowercase().ends_with(".pdf") { limpo } else { format!("{limpo}.pdf") })
}

fn exportar_original_impl(estado: &EstadoApp, obra_id: &str, tipo: &str, item_id: &str, destino: &Path) -> Result<PathBuf, ErroDesktop> {
    if !destino.is_dir() {
        return Err(ErroDesktop::Validacao("Pasta de destino inválida.".into()));
    }
    let (orig, _) = resolver_arquivo_original_temp(estado, obra_id, tipo, item_id)?;
    let nome_arquivo = orig
        .file_name()
        .and_then(|n| n.to_str())
        .ok_or_else(|| ErroDesktop::Validacao("Nome de arquivo inválido.".into()))?
        .to_string();
    let nome = if tipo == "attachment" { nome_amigavel_anexo(estado, obra_id, item_id).unwrap_or(nome_arquivo) } else { nome_arquivo };
    let (base, ext) = match nome.rsplit_once('.') {
        Some((b, e)) => (b.to_string(), format!(".{e}")),
        None => (nome.clone(), String::new()),
    };
    let mut alvo = destino.join(&nome);
    let mut n = 2;
    while alvo.exists() {
        alvo = destino.join(format!("{base} ({n}){ext}"));
        n += 1;
    }
    std::fs::copy(&orig, &alvo).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
    Ok(alvo)
}

#[tauri::command]
pub fn exportar_anexo_cmd(estado: State<'_, EstadoApp>, obra_id: String, anexo_id: String, destino: String) -> Result<String, String> {
    exportar_anexo_impl(&estado, &obra_id, &anexo_id, Path::new(&destino))
        .map(|p| p.to_string_lossy().to_string())
        .map_err(err_str)
}

/// Abre o PDF no leitor padrão do sistema. O caminho vem do banco, nunca da tela.
#[tauri::command]
pub fn abrir_anexo_cmd(estado: State<'_, EstadoApp>, obra_id: String, anexo_id: String) -> Result<(), String> {
    let (caminho, _) = resolver_arquivo_original_temp(&estado, &obra_id, "attachment", &anexo_id).map_err(err_str)?;
    open::that_detached(&caminho).map_err(|e| format!("Não foi possível abrir o PDF: {e}"))
}

#[tauri::command]
pub fn exportar_video_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    video_id: String,
    destino: String,
) -> Result<String, String> {
    exportar_video_impl(&estado, &obra_id, &video_id, Path::new(&destino))
        .map(|p| p.to_string_lossy().to_string())
        .map_err(err_str)
}

pub fn compartilhar_arquivo_windows_impl(
    estado: &EstadoApp,
    obra_id: &str,
    tipo: &str,
    item_id: &str,
    hwnd: Option<isize>,
) -> Result<(), ErroDesktop> {
    let (caminho, _tmp) = resolver_arquivo_original_temp(estado, obra_id, tipo, item_id)?;
    #[cfg(target_os = "windows")]
    {
        let mut compartilhou = false;
        if let Some(h) = hwnd.filter(|&v| v != 0) {
            let script = r#"
Add-Type -TypeDefinition @"
using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using Windows.ApplicationModel.DataTransfer;
using Windows.Storage;

public static class WinShare {
    [ComImport, Guid("3A3DCD6C-3EAB-43DC-BCDE-45671CE800C8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IDataTransferManagerInterop {
        IntPtr GetForWindow(IntPtr appWindow, [In] ref Guid riid);
        void ShowShareUIForWindow(IntPtr appWindow);
    }

    public static void Share(long hwndVal, string filePath) {
        IntPtr hwnd = new IntPtr(hwndVal);
        var iid = new Guid("a5caee9b-8708-49d1-8d36-67d25a8da00c");
        var interop = (IDataTransferManagerInterop)System.Runtime.InteropServices.WindowsRuntime.WindowsRuntimeMarshal.GetActivationFactory(typeof(DataTransferManager));
        IntPtr dtmPtr = interop.GetForWindow(hwnd, ref iid);
        var dtm = (DataTransferManager)Marshal.GetObjectForIUnknown(dtmPtr);
        dtm.DataRequested += (s, args) => {
            var def = args.Request.GetDeferral();
            try {
                var sf = StorageFile.GetFileFromPathAsync(filePath).AsTask().GetAwaiter().GetResult();
                args.Request.Data.Properties.Title = sf.Name;
                args.Request.Data.SetStorageItems(new List<IStorageItem> { sf });
            } finally {
                def.Complete();
            }
        };
        interop.ShowShareUIForWindow(hwnd);
    }
}
"@ -ReferencedAssemblies @("System.Runtime.WindowsRuntime")
[WinShare]::Share([long]$env:OBRA_HWND, $env:OBRA_SHARE_PATH)
"#;
            let hwnd_txt = h.to_string();
            if let Ok(ok) = powershell_oculto(
                script,
                true,
                &[("OBRA_HWND", std::ffi::OsStr::new(&hwnd_txt)), ("OBRA_SHARE_PATH", caminho.as_os_str())],
            ) {
                compartilhou = ok;
            }
        }
        if !compartilhou {
            let _ = std::process::Command::new("explorer.exe")
                .arg(format!("/select,{}", caminho.display()))
                .spawn();
        }
        Ok(())
    }
    #[cfg(not(target_os = "windows"))]
    {
        let _ = (caminho, hwnd);
        Ok(())
    }
}

// Fora da thread da janela: o PowerShell demora a carregar e não deve travar a interface.
#[tauri::command(async)]
pub fn compartilhar_arquivo_windows_cmd(
    window: tauri::WebviewWindow,
    estado: State<'_, EstadoApp>,
    obra_id: String,
    tipo: String,
    item_id: String,
) -> Result<(), String> {
    #[cfg(target_os = "windows")]
    let hwnd = window.hwnd().ok().map(|h| h.0 as isize);
    #[cfg(not(target_os = "windows"))]
    let hwnd: Option<isize> = {
        let _ = window;
        None
    };
    compartilhar_arquivo_windows_impl(&estado, &obra_id, &tipo, &item_id, hwnd).map_err(err_str)
}

pub fn imprimir_arquivo_windows_impl(
    estado: &EstadoApp,
    obra_id: &str,
    tipo: &str,
    item_id: &str,
) -> Result<(), ErroDesktop> {
    if tipo != "photo" {
        return Err(ErroDesktop::Validacao("Impressão direta suportada apenas para fotos.".into()));
    }
    let (caminho, _tmp) = resolver_arquivo_original_temp(estado, obra_id, "photo", item_id)?;
    #[cfg(target_os = "windows")]
    {
        let ok = powershell_oculto(
            "Start-Process -FilePath $env:OBRA_PRINT_PATH -Verb Print",
            false,
            &[("OBRA_PRINT_PATH", caminho.as_os_str())],
        )?;
        if !ok {
            return Err(ErroDesktop::Arquivo("Não foi possível enviar para impressão.".into()));
        }
        Ok(())
    }
    #[cfg(not(target_os = "windows"))]
    {
        let _ = caminho;
        Ok(())
    }
}

// Fora da thread da janela: o PowerShell demora a carregar e não deve travar a interface.
#[tauri::command(async)]
pub fn imprimir_arquivo_windows_cmd(
    estado: State<'_, EstadoApp>,
    obra_id: String,
    tipo: String,
    item_id: String,
) -> Result<(), String> {
    imprimir_arquivo_windows_impl(&estado, &obra_id, &tipo, &item_id).map_err(err_str)
}
