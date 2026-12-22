//! Biblioteca principal do aplicativo Desktop **Obra no Bolso** (Tauri 2).

pub mod update;
pub mod base;
pub mod lifecycle;
pub mod building;
pub mod attachments;
pub mod commands;
pub mod state;
pub mod google;
pub mod preferencias;
mod ocr;
mod pdf;
pub mod scanner;
pub mod public_xlsx;
pub mod xlsx_simples;

use state::EstadoApp;

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let estado = EstadoApp::inicializar_padrao()
        .expect("Falha ao inicializar banco SQLite e pastas locais do Obra no Bolso");

    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .manage(estado)
        .invoke_handler(tauri::generate_handler![
            commands::obter_bootstrap,
            commands::criar_obra_cmd,
            commands::atualizar_dados_obra_cmd,
            commands::concluir_obra_cmd,
            commands::adicionar_nota_cmd,
            commands::editar_nota_cmd,
            commands::excluir_nota_cmd,
            commands::reordenar_notas_cmd,
            commands::salvar_equipamento_cmd,
            commands::excluir_equipamento_cmd,
            commands::adicionar_categoria_cmd,
            commands::editar_categoria_cmd,
            commands::excluir_categoria_cmd,
            commands::restaurar_categorias_padrao_cmd,
            commands::enviar_arquivos_obra_cmd,
            commands::ler_foto_data_url_cmd,
            commands::ler_video_acesso_cmd,
            commands::copiar_arquivo_clipboard_cmd,
            commands::exportar_video_cmd,
            commands::exportar_anexo_cmd,
            attachments::enviar_whatsapp_cmd,
            commands::ler_quadro_etiqueta_cmd,
            commands::guardar_quadro_etiqueta_cmd,
            commands::abrir_anexo_cmd,
            commands::ler_pagina_anexo_cmd,
            commands::compartilhar_arquivo_windows_cmd,
            commands::imprimir_arquivo_windows_cmd,
            commands::ler_miniatura_anexo_cmd,
            pdf::exportar_pdf_cmd,
            commands::exportar_fotos_selecionadas_cmd,
            commands::interpretar_coordenadas_cmd,
            commands::listar_lixeira_cmd,
            commands::mover_foto_lixeira_cmd,
            commands::girar_fotos_cmd,
            commands::mover_obra_lixeira_cmd,
            commands::restaurar_itens_lixeira_cmd,
            commands::limpar_lixeira_definitivo_cmd,
            lifecycle::desarquivar_obra_cmd,
            lifecycle::arquivar_obra_cmd,
            lifecycle::tamanho_lixeira_cmd,
            lifecycle::apagar_lixeira_cmd,
            lifecycle::uso_disco_cmd,
            base::info_base_cmd,
            base::atualizar_base_cmd,
            commands::salvar_config_cmd,
            commands::adicionar_planilha_config_cmd,
            commands::remover_planilha_config_cmd,
            commands::exportar_dados_locais_cmd,
            commands::importar_dados_locais_cmd,
            commands::apagar_dados_locais_seguro_cmd,
            commands::abrir_link_externo_cmd,
            commands::responder_item_obra_cmd,
            commands::adicionar_item_checklist_cmd,
            commands::editar_item_checklist_cmd,
            commands::excluir_item_checklist_cmd,
            commands::restaurar_itens_checklist_cmd,
            commands::enviar_fotos_equipamento_cmd,
            commands::atualizar_conferencia_cmd,
            building::adicionar_apartamentos_cmd,
            building::marcar_equipamento_apartamento_cmd,
            commands::salvar_nota_desenho_cmd,
            commands::ler_desenho_data_url_cmd,
            commands::salvar_nota_midia_cmd,
            commands::ler_midia_nota_cmd,
            commands::sugerir_equipamentos_cmd,
            commands::listar_equipamentos_cmd,
            commands::salvar_digitalizacao_cmd,
            commands::importar_catalogo_cmd,
            commands::total_catalogo_proprio_cmd,
            commands::limpar_catalogo_proprio_cmd,
            commands::exportar_exemplo_catalogo_cmd,
            commands::exportar_exemplo_planilha_cmd,
            commands::ler_foto_equipamento_cmd,
            commands::salvar_logotipo_empresa_cmd,
            commands::ler_logotipo_empresa_data_url_cmd,
            commands::importar_linha_planilha_cmd,
            commands::listar_agenda_hoje_cmd,
            commands::exportar_pasta_obra_pc_cmd,
            attachments::baixar_anexos_cmd,
            commands::verificar_atualizacao_local_cmd,
            commands::verificar_atualizacao_remota_cmd,
            commands::baixar_e_aplicar_atualizacao_cmd,
            google::status_google_drive_cmd,
            google::conectar_google_drive_cmd,
            google::desconectar_google_drive_cmd,
            google::buscar_planilhas_drive_cmd,
            google::permitir_planilhas_drive_cmd,
            google::sincronizar_google_drive_cmd,
            google::escolher_planilha_drive_cmd,
            google::validar_e_vincular_planilha_cmd,
            google::sincronizar_planilhas_cmd,
            scanner::listar_scanners_cmd,
            scanner::capturar_pagina_scanner_cmd,
        ])
        .run(tauri::generate_context!())
        .expect("Erro ao executar janela do Obra no Bolso");
}
