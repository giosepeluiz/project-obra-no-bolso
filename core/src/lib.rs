//! Núcleo comum do aplicativo **Obra no Bolso** (`obra_core`).
//! Centraliza modelo de dados, regras de negócio, coordenadas, segurança,
//! JPEG XL sem perda, banco SQLite local, motor de envio, sincronia, Drive e Planilha.

pub mod catalogo;
pub mod ciclo;
pub mod itens;
pub mod banco;
pub mod drive;
pub mod envio;
pub mod imagem;
pub mod modelo;
pub mod planilha;
pub mod regras;
pub mod sincronia;

/// Fonte única da versão do aplicativo (`PADROES.md` §1.5 / `especificacao/02-ARQUITETURA.md` §2).
pub const VERSAO_APP: &str = env!("CARGO_PKG_VERSION");

/// Indica se o app está em fase beta (`PADROES.md` §6.3).
pub const APP_BETA: bool = true;
