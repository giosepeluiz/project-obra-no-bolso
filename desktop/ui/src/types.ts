export type TemaApp = "sistema" | "claro" | "escuro";
export type FonteApp = "pequeno" | "medio" | "grande" | "muito_grande";
export type IdiomaApp = "pt-BR" | "pt-PT" | "en-GB" | "es-ES";

export type TipoObra = "job" | "building";
export type EstadoObra = "prepared" | "in_progress" | "completed";
export type TipoNota = "note" | "request_client" | "alert" | "drawing" | "audio" | "video";
export type OrigemNota = "job" | "access";
export type ContextoFoto = "job" | "facade" | "draft" | "appliance" | "access" | "note" | "technical_drawing";
export type EstadoConferencia = "yes" | "missing" | "na";
export type ModoEquipamentosPredio = "building" | "apartment";
/** Como um equipamento do prédio vale num apartamento. */
export type EquipamentoNoApartamento = "same" | "different" | "none";

export interface EntradaHistorico<T> {
  version: number;
  value: T;
  updatedAt: string;
  updatedBy: string;
  reason: string;
}

export interface CampoVersionado<T> {
  value: T;
  createdAt: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
  history: EntradaHistorico<T>[];
}

export interface DadosObra {
  name: CampoVersionado<string>;
  fo: CampoVersionado<string>;
  quote: CampoVersionado<string>;
  client: CampoVersionado<string>;
  owner: CampoVersionado<string>;
  phone: CampoVersionado<string>;
  /** Ausente em obras antigas. */
  ownerPhone?: CampoVersionado<string>;
  contact: CampoVersionado<string>;
  material: CampoVersionado<string>;
  thickness: CampoVersionado<string>;
  edges: CampoVersionado<string>;
  installation: CampoVersionado<string>;
  details: CampoVersionado<string>;
  visitDate: CampoVersionado<string>;
  technician: CampoVersionado<string>;
  address: CampoVersionado<string>;
}

export interface Localizacao {
  expected?: {
    lat: number;
    lon: number;
    source: string;
    link: string;
    createdAt: string;
    updatedAt: string;
  } | null;
  captured?: {
    lat: number;
    lon: number;
    accuracyMeters: number;
    readings: number;
    manuallyAdjusted: boolean;
    capturedAt: string;
    updatedAt: string;
    address: string;
    postalCode: string;
    link: string;
  } | null;
  pendingShortLink?: string | null;
}

export interface Foto {
  id: string;
  context: ContextoFoto;
  file: string;
  fileId?: string | null;
  sha256: string;
  md5: string;
  bytes: number;
  format: string;
  originalJpegBytes?: number | null;
  capturedAt: string;
  updatedAt: string;
  device: string;
  uploadStatus: string;
  deletedAt?: string | null;
}

export interface VideoAcesso {
  id: string;
  file: string;
  fileId?: string | null;
  sha256: string;
  md5: string;
  bytes: number;
  durationMs: number;
  compressed: boolean;
  audioMuted: boolean;
  createdAt: string;
  updatedAt: string;
  device: string;
  uploadStatus: string;
  deletedAt?: string | null;
}

export interface DesenhoMeta {
  png: string;
  strokes: string;
  backgroundPhotoId?: string | null;
  grid: boolean;
}

export interface Nota {
  id: string;
  type: TipoNota;
  media?: { file: string; sha256?: string; bytes?: number; durationMs: number } | null;
  driveMediaFileId?: string | null;
  origin: OrigemNota;
  text: string;
  drawing?: DesenhoMeta | null;
  order?: number;
  createdAt: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
  syncedVersion?: number;
  history: EntradaHistorico<string>[];
  deletedAt?: string | null;
}

export interface Equipamento {
  id: string;
  category: string;
  label: string;
  brand: string;
  model: string;
  reference: string;
  installation: string;
  origin: "client" | "company";
  cutoutSize: string;
  notes: string;
  photos: string[];
  noteId?: string | null;
  linkedFrom?: { apartmentId: string; applianceId: string } | null;
  /** Num apartamento: equipamento do prédio que este substitui. */
  replacesApplianceId?: string | null;
  createdAt: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
  syncedVersion?: number;
  history: unknown[];
  deletedAt?: string | null;
}

export interface CategoriaEquipamento {
  id: string;
  label: string;
  group: string;
  factoryDefault: boolean;
  order: number;
  createdAt: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
  deletedAt?: string | null;
}

export interface Conferencia {
  ruler?: EstadoConferencia | null;
  centers?: EstadoConferencia | null;
  backsplashFiller?: EstadoConferencia | null;
  appliances?: EstadoConferencia | null;
  access?: EstadoConferencia | null;
  request?: EstadoConferencia | null;
  items?: Record<string, EstadoConferencia>;
  clientSignature?: string | null;
  signedAt?: string | null;
  updatedAt?: string | null;
}

export interface Apartamento {
  id: string;
  name: string;
  order: string;
  folderId?: string | null;
  photos: Foto[];
  notes: Nota[];
  review: Conferencia;
  appliances: Equipamento[];
  createdAt: string;
  updatedAt: string;
  deletedAt?: string | null;
}

export interface Predio {
  appliancesAt: ModoEquipamentosPredio;
  apartments: Apartamento[];
}

export interface Anexo {
  id: string;
  file: string;
  originalName: string;
  fileId?: string | null;
  sha256: string;
  bytes: number;
  createdAt: string;
  updatedAt: string;
  deletedAt?: string | null;
  /** "project" = projeto em obra (entregue na obra, não por e-mail). */
  kind?: string | null;
  /** Equipamento a que o PDF pertence (digitalizado no próprio equipamento). */
  applianceId?: string | null;
}

export interface Resposta {
  has: boolean | null;
  side: "left" | "right" | null;
  level: "easy" | "medium" | "hard" | null;
  notes: string;
}

export interface ItensObra {
  answers: Record<string, Resposta>;
}

export interface ItemCatalogo {
  brand: string;
  model: string;
  reference?: string;
  category?: string;
  cutout?: string;
  type?: string;
  info?: string;
}

export interface InfoBase {
  total: number;
  updatedAt: string | null;
}

export interface LeituraFoto {
  /** Vazio num quadro da câmera ainda não guardado. */
  path: string;
  words: PalavraLida[];
  /** Equipamento da lista de encastres escrito na etiqueta, sem dúvida. */
  match: ItemCatalogo | null;
  image: string;
}

/** Palavra lida e onde está na imagem (0 a 1). */
export interface PalavraLida { text: string; line: number; x: number; y: number; w: number; h: number }

export interface ItemChecklist {
  id: string;
  label: string;
  group: "bancada" | "logistica";
  type: "simNao" | "lado" | "nivel";
  factoryDefault: boolean;
  deletedAt: string | null;
}

export interface Obra {
  /** Num apartamento: a obra do prédio (ver data/building.ts). */
  buildingId?: string | null;
  /** Num apartamento: equipamentos do prédio que ele não tem. */
  hiddenAppliances?: string[] | null;
  items?: ItensObra;
  cycleAt?: string | null;
  /** Arquivada à mão (vale mesmo com "nunca arquivar"). */
  archivedAt?: string | null;
  /** Primeira foto, vídeo ou desenho (uso interno: ordem de medição). */
  measuredAt?: string | null;
  driveFolderId?: string | null;
  driveJobJsonId?: string | null;
  syncedVersion?: number;
  spreadsheetOnly?: boolean;
  /** Link da pasta da obra no Google Drive, vindo da coluna LINK da planilha. */
  sheetFolderLink?: string | null;
  schema: number;
  id: string;
  type: TipoObra;
  status: EstadoObra;
  origin: string;
  createdAt: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
  details: DadosObra;
  location: Localizacao;
  photos: Foto[];
  accessVideos: VideoAcesso[];
  appliances: Equipamento[];
  notes: Nota[];
  accessNoteIds: string[];
  review: Conferencia;
  building?: Predio | null;
  attachments: Anexo[];
  completion: {
    completedAt?: string | null;
    pendingItemsAtCompletion: string[];
    editedAfterCompletionAt?: string | null;
  };
  deletedAt?: string | null;
}

export interface ChaveConfig<T> {
  value: T;
  updatedAt: string;
  updatedBy: string;
  version: number;
}

export interface PlanilhaVinculada {
  spreadsheetId: string;
  name: string;
  owner: string;
  active: boolean;
  addedAt: string;
  lastReadAt?: string | null;
}

export interface Tecnico {
  id: string;
  name: string;
  deletedAt?: string | null;
}

export interface ConfigSincronizada {
  technicians?: { value: Tecnico[]; updatedAt: string; updatedBy: string; version: number } | null;
  schema: number;
  theme: ChaveConfig<string>;
  font: ChaveConfig<string>;
  language: ChaveConfig<string>;
  folderLanguage: ChaveConfig<string>;
  logo: ChaveConfig<{ file: string; fileId?: string | null; sha256: string } | null>;
  logoCorner: ChaveConfig<string>;
  jpegXl: ChaveConfig<boolean>;
  mobileData: ChaveConfig<boolean>;
  animations?: ChaveConfig<boolean> | null;
  scheduleTechnician: ChaveConfig<string>;
  spreadsheets: ChaveConfig<PlanilhaVinculada[]>;
  rootName: ChaveConfig<string>;
  checklistItems?: { value: ItemChecklist[] } | null;
  applianceCategories: ChaveConfig<CategoriaEquipamento[]>;
  /** Nome do código da obra (padrão "FO"; vazio = só o número). */
  jobCodeLabel?: ChaveConfig<string> | null;
  /** Checklist de conferência personalizado (ausente = lista de fábrica). */
  reviewChecklist?: ChaveConfig<ItemConferenciaConfig[]> | null;
  /** Minutos entre sincronias (0 = manual, 1440 = 1 vez por dia ao abrir; ausente = automático). */
  syncIntervalMinutes?: ChaveConfig<number> | null;
  /** Quando atualizar a base de encastres: ausente = ao abrir; 0 = a pedido; 1440 = por dia; 10080 = por semana. */
  baseRefreshMinutes?: ChaveConfig<number> | null;
  /** Dias até a obra ir sozinha para o Arquivo: ausente = 2; 0 = nunca. */
  archiveAfterDays?: ChaveConfig<number> | null;
  /** Ordem dos apartamentos: ausente = crescente; "desc", "measured" ou "pending". */
  apartmentOrder?: ChaveConfig<string> | null;
}

export interface ItemConferenciaConfig {
  id: string;
  group: string;
  /** Vazio em item de fábrica = texto traduzido do app. */
  label: string;
  builtIn?: boolean;
  order?: number;
  deletedAt?: string | null;
}

export interface ItemLixeira {
  itemId: string;
  type: string;
  jobId: string;
  jobName: string;
  description: string;
  originalPath: string;
  originalName: string;
  movedAt: string;
  movedBy: string;
}

export interface IndiceLixeira {
  schema: number;
  items: ItemLixeira[];
  updatedAt: string;
}

export interface StatusGoogleDrive {
  connected: boolean;
  configured: boolean;
  email?: string | null;
  rootFolderId?: string | null;
  rootFolderName: string;
}

export interface PlanilhaDrive {
  id: string;
  name: string;
}

/** `all` falso: só as planilhas já escolhidas; a leitura das outras não foi permitida. */
export interface ListaPlanilhas {
  all: boolean;
  files: PlanilhaDrive[];
}

export interface ResumoSincroniaDrive {
  syncedJobs: number;
  uploadedFiles: number;
  error?: string | null;
}

export interface ResumoPlanilhaSync {
  config: ConfigSincronizada;
  jobs: Obra[];
  title: string;
  sheetsRead: number;
  jobsFound: number;
  jobsImported: number;
  warning?: string | null;
}

export interface ScannerInfo {
  id: string;
  name: string;
}

export interface CapturaScannerInput {
  deviceId: string;
  dpi: number;
  widthCm: number;
  heightCm: number;
  optimize: boolean;
}

export interface ResultadoCapturaScanner {
  dataUrl: string;
  width: number;
  height: number;
  dpi: number;
}

export interface BootstrapApp {
  version: string;
  beta: boolean;
  os: string;
  arch: string;
  isPortable: boolean;
  dataDir: string;
  googleConnectedEmail?: string | null;
  googleConfigured?: boolean;
  googleRootFolderId?: string | null;
  googleName?: string | null;
  /** Foto da conta em `data:` (nunca um endereço externo, por causa da CSP). */
  googlePhoto?: string | null;
  /** Conta ligada, mas o acesso caiu: mostrar "Reconectar". */
  googleNeedsReconnect?: boolean;
  config: ConfigSincronizada;
  jobs: Obra[];
  trashCount: number;
  categoryUsage: Record<string, number>;
}

export interface RespostaCoordenada {
  valid: boolean;
  found: boolean;
  lat?: number | null;
  lng?: number | null;
  canonicalLink?: string | null;
  pendingShortLink?: string | null;
  warning?: string | null;
}

export interface RespostaExportacaoPasta {
  finalFolder: string;
  exportedPhotos: number;
  totalFiles: number;
}

export interface EstadoVerificacaoAtualizacao {
  currentVersion: string;
  available: boolean;
  noRelease: boolean;
  newVersion?: string | null;
  notes: string;
  pageUrl?: string | null;
  assetName?: string | null;
  assetUrl?: string | null;
  expectedSha256?: string | null;
  checkedAt: string;
}

export interface ResultadoAplicacaoAtualizacao {
  applied: boolean;
  filePath: string;
  computedSha256: string;
  message: string;
}
