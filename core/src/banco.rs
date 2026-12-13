//! Banco SQLite local em modo WAL (`especificacao/03-DADOS.md` §8, `PADROES.md` §15),
//! com migrações versionadas, backup automático pré-migração, consultas 100% parametrizadas,
//! modo 100% local (sem conta Google obrigatória) e exportação/importação/limpeza segura.

use std::path::Path;

use rusqlite::{params, Connection, OptionalExtension};
use serde::{Deserialize, Serialize};
use thiserror::Error;

use crate::modelo::{
    agora_utc_iso, ConfigSincronizada, IndiceGeral, IndiceLixeira, Obra, ESQUEMA_ATUAL,
};
use crate::sincronia::merge_config;

pub const VERSAO_BANCO_ATUAL: u32 = 2;

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ErroBanco {
    #[error("Erro no SQLite: {0}")]
    Sqlite(String),
    #[error("Erro de arquivo ou backup: {0}")]
    Arquivo(String),
    #[error("Existem {0} itens pendentes de envio na fila. Conclua ou aguarde o envio antes de apagar os dados locais.")]
    PendenciasNaFila(usize),
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PacoteExportacaoLocal {
    pub esquema: u32,
    pub exportado_em: String,
    pub indice: Option<IndiceGeral>,
    pub config: Option<ConfigSincronizada>,
    pub obras: Vec<Obra>,
}

pub struct BancoLocal {
    conn: Connection,
}

impl BancoLocal {
    /// Abre o banco SQLite em modo WAL com chaves estrangeiras ligadas,
    /// criando backup automático antes de aplicar migrações se já existir em disco.
    pub fn abrir(caminho_db: &Path) -> Result<Self, ErroBanco> {
        if caminho_db.exists() {
            let mut backup_nome = caminho_db.as_os_str().to_os_string();
            backup_nome.push(".bak");
            let backup_path = Path::new(&backup_nome);
            if !backup_path.exists() {
                std::fs::copy(caminho_db, backup_path)
                    .map_err(|e| ErroBanco::Arquivo(e.to_string()))?;
            }
        } else if let Some(parent) = caminho_db.parent() {
            std::fs::create_dir_all(parent).map_err(|e| ErroBanco::Arquivo(e.to_string()))?;
        }

        let conn = Connection::open(caminho_db).map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        conn.pragma_update(None, "journal_mode", "WAL")
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        conn.pragma_update(None, "foreign_keys", "ON")
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;

        let banco = Self { conn };
        banco.migrar()?;
        Ok(banco)
    }

    pub fn conexao(&self) -> &Connection {
        &self.conn
    }

    fn migrar(&self) -> Result<(), ErroBanco> {
        let versao_atual: u32 = self
            .conn
            .pragma_query_value(None, "user_version", |row| row.get(0))
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;

        if versao_atual < 1 {
            self.conn
                .execute_batch(
                    "BEGIN;
                    CREATE TABLE IF NOT EXISTS fila_envio (
                        id TEXT PRIMARY KEY,
                        tipo TEXT NOT NULL,
                        obra_id TEXT NOT NULL,
                        item_id TEXT NOT NULL UNIQUE,
                        nome_arquivo TEXT NOT NULL,
                        pasta_drive_id TEXT NOT NULL,
                        caminho_local TEXT NOT NULL,
                        estado TEXT NOT NULL,
                        md5_hex TEXT NOT NULL,
                        sha256_hex TEXT NOT NULL,
                        tamanho_bytes INTEGER NOT NULL,
                        sessao_upload TEXT,
                        deslocamento INTEGER NOT NULL DEFAULT 0,
                        file_id_drive TEXT,
                        tentativas INTEGER NOT NULL DEFAULT 0,
                        ultimo_erro TEXT,
                        criado_em TEXT NOT NULL,
                        atualizado_em TEXT NOT NULL
                    );
                    CREATE TABLE IF NOT EXISTS obra_cache (
                        obra_id TEXT PRIMARY KEY,
                        json TEXT NOT NULL,
                        head_revision_id TEXT,
                        atualizado_em TEXT NOT NULL
                    );
                    CREATE TABLE IF NOT EXISTS indice_cache (
                        id INTEGER PRIMARY KEY CHECK (id = 1),
                        json TEXT NOT NULL,
                        atualizado_em TEXT NOT NULL
                    );
                    CREATE TABLE IF NOT EXISTS config_local (
                        id INTEGER PRIMARY KEY CHECK (id = 1),
                        json TEXT NOT NULL,
                        atualizado_em TEXT NOT NULL
                    );
                    CREATE TABLE IF NOT EXISTS rascunho_edicao (
                        id TEXT PRIMARY KEY,
                        obra_id TEXT NOT NULL,
                        item_id TEXT NOT NULL,
                        campo TEXT NOT NULL,
                        valor_antes TEXT NOT NULL,
                        valor_depois TEXT NOT NULL,
                        criado_em TEXT NOT NULL
                    );
                    CREATE TABLE IF NOT EXISTS planilha_cache (
                        spreadsheet_id TEXT NOT NULL,
                        aba TEXT NOT NULL,
                        json TEXT NOT NULL,
                        lida_em TEXT NOT NULL,
                        PRIMARY KEY (spreadsheet_id, aba)
                    );
                    CREATE TABLE IF NOT EXISTS sincronia_estado (
                        id INTEGER PRIMARY KEY CHECK (id = 1),
                        changes_page_token TEXT,
                        desvio_relogio_ms INTEGER NOT NULL DEFAULT 0,
                        ultima_sincronia_em TEXT,
                        conta_google_email TEXT,
                        pasta_raiz_id TEXT
                    );
                    PRAGMA user_version = 1;
                    COMMIT;",
                )
                .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        }
        if versao_atual < 2 {
            self.conn
                .execute_batch(
                    "BEGIN;
                    CREATE TABLE IF NOT EXISTS lixeira_cache (
                        id INTEGER PRIMARY KEY CHECK (id = 1),
                        json TEXT NOT NULL,
                        atualizado_em TEXT NOT NULL
                    );
                    PRAGMA user_version = 2;
                    COMMIT;",
                )
                .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        }
        Ok(())
    }

    pub fn salvar_obra(&self, obra: &Obra, head_revision_id: Option<&str>) -> Result<(), ErroBanco> {
        let json = serde_json::to_string(obra).map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        self.conn
            .execute(
                "INSERT INTO obra_cache (obra_id, json, head_revision_id, atualizado_em)
                 VALUES (?1, ?2, ?3, ?4)
                 ON CONFLICT(obra_id) DO UPDATE SET
                   json = excluded.json,
                   head_revision_id = COALESCE(excluded.head_revision_id, obra_cache.head_revision_id),
                   atualizado_em = excluded.atualizado_em",
                params![obra.id, json, head_revision_id, obra.atualizado_em],
            )
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        Ok(())
    }

    pub fn ler_obra(&self, obra_id: &str) -> Result<Option<Obra>, ErroBanco> {
        let json: Option<String> = self
            .conn
            .query_row(
                "SELECT json FROM obra_cache WHERE obra_id = ?1",
                params![obra_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        match json {
            Some(j) => serde_json::from_str(&j)
                .map(Some)
                .map_err(|e| ErroBanco::Sqlite(e.to_string())),
            None => Ok(None),
        }
    }

    pub fn listar_obras(&self) -> Result<Vec<Obra>, ErroBanco> {
        let mut stmt = self
            .conn
            .prepare("SELECT json FROM obra_cache ORDER BY atualizado_em DESC")
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        let rows = stmt
            .query_map([], |r| r.get::<_, String>(0))
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;

        let mut obras = Vec::new();
        for item in rows {
            let json = item.map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
            if let Ok(obra) = serde_json::from_str::<Obra>(&json) {
                obras.push(obra);
            }
        }
        Ok(obras)
    }

    pub fn salvar_config(&self, cfg: &ConfigSincronizada, agora: &str) -> Result<(), ErroBanco> {
        let json = serde_json::to_string(cfg).map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        self.conn
            .execute(
                "INSERT INTO config_local (id, json, atualizado_em) VALUES (1, ?1, ?2)
                 ON CONFLICT(id) DO UPDATE SET json = excluded.json, atualizado_em = excluded.atualizado_em",
                params![json, agora],
            )
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        Ok(())
    }

    pub fn ler_config(&self) -> Result<Option<ConfigSincronizada>, ErroBanco> {
        let json: Option<String> = self
            .conn
            .query_row("SELECT json FROM config_local WHERE id = 1", [], |r| r.get(0))
            .optional()
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        match json {
            Some(j) => serde_json::from_str(&j)
                .map(Some)
                .map_err(|e| ErroBanco::Sqlite(e.to_string())),
            None => Ok(None),
        }
    }

    pub fn salvar_indice(&self, indice: &IndiceGeral) -> Result<(), ErroBanco> {
        let json = serde_json::to_string(indice).map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        self.conn
            .execute(
                "INSERT INTO indice_cache (id, json, atualizado_em) VALUES (1, ?1, ?2)
                 ON CONFLICT(id) DO UPDATE SET json = excluded.json, atualizado_em = excluded.atualizado_em",
                params![json, indice.atualizado_em],
            )
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        Ok(())
    }

    pub fn ler_indice(&self) -> Result<Option<IndiceGeral>, ErroBanco> {
        let json: Option<String> = self
            .conn
            .query_row("SELECT json FROM indice_cache WHERE id = 1", [], |r| r.get(0))
            .optional()
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        match json {
            Some(j) => serde_json::from_str(&j)
                .map(Some)
                .map_err(|e| ErroBanco::Sqlite(e.to_string())),
            None => Ok(None),
        }
    }

    pub fn salvar_lixeira(&self, lixeira: &IndiceLixeira) -> Result<(), ErroBanco> {
        let json = serde_json::to_string(lixeira).map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        self.conn
            .execute(
                "INSERT INTO lixeira_cache (id, json, atualizado_em) VALUES (1, ?1, ?2)
                 ON CONFLICT(id) DO UPDATE SET json = excluded.json, atualizado_em = excluded.atualizado_em",
                params![json, lixeira.atualizado_em],
            )
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        Ok(())
    }

    pub fn ler_lixeira(&self) -> Result<IndiceLixeira, ErroBanco> {
        let json: Option<String> = self
            .conn
            .query_row("SELECT json FROM lixeira_cache WHERE id = 1", [], |r| r.get(0))
            .optional()
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        match json {
            Some(j) => serde_json::from_str(&j).map_err(|e| ErroBanco::Sqlite(e.to_string())),
            None => Ok(IndiceLixeira {
                esquema: ESQUEMA_ATUAL,
                itens: Vec::new(),
                atualizado_em: agora_utc_iso(),
            }),
        }
    }

    pub fn contar_pendencias_fila(&self) -> Result<usize, ErroBanco> {
        let count: i64 = self
            .conn
            .query_row(
                "SELECT COUNT(*) FROM fila_envio WHERE estado != 'LOCAL_LIMPO'",
                [],
                |r| r.get(0),
            )
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        Ok(count.max(0) as usize)
    }

    /// Exporta dados locais sem fotos pesadas (`PADROES.md` §15.1, `03-DADOS.md` §8.3).
    pub fn exportar_dados(&self, agora: &str) -> Result<PacoteExportacaoLocal, ErroBanco> {
        Ok(PacoteExportacaoLocal {
            esquema: crate::modelo::ESQUEMA_ATUAL,
            exportado_em: agora.to_string(),
            indice: self.ler_indice()?,
            config: self.ler_config()?,
            obras: self.listar_obras()?,
        })
    }

    /// Importa pacote mesclando configurações e preservando obras mais recentes.
    pub fn importar_dados(&self, pacote: &PacoteExportacaoLocal, agora: &str) -> Result<usize, ErroBanco> {
        if let Some(cfg_nova) = &pacote.config {
            let final_cfg = match self.ler_config()? {
                Some(atual) => merge_config(&atual, cfg_nova),
                None => cfg_nova.clone(),
            };
            self.salvar_config(&final_cfg, agora)?;
        }
        let mut importadas = 0usize;
        for obra in &pacote.obras {
            match self.ler_obra(&obra.id)? {
                Some(existente) if existente.versao >= obra.versao && existente.atualizado_em >= obra.atualizado_em => {}
                _ => {
                    self.salvar_obra(obra, None)?;
                    importadas += 1;
                }
            }
        }
        Ok(importadas)
    }

    /// Apaga todos os dados do aparelho somente se NÃO houver pendências na fila (`03-DADOS.md` §8.3).
    pub fn apagar_dados_locais_se_seguro(&self) -> Result<(), ErroBanco> {
        let pendentes = self.contar_pendencias_fila()?;
        if pendentes > 0 {
            return Err(ErroBanco::PendenciasNaFila(pendentes));
        }
        self.conn
            .execute_batch(
                "BEGIN;
                DELETE FROM fila_envio;
                DELETE FROM obra_cache;
                DELETE FROM indice_cache;
                DELETE FROM config_local;
                DELETE FROM rascunho_edicao;
                DELETE FROM planilha_cache;
                DELETE FROM sincronia_estado;
                DELETE FROM lixeira_cache;
                COMMIT;",
            )
            .map_err(|e| ErroBanco::Sqlite(e.to_string()))?;
        Ok(())
    }
}
