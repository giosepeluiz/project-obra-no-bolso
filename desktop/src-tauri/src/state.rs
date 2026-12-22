//! Estado compartilhado do aplicativo desktop (`BancoLocal`, diretórios de mídia/dados,
//! suporte automático a modo portátil e configuração padrão).

use std::path::{Path, PathBuf};
use std::sync::Mutex;

use directories::ProjectDirs;
use obra_core::database::BancoLocal;
use obra_core::model::{
    agora_utc_iso, novo_id_v7, ChaveConfig, ConfigSincronizada, IndiceGeral, ESQUEMA_ATUAL,
};
use obra_core::rules::job::categorias_iniciais;
use obra_core::sync::reconstruir_indice;
use thiserror::Error;

#[derive(Debug, Error)]
pub enum ErroDesktop {
    #[error("Erro no banco local: {0}")]
    Banco(String),
    #[error("Erro de arquivo ou diretório: {0}")]
    Arquivo(String),
    #[error("Item não encontrado: {0}")]
    NaoEncontrado(String),
    #[error("Validação recusada: {0}")]
    Validacao(String),
    #[error("Erro ao processar mídia: {0}")]
    Midia(String),
}

pub struct EstadoApp {
    pub banco: Mutex<BancoLocal>,
    pub dir_dados: PathBuf,
    pub dir_midia: PathBuf,
    pub eh_portatil: bool,
    pub aparelho_id: String,
}

impl EstadoApp {
    /// Inicializa o estado usando modo portátil (se houver `data/` ou `.portable` ao lado do executável)
    /// ou a pasta padrão do usuário no sistema (`%LOCALAPPDATA%\ObraNoBolso` no Windows).
    pub fn inicializar_padrao() -> Result<Self, ErroDesktop> {
        let (dir_dados, eh_portatil) = detectar_diretorio_dados()?;
        Self::abrir_em(&dir_dados, eh_portatil)
    }

    pub fn abrir_em(dir_dados: &Path, eh_portatil: bool) -> Result<Self, ErroDesktop> {
        std::fs::create_dir_all(dir_dados).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
        let dir_midia = dir_dados.join("midia");
        std::fs::create_dir_all(&dir_midia).map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;

        let db_path = dir_dados.join("obra_no_bolso.db");
        let banco = BancoLocal::abrir(&db_path).map_err(|e| ErroDesktop::Banco(e.to_string()))?;

        let aparelho_path = dir_dados.join("aparelho_id.txt");
        let aparelho_id = if aparelho_path.exists() {
            std::fs::read_to_string(&aparelho_path)
                .map(|s| s.trim().to_string())
                .ok()
                .filter(|s| !s.is_empty())
                .unwrap_or_else(novo_id_v7)
        } else {
            let novo = format!("pc-{}", novo_id_v7());
            std::fs::write(&aparelho_path, &novo)
                .map_err(|e| ErroDesktop::Arquivo(e.to_string()))?;
            novo
        };

        let estado = Self {
            banco: Mutex::new(banco),
            dir_dados: dir_dados.to_path_buf(),
            dir_midia,
            eh_portatil,
            aparelho_id,
        };
        let _ = estado.garantir_config()?;
        Ok(estado)
    }

    pub fn garantir_config(&self) -> Result<ConfigSincronizada, ErroDesktop> {
        let banco = self
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        if let Some(cfg) = banco
            .ler_config()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?
        {
            return Ok(cfg);
        }

        let agora = agora_utc_iso();
        let cfg = config_padrao_inicial(&self.aparelho_id, &agora);
        banco
            .salvar_config(&cfg, &agora)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        Ok(cfg)
    }

    pub fn reconstruir_indice_local(&self) -> Result<IndiceGeral, ErroDesktop> {
        let banco = self
            .banco
            .lock()
            .map_err(|_| ErroDesktop::Banco("Falha ao travar banco".into()))?;
        let obras = banco
            .listar_obras()
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        let pares: Vec<_> = obras.into_iter().map(|o| (o, None)).collect();
        let indice = reconstruir_indice(&pares);
        banco
            .salvar_indice(&indice)
            .map_err(|e| ErroDesktop::Banco(e.to_string()))?;
        Ok(indice)
    }
}

pub fn config_padrao_inicial(aparelho_id: &str, agora: &str) -> ConfigSincronizada {
    ConfigSincronizada {
        esquema: ESQUEMA_ATUAL,
        tema: ChaveConfig::nova("sistema".into(), aparelho_id, agora),
        fonte: ChaveConfig::nova("medio".into(), aparelho_id, agora),
        idioma: ChaveConfig::nova("pt-BR".into(), aparelho_id, agora),
        idioma_pastas: ChaveConfig::nova("pt-PT".into(), aparelho_id, agora),
        logotipo: ChaveConfig::nova(None, aparelho_id, agora),
        logotipo_canto: ChaveConfig::nova("superior_direito".into(), aparelho_id, agora),
        jpeg_xl: ChaveConfig::nova(true, aparelho_id, agora),
        dados_moveis: ChaveConfig::nova(true, aparelho_id, agora),
        animacoes: None,
        tecnico_agenda: ChaveConfig::nova(String::new(), aparelho_id, agora),
        planilhas: ChaveConfig::nova(Vec::new(), aparelho_id, agora),
        nome_raiz: ChaveConfig::nova("OBRA NO BOLSO".into(), aparelho_id, agora),
        itens_checklist: None,
        tecnicos: None,
        rotulo_fo: None,
        itens_conferencia: None,
        intervalo_sincronia_min: None,
        intervalo_base_min: None,
        dias_arquivo: None,
        ordem_apartamentos: None,
        categorias_equipamento: ChaveConfig::nova(
            categorias_iniciais(aparelho_id, agora),
            aparelho_id,
            agora,
        ),
    }
}

fn detectar_diretorio_dados() -> Result<(PathBuf, bool), ErroDesktop> {
    if let Ok(exe) = std::env::current_exe() {
        if let Some(dir_exe) = exe.parent() {
            let marca_portatil = dir_exe.join(".portable");
            let data_vizinho = dir_exe.join("data");
            if marca_portatil.exists() || data_vizinho.exists() {
                return Ok((data_vizinho, true));
            }
        }
    }

    let proj = ProjectDirs::from("de", "arqueirover", "ObraNoBolso")
        .ok_or_else(|| ErroDesktop::Arquivo("Não foi possível localizar o diretório de dados do usuário.".into()))?;
    Ok((proj.data_local_dir().to_path_buf(), false))
}
