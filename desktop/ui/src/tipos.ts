export type TemaApp = "sistema" | "claro" | "escuro";
export type FonteApp = "pequeno" | "medio" | "grande" | "muito_grande";
export type IdiomaApp = "pt-BR" | "pt-PT" | "en-GB" | "es-ES";

export type TipoObra = "obra" | "predio";
export type EstadoObra = "preparada" | "em_obra" | "concluida";
export type TipoNota = "nota" | "solicitar_cliente" | "alerta" | "desenho" | "audio" | "video";
export type OrigemNota = "obra" | "acesso_obra";
export type ContextoFoto = "obra" | "fachada" | "rascunho" | "equipamento" | "acesso_obra" | "nota";
export type EstadoConferencia = "sim" | "falta" | "na";
export type ModoEquipamentosPredio = "predio" | "apartamento";

export interface EntradaHistorico<T> {
  versao: number;
  valor: T;
  atualizadoEm: string;
  atualizadoPor: string;
  motivo: string;
}

export interface CampoVersionado<T> {
  valor: T;
  criadoEm: string;
  atualizadoEm: string;
  atualizadoPor: string;
  versao: number;
  historico: EntradaHistorico<T>[];
}

export interface DadosObra {
  nome: CampoVersionado<string>;
  fo: CampoVersionado<string>;
  orc: CampoVersionado<string>;
  cliente: CampoVersionado<string>;
  donoDaObra: CampoVersionado<string>;
  telefone: CampoVersionado<string>;
  /** Ausente em obras antigas. */
  telefoneDono?: CampoVersionado<string>;
  contato: CampoVersionado<string>;
  material: CampoVersionado<string>;
  espessura: CampoVersionado<string>;
  frentes: CampoVersionado<string>;
  instalacao: CampoVersionado<string>;
  pormenores: CampoVersionado<string>;
  dataVisita: CampoVersionado<string>;
  tecnico: CampoVersionado<string>;
  morada: CampoVersionado<string>;
}

export interface Localizacao {
  prevista?: {
    lat: number;
    lon: number;
    fonte: string;
    link: string;
    criadoEm: string;
    atualizadoEm: string;
  } | null;
  capturada?: {
    lat: number;
    lon: number;
    precisaoM: number;
    leituras: number;
    ajustadaAMao: boolean;
    capturadaEm: string;
    atualizadoEm: string;
    endereco: string;
    codigoPostal: string;
    link: string;
  } | null;
  linkPendenteResolucao?: string | null;
}

export interface Foto {
  id: string;
  contexto: ContextoFoto;
  arquivo: string;
  fileId?: string | null;
  sha256: string;
  md5: string;
  bytes: number;
  formato: string;
  jpegOriginalBytes?: number | null;
  capturadaEm: string;
  atualizadoEm: string;
  aparelho: string;
  estadoEnvio: string;
  excluidoEm?: string | null;
}

export interface VideoAcesso {
  id: string;
  arquivo: string;
  fileId?: string | null;
  sha256: string;
  md5: string;
  bytes: number;
  duracaoMs: number;
  comprimido: boolean;
  audioMutado: boolean;
  criadoEm: string;
  atualizadoEm: string;
  aparelho: string;
  estadoEnvio: string;
  excluidoEm?: string | null;
}

export interface DesenhoMeta {
  png: string;
  tracos: string;
  fundoFotoId?: string | null;
  quadriculado: boolean;
}

export interface Nota {
  id: string;
  tipo: TipoNota;
  midia?: { arquivo: string; duracaoMs: number } | null;
  origem: OrigemNota;
  texto: string;
  desenho?: DesenhoMeta | null;
  criadaEm: string;
  atualizadoEm: string;
  atualizadoPor: string;
  versao: number;
  historico: EntradaHistorico<string>[];
  excluidoEm?: string | null;
}

export interface Equipamento {
  id: string;
  categoria: string;
  rotulo: string;
  marca: string;
  modelo: string;
  referencia: string;
  instalacao: string;
  origem: "cliente" | "fornecido";
  medidaCorte: string;
  observacao: string;
  fotos: string[];
  vinculoDe?: { apartamentoId: string; equipamentoId: string } | null;
  criadoEm: string;
  atualizadoEm: string;
  atualizadoPor: string;
  versao: number;
  historico: unknown[];
  excluidoEm?: string | null;
}

export interface CategoriaEquipamento {
  id: string;
  rotulo: string;
  grupo: string;
  padraoFabrica: boolean;
  ordem: number;
  criadoEm: string;
  atualizadoEm: string;
  atualizadoPor: string;
  versao: number;
  excluidoEm?: string | null;
}

export interface Conferencia {
  regua?: EstadoConferencia | null;
  centros?: EstadoConferencia | null;
  rtForra?: EstadoConferencia | null;
  equipamentos?: EstadoConferencia | null;
  acesso?: EstadoConferencia | null;
  solicitar?: EstadoConferencia | null;
  atualizadoEm?: string | null;
}

export interface Apartamento {
  id: string;
  nome: string;
  ordem: string;
  pastaId?: string | null;
  fotos: Foto[];
  notas: Nota[];
  conferencia: Conferencia;
  equipamentos: Equipamento[];
  criadoEm: string;
  atualizadoEm: string;
  excluidoEm?: string | null;
}

export interface Predio {
  equipamentosNo: ModoEquipamentosPredio;
  apartamentos: Apartamento[];
}

export interface Anexo {
  id: string;
  arquivo: string;
  nomeOriginal: string;
  fileId?: string | null;
  sha256: string;
  bytes: number;
  criadoEm: string;
  atualizadoEm: string;
  excluidoEm?: string | null;
}

export interface Resposta {
  tem: boolean | null;
  lado: "esquerda" | "direita" | null;
  nivel: "facil" | "medio" | "dificil" | null;
  obs: string;
}

export interface ItensObra {
  respostas: Record<string, Resposta>;
}

export interface ItemCatalogo {
  marca: string;
  modelo: string;
}

export interface LeituraFoto {
  caminho: string;
  texto: string;
  sugestao: ItemCatalogo | null;
}

export interface ItemChecklist {
  id: string;
  rotulo: string;
  grupo: "bancada" | "logistica";
  tipo: "simNao" | "lado" | "nivel";
  padraoFabrica: boolean;
  excluidoEm: string | null;
}

export interface Obra {
  itens?: ItensObra;
  cicloEm?: string | null;
  esquema: number;
  id: string;
  tipo: TipoObra;
  estado: EstadoObra;
  origem: string;
  criadoEm: string;
  atualizadoEm: string;
  atualizadoPor: string;
  versao: number;
  dados: DadosObra;
  localizacao: Localizacao;
  fotos: Foto[];
  videosAcesso: VideoAcesso[];
  equipamentos: Equipamento[];
  notas: Nota[];
  acessoNotaIds: string[];
  conferencia: Conferencia;
  predio?: Predio | null;
  anexos: Anexo[];
  conclusao: {
    concluidaEm?: string | null;
    pendenciasNaConclusao: string[];
    editadaAposConclusaoEm?: string | null;
  };
  excluidoEm?: string | null;
}

export interface ChaveConfig<T> {
  valor: T;
  atualizadoEm: string;
  atualizadoPor: string;
  versao: number;
}

export interface PlanilhaVinculada {
  spreadsheetId: string;
  nome: string;
  dono: string;
  ativa: boolean;
  adicionadaEm: string;
  ultimaLeituraEm?: string | null;
}

export interface Tecnico {
  id: string;
  nome: string;
  excluidoEm?: string | null;
}

export interface ConfigSincronizada {
  tecnicos?: { valor: Tecnico[]; atualizadoEm: string; atualizadoPor: string; versao: number } | null;
  esquema: number;
  tema: ChaveConfig<string>;
  fonte: ChaveConfig<string>;
  idioma: ChaveConfig<string>;
  idiomaPastas: ChaveConfig<string>;
  logotipo: ChaveConfig<{ arquivo: string; fileId?: string | null; sha256: string } | null>;
  logotipoCanto: ChaveConfig<string>;
  jpegXl: ChaveConfig<boolean>;
  dadosMoveis: ChaveConfig<boolean>;
  tecnicoAgenda: ChaveConfig<string>;
  planilhas: ChaveConfig<PlanilhaVinculada[]>;
  nomeRaiz: ChaveConfig<string>;
  itensChecklist?: { valor: ItemChecklist[] } | null;
  categoriasEquipamento: ChaveConfig<CategoriaEquipamento[]>;
}

export interface ItemLixeira {
  itemId: string;
  tipo: string;
  obraId: string;
  obraNome: string;
  descricao: string;
  caminhoOriginal: string;
  nomeOriginal: string;
  movidoEm: string;
  movidoPor: string;
}

export interface IndiceLixeira {
  esquema: number;
  itens: ItemLixeira[];
  atualizadoEm: string;
}

export interface BootstrapApp {
  versao: string;
  beta: boolean;
  sistemaOperacional: string;
  arquitetura: string;
  ehPortatil: boolean;
  dirDados: string;
  contaGoogleConectada?: string | null;
  config: ConfigSincronizada;
  obras: Obra[];
  totalLixeira: number;
  usoCategorias: Record<string, number>;
}

export interface RespostaCoordenada {
  valida: boolean;
  encontrada: boolean;
  lat?: number | null;
  lng?: number | null;
  linkCanonico?: string | null;
  linkCurtoPendente?: string | null;
  aviso?: string | null;
}

export interface RespostaExportacaoPasta {
  pastaFinal: string;
  fotosExportadas: number;
  arquivosTotais: number;
}
