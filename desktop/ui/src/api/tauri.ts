import { invoke } from "@tauri-apps/api/core";
import { acompanharBase } from "./baseStatus";
import { open, save } from "@tauri-apps/plugin-dialog";
import type {
  BootstrapApp,
  CategoriaEquipamento,
  Conferencia,
  ItemCatalogo,
  ItemChecklist,
  LeituraFoto,
  ListaPlanilhas,
  PlanilhaDrive,
  Resposta,
  ConfigSincronizada,
  ContextoFoto,
  CapturaScannerInput,
  EstadoVerificacaoAtualizacao,
  IndiceLixeira,
  EquipamentoNoApartamento,
  Obra,
  RespostaCoordenada,
  RespostaExportacaoPasta,
  ResultadoAplicacaoAtualizacao,
  ResultadoCapturaScanner,
  ResumoPlanilhaSync,
  ResumoSincroniaDrive,
  ScannerInfo,
  StatusGoogleDrive,
  TipoNota,
} from "../types";

export interface NovaObraPayload {
  name: string;
  isBuilding: boolean;
  fo: string;
  quote: string;
  client: string;
  owner: string;
  phone: string;
  ownerPhone: string;
  contact: string;
  material: string;
  thickness: string;
  edges: string;
  installation: string;
  details: string;
  visitDate: string;
  technician: string;
  address: string;
  coordinateOrLink: string;
}

export interface EquipamentoPayload {
  jobId: string;
  applianceId?: string | null;
  category: string;
  label: string;
  brand: string;
  model: string;
  reference: string;
  installation: string;
  providedByCompany: boolean;
  cutoutSize: string;
  notes: string;
  noteId?: string | null;
  /** Versão do equipamento quando o formulário abriu. */
  openedVersion?: number;
}

export interface NotaDesenhoPayload {
  jobId: string;
  noteId?: string | null;
  title: string;
  pngBase64: string;
  strokesJson: string;
  backgroundPhotoId?: string | null;
  grid: boolean;
  clearWithHistory: boolean;
}

export interface ApiDesktop {
  obterBootstrap: () => Promise<BootstrapApp>;
  criarObra: (input: NovaObraPayload) => Promise<{ job: Obra; coordinateWarning?: string | null }>;
  atualizarDadosObra: (input: Partial<NovaObraPayload> & { jobId: string }) => Promise<{ job: Obra; coordinateWarning?: string | null }>;
  concluirObra: (obraId: string, pendencias: string[]) => Promise<Obra>;
  adicionarNota: (obraId: string, tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<Obra>;
  editarNota: (obraId: string, notaId: string, novoTexto: string) => Promise<Obra>;
  excluirNota: (obraId: string, notaId: string) => Promise<Obra>;
  reordenarNotas?: (obraId: string, notaIds: string[]) => Promise<Obra>;
  salvarEquipamento: (input: EquipamentoPayload) => Promise<Obra>;
  excluirEquipamento: (obraId: string, equipamentoId: string) => Promise<Obra>;
  adicionarCategoria: (rotulo: string, grupo: string) => Promise<CategoriaEquipamento[]>;
  editarCategoria: (id: string, novoRotulo: string, novoGrupo: string) => Promise<CategoriaEquipamento[]>;
  excluirCategoria: (id: string) => Promise<CategoriaEquipamento[]>;
  restaurarCategoriasPadrao: () => Promise<CategoriaEquipamento[]>;
  salvarDigitalizacao: (obraId: string, base64: string) => Promise<import("../types").Obra>;
  enviarArquivosObra: (
    obraId: string,
    contexto: ContextoFoto,
    caminhos: string[],
    mutarAudioVideo: boolean
  ) => Promise<{ job: Obra; warnings: string[]; filesAdded: number }>;
  lerFotoDataUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  lerVideoAcesso?: (obraId: string, videoId: string) => Promise<string>;
  copiarArquivoClipboard?: (obraId: string, tipo: "photo" | "video" | "attachment", itemId: string) => Promise<void>;
  compartilharArquivoWindows?: (obraId: string, tipo: "photo" | "video", itemId: string) => Promise<void>;
  imprimirArquivoWindows?: (obraId: string, tipo: "photo", itemId: string) => Promise<void>;
  exportarVideo?: (obraId: string, videoId: string, destino: string) => Promise<string>;
  lerMiniaturaAnexo: (obraId: string, anexoId: string) => Promise<string>;
  /** Primeira página do PDF numa largura maior (visor da galeria). */
  lerPaginaAnexo?: (obraId: string, anexoId: string, largura: number) => Promise<string>;
  /** Abre o PDF no leitor padrão do sistema. */
  abrirAnexo?: (obraId: string, anexoId: string) => Promise<void>;
  exportarFotosSelecionadas: (
    obraId: string,
    fotoIds: string[],
    destino: string,
    emZip: boolean
  ) => Promise<number>;
  /** Tudo o que a obra tem, em subpastas da pasta escolhida; nada é sobrescrito. */
  /** Põe os arquivos do passo na área de transferência e abre o WhatsApp com a mensagem. */
  enviarWhatsApp?: (obraId: string, passo: string, parte: number, texto: string) => Promise<{ files: number; missing: number }>;
  baixarAnexos?: (obraId: string, destino: string) => Promise<{ saved: number; unchanged: number; missing: number; foldersFound: number; foldersCreated: number }>;
  exportarPastaObraPc: (obraId: string, pastaDestinoRaiz: string) => Promise<RespostaExportacaoPasta>;
  interpretarCoordenadas: (obraId: string | null, entrada: string) => Promise<RespostaCoordenada>;
  listarLixeira: () => Promise<IndiceLixeira>;
  moverFotoLixeira: (obraId: string, fotoId: string) => Promise<[Obra, IndiceLixeira]>;
  /** Gira o arquivo das fotos (graus: 90 à direita, -90 à esquerda). */
  girarFotos?: (obraId: string, fotoIds: string[], graus: number) => Promise<Obra>;
  moverObraLixeira: (obraId: string) => Promise<IndiceLixeira>;
  restaurarItensLixeira: (itemIds: string[]) => Promise<IndiceLixeira>;
  limparLixeiraDefinitivo: (confirmacaoTexto: string) => Promise<number>;
  desarquivarObra: (obraId: string) => Promise<void>;
  tamanhoLixeira: (itemIds: string[]) => Promise<number>;
  apagarLixeira: (itemIds: string[], confirmacaoTexto: string) => Promise<number>;
  usoDisco: () => Promise<UsoDisco>;
  salvarConfig: (config: ConfigSincronizada) => Promise<ConfigSincronizada>;
  adicionarPlanilhaConfig: (spreadsheetIdOuUrl: string, nome: string) => Promise<ConfigSincronizada>;
  removerPlanilhaConfig: (spreadsheetId: string) => Promise<ConfigSincronizada>;
  exportarDadosLocais: (destino: string) => Promise<number>;
  importarDadosLocais: (origem: string) => Promise<number>;
  apagarDadosLocaisSeguro: () => Promise<void>;
  abrirLinkExterno: (url: string) => Promise<void>;
  atualizarConferencia: (obraId: string, conferencia: Conferencia) => Promise<Obra>;
  salvarNotaMidia: (obraId: string, tipo: "audio" | "video", titulo: string, base64: string, duracaoMs: number) => Promise<Obra>;
  lerMidiaNota: (obraId: string, notaId: string) => Promise<string>;
  sugerirEquipamentos: (consulta: string) => Promise<ItemCatalogo[]>;
  importarCatalogo: (origem: string) => Promise<number>;
  totalCatalogoProprio: () => Promise<number>;
  limparCatalogoProprio: () => Promise<void>;
  exportarExemploCatalogo: (formato: "json" | "xlsx", idioma: string, destino: string) => Promise<void>;
  exportarExemploPlanilha: (destino: string) => Promise<void>;
  arquivarObra: (obraId: string) => Promise<void>;
  listarEquipamentos: () => Promise<ItemCatalogo[]>;
  infoBase: () => Promise<import("../types").InfoBase>;
  atualizarBase: (forcar: boolean, validadeMin?: number) => Promise<import("../types").InfoBase>;
  lerFotoEquipamento: (caminho: string) => Promise<LeituraFoto>;
  lerQuadroEtiqueta?: (base64: string) => Promise<LeituraFoto>;
  /** Grava o quadro escolhido e devolve o caminho. */
  guardarQuadroEtiqueta?: (base64: string) => Promise<string>;
  responderItem: (obraId: string, itemId: string, resposta: Resposta) => Promise<Obra>;
  adicionarItemChecklist: (rotulo: string, grupo: string, tipo: string) => Promise<ItemChecklist[]>;
  editarItemChecklist: (id: string, rotulo: string, grupo: string) => Promise<ItemChecklist[]>;
  excluirItemChecklist: (id: string) => Promise<ItemChecklist[]>;
  restaurarItensChecklist: () => Promise<ItemChecklist[]>;
  enviarFotosEquipamento: (obraId: string, equipamentoId: string, caminhos: string[]) => Promise<{ job: Obra; avisos?: string[]; warnings?: string[] }>;
  /** Devolve o prédio seguido dos apartamentos criados. */
  adicionarApartamentos: (obraId: string, nomes: string[]) => Promise<Obra[]>;
  marcarEquipamentoApartamento: (obraId: string, equipamentoId: string, modo: EquipamentoNoApartamento) => Promise<Obra>;
  salvarNotaDesenho: (input: NotaDesenhoPayload) => Promise<Obra>;
  lerDesenhoDataUrl: (obraId: string, nomePng: string) => Promise<string>;
  exportarPdf: (destino: string) => Promise<void>;
  salvarLogotipoEmpresa: (caminho: string) => Promise<ConfigSincronizada>;
  lerLogotipoEmpresaDataUrl: () => Promise<string | null>;
  selecionarArquivosDialogo: (multiplo?: boolean, filtros?: { name: string; extensions: string[] }[]) => Promise<string[]>;
  selecionarPastaDialogo: () => Promise<string | null>;
  salvarArquivoDialogo: (padrao: string, ext: string[]) => Promise<string | null>;
  statusGoogleDrive?: () => Promise<StatusGoogleDrive>;
  conectarGoogleDrive?: () => Promise<StatusGoogleDrive>;
  desconectarGoogleDrive?: () => Promise<StatusGoogleDrive>;
  buscarPlanilhasDrive?: () => Promise<ListaPlanilhas>;
  permitirPlanilhasDrive?: () => Promise<ListaPlanilhas>;
  sincronizarGoogleDrive?: () => Promise<ResumoSincroniaDrive>;
  escolherPlanilhaDrive?: () => Promise<PlanilhaDrive | null>;
  validarEVincularPlanilha?: (spreadsheetIdOuUrl: string, nome: string) => Promise<ResumoPlanilhaSync>;
  sincronizarPlanilhas?: () => Promise<ResumoPlanilhaSync>;
  listarScanners?: () => Promise<ScannerInfo[]>;
  capturarPaginaScanner?: (input: CapturaScannerInput) => Promise<ResultadoCapturaScanner>;
  verificarAtualizacaoRemota?: () => Promise<EstadoVerificacaoAtualizacao>;
  baixarEAplicarAtualizacao?: (
    versaoCandidata: string,
    urlAsset: string,
    nomeAsset: string,
    sha256Esperado: string
  ) => Promise<ResultadoAplicacaoAtualizacao>;
}

export const apiTauri: ApiDesktop = {
  obterBootstrap: () => invoke("obter_bootstrap"),
  criarObra: (input) => invoke("criar_obra_cmd", { input }),
  atualizarDadosObra: (input) => invoke("atualizar_dados_obra_cmd", { input }),
  concluirObra: (obraId, pendencias) => invoke("concluir_obra_cmd", { obraId, pendencias }),
  adicionarNota: (obraId, tipo, texto, comoAcesso) =>
    invoke("adicionar_nota_cmd", { obraId, tipo, texto, comoAcesso }),
  editarNota: (obraId, notaId, novoTexto) => invoke("editar_nota_cmd", { obraId, notaId, novoTexto }),
  excluirNota: (obraId, notaId) => invoke("excluir_nota_cmd", { obraId, notaId }),
  reordenarNotas: (obraId, notaIds) => invoke("reordenar_notas_cmd", { obraId, notaIds }),
  salvarEquipamento: (input) => invoke("salvar_equipamento_cmd", { input }),
  excluirEquipamento: (obraId, equipamentoId) =>
    invoke("excluir_equipamento_cmd", { obraId, equipamentoId }),
  adicionarCategoria: (rotulo, grupo) => invoke("adicionar_categoria_cmd", { rotulo, grupo }),
  editarCategoria: (id, novoRotulo, novoGrupo) =>
    invoke("editar_categoria_cmd", { id, novoRotulo, novoGrupo }),
  excluirCategoria: (id) => invoke("excluir_categoria_cmd", { id }),
  restaurarCategoriasPadrao: () => invoke("restaurar_categorias_padrao_cmd"),
  salvarDigitalizacao: async (obraId, base64) => (await invoke<{ job: import("../types").Obra }>("salvar_digitalizacao_cmd", { obraId, base64 })).job,
  enviarArquivosObra: (obraId, contexto, caminhos, mutarAudioVideo) =>
    invoke("enviar_arquivos_obra_cmd", { obraId, contexto, caminhos, mutarAudioVideo }),
  lerMiniaturaAnexo: (obraId, anexoId) => invoke("ler_miniatura_anexo_cmd", { obraId, anexoId }),
  lerPaginaAnexo: (obraId, anexoId, largura) => invoke("ler_pagina_anexo_cmd", { obraId, anexoId, largura }),
  abrirAnexo: (obraId, anexoId) => invoke("abrir_anexo_cmd", { obraId, anexoId }),
  lerFotoDataUrl: (obraId, fotoId, miniatura) =>
    invoke("ler_foto_data_url_cmd", { obraId, fotoId, miniatura }),
  lerVideoAcesso: (obraId, videoId) => invoke("ler_video_acesso_cmd", { obraId, videoId }),
  copiarArquivoClipboard: (obraId, tipo, itemId) =>
    invoke("copiar_arquivo_clipboard_cmd", { obraId, tipo, itemId }),
  compartilharArquivoWindows: (obraId, tipo, itemId) =>
    invoke("compartilhar_arquivo_windows_cmd", { obraId, tipo, itemId }),
  imprimirArquivoWindows: (obraId, tipo, itemId) =>
    invoke("imprimir_arquivo_windows_cmd", { obraId, tipo, itemId }),
  exportarVideo: (obraId, videoId, destino) => invoke("exportar_video_cmd", { obraId, videoId, destino }),
  exportarFotosSelecionadas: (obraId, fotoIds, destino, emZip) =>
    invoke("exportar_fotos_selecionadas_cmd", { obraId, fotoIds, destino, emZip }),
  enviarWhatsApp: (obraId, passo, parte, texto) => invoke("enviar_whatsapp_cmd", { obraId, passo, parte, texto }),
  baixarAnexos: (obraId, destino) => invoke("baixar_anexos_cmd", { obraId, destino }),
  exportarPastaObraPc: (obraId, pastaDestinoRaiz) =>
    invoke("exportar_pasta_obra_pc_cmd", { obraId, pastaDestinoRaiz }),
  interpretarCoordenadas: (obraId, entrada) =>
    invoke("interpretar_coordenadas_cmd", { obraId, entrada }),
  listarLixeira: () => invoke("listar_lixeira_cmd"),
  moverFotoLixeira: (obraId, fotoId) => invoke("mover_foto_lixeira_cmd", { obraId, fotoId }),
  girarFotos: (obraId, fotoIds, graus) => invoke("girar_fotos_cmd", { obraId, fotoIds, graus }),
  moverObraLixeira: (obraId) => invoke("mover_obra_lixeira_cmd", { obraId }),
  restaurarItensLixeira: (itemIds) => invoke("restaurar_itens_lixeira_cmd", { itemIds }),
  desarquivarObra: (obraId) => invoke("desarquivar_obra_cmd", { obraId }),
  tamanhoLixeira: (itemIds) => invoke("tamanho_lixeira_cmd", { itemIds }),
  apagarLixeira: (itemIds, confirmacaoTexto) => invoke("apagar_lixeira_cmd", { itemIds, confirmacaoTexto }),
  usoDisco: () => invoke("uso_disco_cmd"),
  limparLixeiraDefinitivo: (confirmacaoTexto) =>
    invoke("limpar_lixeira_definitivo_cmd", { confirmacaoTexto }),
  salvarConfig: (config) => invoke("salvar_config_cmd", { config }),
  adicionarPlanilhaConfig: (spreadsheetIdOuUrl, nome) =>
    invoke("adicionar_planilha_config_cmd", { spreadsheetIdOuUrl, nome }),
  removerPlanilhaConfig: (spreadsheetId) =>
    invoke("remover_planilha_config_cmd", { spreadsheetId }),
  exportarDadosLocais: (destino) => invoke("exportar_dados_locais_cmd", { destino }),
  importarDadosLocais: (origem) => invoke("importar_dados_locais_cmd", { origem }),
  apagarDadosLocaisSeguro: () => invoke("apagar_dados_locais_seguro_cmd"),
  abrirLinkExterno: (url) => invoke("abrir_link_externo_cmd", { url }),
  salvarNotaMidia: (obraId, tipo, titulo, base64, duracaoMs) =>
    invoke("salvar_nota_midia_cmd", { obraId, tipo, titulo, base64, duracaoMs }),
  lerMidiaNota: (obraId, notaId) => invoke("ler_midia_nota_cmd", { obraId, notaId }),
  sugerirEquipamentos: (consulta) => invoke("sugerir_equipamentos_cmd", { consulta }),
  importarCatalogo: (origem) => invoke("importar_catalogo_cmd", { origem }),
  totalCatalogoProprio: () => invoke("total_catalogo_proprio_cmd"),
  limparCatalogoProprio: () => invoke("limpar_catalogo_proprio_cmd"),
  exportarExemploCatalogo: (formato, idioma, destino) => invoke("exportar_exemplo_catalogo_cmd", { formato, idioma, destino }),
  exportarExemploPlanilha: (destino) => invoke("exportar_exemplo_planilha_cmd", { destino }),
  arquivarObra: (obraId) => invoke("arquivar_obra_cmd", { obraId }),
  listarEquipamentos: () => invoke("listar_equipamentos_cmd"),
  infoBase: () => invoke("info_base_cmd"),
  atualizarBase: (forcar, validadeMin) => acompanharBase(() => invoke("atualizar_base_cmd", { forcar, validadeMin: validadeMin ?? null })),
  lerQuadroEtiqueta: (base64) => invoke("ler_quadro_etiqueta_cmd", { base64 }),
  guardarQuadroEtiqueta: (base64) => invoke("guardar_quadro_etiqueta_cmd", { base64 }),
  lerFotoEquipamento: (caminho) => invoke("ler_foto_equipamento_cmd", { caminho }),
  responderItem: (obraId, itemId, resposta) => invoke("responder_item_obra_cmd", { obraId, itemId, resposta }),
  adicionarItemChecklist: (rotulo, grupo, tipo) => invoke("adicionar_item_checklist_cmd", { rotulo, grupo, tipo }),
  editarItemChecklist: (id, rotulo, grupo) => invoke("editar_item_checklist_cmd", { id, rotulo, grupo }),
  excluirItemChecklist: (id) => invoke("excluir_item_checklist_cmd", { id }),
  restaurarItensChecklist: () => invoke("restaurar_itens_checklist_cmd"),
  enviarFotosEquipamento: (obraId, equipamentoId, caminhos) =>
    invoke("enviar_fotos_equipamento_cmd", { obraId, equipamentoId, caminhos }),
  atualizarConferencia: (obraId, conferencia) =>
    invoke("atualizar_conferencia_cmd", { obraId, conferencia }),
  adicionarApartamentos: (obraId, nomes) => invoke("adicionar_apartamentos_cmd", { obraId, nomes }),
  marcarEquipamentoApartamento: (obraId, equipamentoId, modo) =>
    invoke("marcar_equipamento_apartamento_cmd", { obraId, equipamentoId, modo }),
  salvarNotaDesenho: (input) => invoke("salvar_nota_desenho_cmd", { input }),
  lerDesenhoDataUrl: (obraId, nomePng) => invoke("ler_desenho_data_url_cmd", { obraId, nomePng }),
  exportarPdf: (destino) => invoke("exportar_pdf_cmd", { destino }),
  salvarLogotipoEmpresa: (caminho) => invoke("salvar_logotipo_empresa_cmd", { caminho }),
  lerLogotipoEmpresaDataUrl: () => invoke("ler_logotipo_empresa_data_url_cmd"),
  selecionarArquivosDialogo: async (multiplo = true, filters) => {
    const res = await open({ multiple: multiplo, filters });
    if (!res) return [];
    return Array.isArray(res) ? res : [res];
  },
  selecionarPastaDialogo: async () => {
    const res = await open({ directory: true, multiple: false });
    return typeof res === "string" ? res : null;
  },
  salvarArquivoDialogo: async (defaultPath, extensions) => {
    const res = await save({
      defaultPath,
      filters: [{ name: extensions.join("/").toUpperCase(), extensions }],
    });
    return res ?? null;
  },
  statusGoogleDrive: () => invoke("status_google_drive_cmd"),
  conectarGoogleDrive: () => invoke("conectar_google_drive_cmd"),
  desconectarGoogleDrive: () => invoke("desconectar_google_drive_cmd"),
  buscarPlanilhasDrive: () => invoke("buscar_planilhas_drive_cmd"),
  permitirPlanilhasDrive: () => invoke("permitir_planilhas_drive_cmd"),
  sincronizarGoogleDrive: () => invoke("sincronizar_google_drive_cmd"),
  escolherPlanilhaDrive: () => invoke("escolher_planilha_drive_cmd"),
  validarEVincularPlanilha: (spreadsheetIdOuUrl, nome) =>
    invoke("validar_e_vincular_planilha_cmd", { spreadsheetIdOuUrl, nome }),
  sincronizarPlanilhas: () => invoke("sincronizar_planilhas_cmd"),
  listarScanners: () => invoke("listar_scanners_cmd"),
  capturarPaginaScanner: (input) => invoke("capturar_pagina_scanner_cmd", { input }),
  verificarAtualizacaoRemota: () => invoke("verificar_atualizacao_remota_cmd"),
  baixarEAplicarAtualizacao: (versaoCandidata, urlAsset, nomeAsset, sha256Esperado) =>
    invoke("baixar_e_aplicar_atualizacao_cmd", {
      versaoCandidata,
      urlAsset,
      nomeAsset,
      sha256Esperado,
    }),
};

export interface UsoDisco {
  media: number;
  total: number;
  freeDisk: number;
  totalDisk: number;
}
