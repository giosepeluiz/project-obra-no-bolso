//! Biblioteca principal do aplicativo Desktop **Obra no Bolso** (Tauri 2).

pub mod atualizacao;
pub mod ciclo;
pub mod comandos;
pub mod estado;
mod ocr;
mod pdf;

use estado::EstadoApp;

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let estado = EstadoApp::inicializar_padrao()
        .expect("Falha ao inicializar banco SQLite e pastas locais do Obra no Bolso");

    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .manage(estado)
        .invoke_handler(tauri::generate_handler![
            comandos::obter_bootstrap,
            comandos::criar_obra_cmd,
            comandos::atualizar_dados_obra_cmd,
            comandos::concluir_obra_cmd,
            comandos::adicionar_nota_cmd,
            comandos::editar_nota_cmd,
            comandos::excluir_nota_cmd,
            comandos::salvar_equipamento_cmd,
            comandos::excluir_equipamento_cmd,
            comandos::adicionar_categoria_cmd,
            comandos::editar_categoria_cmd,
            comandos::excluir_categoria_cmd,
            comandos::restaurar_categorias_padrao_cmd,
            comandos::enviar_arquivos_obra_cmd,
            comandos::ler_foto_data_url_cmd,
            comandos::ler_miniatura_anexo_cmd,
            pdf::exportar_pdf_cmd,
            comandos::exportar_fotos_selecionadas_cmd,
            comandos::interpretar_coordenadas_cmd,
            comandos::listar_lixeira_cmd,
            comandos::mover_foto_lixeira_cmd,
            comandos::mover_obra_lixeira_cmd,
            comandos::restaurar_itens_lixeira_cmd,
            comandos::limpar_lixeira_definitivo_cmd,
            ciclo::desarquivar_obra_cmd,
            ciclo::tamanho_lixeira_cmd,
            ciclo::apagar_lixeira_cmd,
            ciclo::uso_disco_cmd,
            comandos::salvar_config_cmd,
            comandos::adicionar_planilha_config_cmd,
            comandos::remover_planilha_config_cmd,
            comandos::exportar_dados_locais_cmd,
            comandos::importar_dados_locais_cmd,
            comandos::apagar_dados_locais_seguro_cmd,
            comandos::abrir_link_externo_cmd,
            comandos::responder_item_obra_cmd,
            comandos::adicionar_item_checklist_cmd,
            comandos::editar_item_checklist_cmd,
            comandos::excluir_item_checklist_cmd,
            comandos::restaurar_itens_checklist_cmd,
            comandos::enviar_fotos_equipamento_cmd,
            comandos::atualizar_conferencia_cmd,
            comandos::adicionar_apartamento_cmd,
            comandos::atualizar_modo_equipamentos_predio_cmd,
            comandos::vincular_equipamento_apartamento_cmd,
            comandos::desvincular_equipamento_apartamento_cmd,
            comandos::salvar_nota_desenho_cmd,
            comandos::ler_desenho_data_url_cmd,
            comandos::salvar_nota_midia_cmd,
            comandos::ler_midia_nota_cmd,
            comandos::sugerir_equipamentos_cmd,
            comandos::importar_catalogo_cmd,
            comandos::ler_foto_equipamento_cmd,
            comandos::salvar_logotipo_empresa_cmd,
            comandos::ler_logotipo_empresa_data_url_cmd,
            comandos::importar_linha_planilha_cmd,
            comandos::listar_agenda_hoje_cmd,
            comandos::exportar_pasta_obra_pc_cmd,
            comandos::verificar_atualizacao_local_cmd,
        ])
        .run(tauri::generate_context!())
        .expect("Erro ao executar janela do Obra no Bolso");
}
