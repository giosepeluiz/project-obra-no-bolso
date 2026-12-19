//! Núcleo comum do aplicativo **Obra no Bolso** (`obra_core`).
//! Centraliza modelo de dados, regras de negócio, coordenadas, segurança,
//! JPEG XL sem perda, banco SQLite local, motor de envio, sincronia, Drive e Planilha.

pub mod catalog;
pub mod lifecycle;
pub mod items;
pub mod database;
pub mod drive;
pub mod upload;
pub mod image;
pub mod model;
pub mod spreadsheet;
pub mod rules;
pub mod sync;
pub mod preferences;

/// Fonte única da versão do aplicativo.
pub const VERSAO_APP: &str = env!("CARGO_PKG_VERSION");

/// Indica se o app está em fase beta.
pub const APP_BETA: bool = true;
