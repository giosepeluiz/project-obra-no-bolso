// Tela de uma obra: cabeçalho com as ações, abas e conteúdo.
import { useEffect, useState } from "react";
import {
  Building2, Camera, CheckCircle2, ClipboardCheck, DoorOpen, FolderOutput, ImagePlus, ListChecks, Monitor, Plus, Ruler, Smartphone, StickyNote, Trash2, Upload, Wrench, Pencil, FileText, ScrollText, FolderOpen, ExternalLink,
} from "lucide-react";
import type {
  CategoriaEquipamento, Conferencia, ContextoFoto, IdiomaApp, ItemChecklist, ItemConferenciaConfig, Nota, Resposta,
  ModoEquipamentosPredio, Obra, RespostaCoordenada, TipoNota,
} from "../types";
import type { EquipamentoPayload, NotaDesenhoPayload, NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { codigoComRotulo, useRotuloCodigo } from "../jobLabel";
import { DesenhoCanvas } from "./DrawingCanvas";
import { Divisor } from "./Divider";
import { LAYOUT_PADRAO, LIMITES, larguraEmPx, limitar, mudarLayout, useLarguraJanela, useLayout } from "../layout";
import { Descartar } from "./DiscardDialog";
import { DesenhoTecnico, type ApiScannerObra } from "./TechnicalDrawing";
import { GravadorNota } from "./NoteMedia";
import type { ApiCatalogo } from "./ApplianceField";
import { ItensObraPainel } from "./JobItemsPanel";
import { Galeria } from "./Gallery";
import { Anexos, type AcoesAnexo } from "./Attachments";
import { NotasPainel } from "./NotesPanel";
import { AcessoPainel } from "./AccessPanel";
import { EquipamentosPainel } from "./AppliancesPanel";
import { DadosPainel } from "./DetailsPanel";
import { ConferenciaPainel } from "./ReviewPanel";
import { Relatorio } from "./ReportPanel";
import type { ListaTecnicos } from "./jobFields";
import { Abas, AbasLaterais, BotaoIcone, DuplaConfirmacao, Interruptor, Modal, SeloDrive, estadoDriveObra, Vazio, botaoPrimario, campo, cartao, type Pedido } from "./ui";

/** Só mostra o botão para um link https do Google Drive (a coluna LINK da planilha). */
export function linkPastaDrive(url?: string | null): boolean {
  if (!url) return false;
  try {
    const u = new URL(url);
    return u.protocol === "https:" && (u.hostname === "drive.google.com" || u.hostname === "docs.google.com");
  } catch {
    return false;
  }
}

type Aba = "fotos" | "desenho_tecnico" | "projeto" | "acesso" | "notas" | "equipamentos" | "itens" | "conferencia" | "relatorio" | "predio";

interface Props {
  obra: Obra;
  idioma: IdiomaApp;
  driveConectado?: boolean;
  sincronizandoDrive?: boolean;
  categorias: CategoriaEquipamento[];
  usoCategorias: Record<string, number>;
  onEnviarArquivos: (contexto: ContextoFoto, caminhos: string[], mutarAudio: boolean) => Promise<void>;
  onEscolherArquivos: (contexto: ContextoFoto, mutarAudio: boolean) => Promise<void>;
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onLerVideoUrl?: (obraId: string, videoId: string) => Promise<string>;
  onCopiarArquivo?: (tipo: "photo" | "video" | "attachment", id: string) => Promise<void>;
  onCompartilharArquivo?: (tipo: "photo" | "video", id: string) => Promise<void>;
  onImprimirFoto?: (fotoId: string) => Promise<void>;
  onCopiarEnderecoDrive?: (fileId?: string | null) => void;
  onBaixarVideo?: (videoId: string) => Promise<void>;
  onNotificar?: (texto: string) => void;
  onLerMiniaturaAnexo: (obraId: string, anexoId: string) => Promise<string>;
  onLerPaginaAnexo?: (obraId: string, anexoId: string, largura: number) => Promise<string>;
  onAbrirAnexo?: (anexoId: string) => Promise<void>;
  onExportarFotos: (fotoIds: string[], emZip: boolean) => Promise<void>;
  onExportarPastaObra: () => Promise<void>;
  onMoverFotoLixeira: (fotoId: string) => Promise<void>;
  onGirarFotos?: (fotoIds: string[], graus: number) => Promise<void>;
  onMoverObraLixeira: () => Promise<void>;
  onConcluirObra: () => Promise<void>;
  onAtualizarDados: (patch: Partial<NovaObraPayload>) => Promise<void>;
  scanner?: ApiScannerObra;
  onInterpretarCoordenadas: (entrada: string) => Promise<RespostaCoordenada>;
  onAdicionarNota: (tipo: TipoNota, texto: string, comoAcesso: boolean) => Promise<Obra>;
  onEditarNota: (notaId: string, texto: string) => Promise<void>;
  onExcluirNota: (notaId: string) => Promise<void>;
  onReordenarNotas?: (notaIds: string[]) => Promise<void>;
  onSalvarEquipamento: (payload: EquipamentoPayload, fotos?: string[]) => Promise<void>;
  catalogo: ApiCatalogo;
  tecnicos: ListaTecnicos;
  onExcluirEquipamento: (eqId: string) => Promise<void>;
  onAbrirGerenciarCategorias: () => void;
  onAtualizarConferencia: (conf: Conferencia) => Promise<void>;
  itensChecklist: ItemChecklist[];
  /** Checklist de conferência personalizado; ausente = padrão. */
  itensConferencia?: ItemConferenciaConfig[] | null;
  /** Pedido vindo da lista (menu de botão direito) para abrir a edição desta obra. */
  editarSolicitado?: { id: string; n: number } | null;
  onResponderItem: (itemId: string, resposta: Resposta) => Promise<void>;
  onGerenciarItens: () => void;
  onFotosEquipamento: (equipamentoId: string) => Promise<void>;
  onAdicionarApartamento: (nome: string) => Promise<void>;
  onAtualizarModoPredio: (modo: ModoEquipamentosPredio) => Promise<void>;
  onSalvarDesenho: (payload: NotaDesenhoPayload) => Promise<void>;
  logoEmpresaUrl?: string | null;
  onLerDesenho: (obraId: string, nomePng: string) => Promise<string>;
  onExportarPdf: (nome: string) => Promise<void>;
  onGravacao: (tipo: "audio" | "video", titulo: string, base64: string, duracaoMs: number) => Promise<void>;
  onLerGravacao: (notaId: string) => Promise<string>;
  onAbrirLink: (url: string) => void;
}

export function ObraDetalhe({
  obra,
  idioma,
  driveConectado = false,
  sincronizandoDrive = false,
  categorias,
  usoCategorias,
  onEnviarArquivos,
  onEscolherArquivos,
  onLerFotoUrl,
  onLerVideoUrl,
  onCopiarArquivo,
  onCompartilharArquivo,
  onImprimirFoto,
  onCopiarEnderecoDrive,
  onBaixarVideo,
  onNotificar,
  onLerMiniaturaAnexo,
  onLerPaginaAnexo,
  onAbrirAnexo,
  onExportarFotos,
  onExportarPastaObra,
  onMoverFotoLixeira,
  onGirarFotos,
  onMoverObraLixeira,
  onConcluirObra,
  onAtualizarDados,
  scanner,
  onInterpretarCoordenadas,
  onAdicionarNota,
  onEditarNota,
  onExcluirNota,
  onReordenarNotas,
  onSalvarEquipamento,
  catalogo,
  tecnicos,
  onExcluirEquipamento,
  onAbrirGerenciarCategorias,
  onAtualizarConferencia,
  itensChecklist,
  itensConferencia,
  editarSolicitado,
  onResponderItem,
  onGerenciarItens,
  onAdicionarApartamento,
  onAtualizarModoPredio,
  onSalvarDesenho,
  logoEmpresaUrl,
  onLerDesenho,
  onExportarPdf,
  onGravacao,
  onLerGravacao,
  onAbrirLink,
}: Props) {
  const rotuloCodigo = useRotuloCodigo();
  const [aba, setAba] = useState<Aba>("fotos");
  const [desenhando, setDesenhando] = useState(false);
  const [editandoDesenho, setEditandoDesenho] = useState<Nota | null>(null);
  const [desenhoAlterado, setDesenhoAlterado] = useState(false);
  // Lugar do botão de adicionar de cada aba, no cabeçalho.
  const [topo, setTopo] = useState<HTMLElement | null>(null);
  const [descartarDesenho, setDescartarDesenho] = useState(false);
  const [editandoDados, setEditandoDados] = useState(false);
  const [gravacao, setGravacao] = useState<{ tipo: "audio" | "video" } | null>(null);
  const [novaCategoria, setNovaCategoria] = useState<string | null>(null);
  const [filtroGaleria, setFiltroGaleria] = useState("todas");
  const [novoApt, setNovoApt] = useState("");
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);

  useEffect(() => {
    setAba("fotos");
    setDesenhando(false);
    setEditandoDados(false);
    setNovaCategoria(null);
    setFiltroGaleria("todas");
  }, [obra.id]);

  // Edição pedida pelo menu de botão direito da lista; vem depois do reinício acima.
  useEffect(() => {
    if (editarSolicitado && editarSolicitado.id === obra.id) setEditandoDados(true);
  }, [editarSolicitado?.n]);

  const fotos = obra.photos.filter((f) => !f.deletedAt && f.context !== "note" && f.context !== "technical_drawing");
  const videos = obra.accessVideos.filter((v) => !v.deletedAt);
  const desenhosTecnicos = obra.photos.filter((f) => !f.deletedAt && f.context === "technical_drawing");
  // PDFs da obra; os de um equipamento ficam no equipamento (voltam aqui se ele for apagado).
  const idsEquip = new Set(obra.appliances.filter((e) => !e.deletedAt).map((e) => e.id));
  const anexos = obra.attachments.filter((a) => !a.deletedAt && a.kind !== "project" && (!a.applianceId || !idsEquip.has(a.applianceId)));
  const projetos = obra.attachments.filter((a) => !a.deletedAt && a.kind === "project");
  // Na aba Fotos, os PDFs da obra e os dos equipamentos fazem parte da galeria.
  const ehArquivoPdf = (a: { originalName: string; file: string }) => /\.pdf$/i.test(a.originalName || a.file);
  const pdfsGaleria = obra.attachments.filter((a) => !a.deletedAt && a.kind !== "project" && ehArquivoPdf(a));
  const acoesFoto = {
    onLerFotoUrl,
    onExportarFotos,
    onMoverFotoLixeira,
    onGirarFotos,
    onLerVideoUrl,
    onCopiarArquivo,
    onCompartilharArquivo,
    onImprimirFoto,
    onCopiarEnderecoDrive,
    onBaixarVideo,
    onLerMiniaturaAnexo,
    onLerPaginaAnexo,
    onAbrirAnexo,
  };
  // PDFs fora da galeria (Projeto em obra e equipamentos): abrir no clique e menu no botão direito.
  const acoesAnexo: AcoesAnexo = {
    onAbrir: onAbrirAnexo ? (id) => void onAbrirAnexo(id) : undefined,
    onBaixar: (id) => void onExportarFotos([`pdf:${id}`], false),
    onCopiar: onCopiarArquivo ? (id) => void onCopiarArquivo("attachment", id) : undefined,
    onCopiarEndereco: onCopiarEnderecoDrive,
  };

  const criadaNoPc = obra.origin === "pc" || (!obra.origin && obra.status === "prepared");
  const OrigemIcone = criadaNoPc ? Monitor : Smartphone;
  const origemRotulo = t(criadaNoPc ? "obra.origem_pc" : "obra.origem_android");

  const painelItens = (grupos: ("bancada" | "logistica")[]) => (
    <ItensObraPainel
      key={obra.id}
      grupos={grupos}
      obra={obra}
      idioma={idioma}
      itens={itensChecklist}
      onResponder={onResponderItem}
      onGerenciar={onGerenciarItens}
      onAdicionarTomada={() => setNovaCategoria("tomada-bancada")}
      onAdicionarNota={async (texto, comoAcesso) => {
        await onAdicionarNota("note", texto, comoAcesso);
      }}
      onEditarNota={onEditarNota}
      onExcluirNota={onExcluirNota}
    />
  );

  // Seções da obra (as mesmas nas abas do topo e na barra da direita).
  const itensAbas = [
          { id: "fotos", rotulo: t("aba.fotos"), icone: Camera, selo: fotos.length + videos.length },
          { id: "desenho_tecnico", rotulo: t("desenho_tecnico.titulo"), icone: Ruler, selo: desenhosTecnicos.length },
          { id: "projeto", rotulo: t("projeto_obra.titulo"), icone: ScrollText, selo: projetos.length },
          { id: "acesso", rotulo: t("aba.acesso_obra"), icone: DoorOpen },
          { id: "notas", rotulo: t("notas.titulo"), icone: StickyNote },
          { id: "equipamentos", rotulo: t("equipamentos.titulo"), icone: Wrench },
          { id: "itens", rotulo: t("aba.itens"), icone: ClipboardCheck },
          { id: "conferencia", rotulo: t("aba.conferencia"), icone: ListChecks },
          { id: "relatorio", rotulo: t("aba.relatorio"), icone: FileText },
          ...(obra.type === "building" ? [{ id: "predio", rotulo: t("aba.predio"), icone: Building2 }] : []),
        ];

  // Onde ficam as seções e o tamanho da barra da direita (só deste computador).
  const layout = useLayout();
  const janela = useLarguraJanela();
  const larguraDireita = larguraEmPx(layout.direitaFracao, janela, LIMITES.direita);

  const principal =
    aba === "fotos"
      ? { rotulo: t("retificacao.enviar_arquivos_pc"), icone: ImagePlus, agir: () => void onEscolherArquivos("job", false) }
      : aba === "equipamentos"
        ? { rotulo: t("equipamentos.novo"), icone: Plus, agir: () => setNovaCategoria("") }
        : undefined;

  return (
    <div className="relative flex h-full min-h-0 flex-col">
      <header className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--color-border)] bg-[var(--color-surface)] px-5 py-3">
        <div className="min-w-0 flex-1">
          <div className="flex flex-nowrap items-center gap-2">
            <h1 className="min-w-0 truncate text-xl font-bold" title={obra.details.name.value}>{obra.details.name.value}</h1>
            {obra.status === "completed" && (
              <span className="shrink-0 rounded-md px-2 py-0.5 text-xs font-bold" style={{ backgroundColor: "var(--status-ok-bg)", color: "var(--status-ok-fg)" }}>
                {t("retificacao.estado_concluida")}
              </span>
            )}
            <span
              title={origemRotulo}
              aria-label={origemRotulo}
              className="inline-flex shrink-0 items-center text-[var(--color-muted-foreground)]"
            >
              <OrigemIcone className="h-4 w-4" aria-hidden="true" />
            </span>
            {(driveConectado || Boolean(obra.spreadsheetOnly)) && (
              <span className="shrink-0">
                <SeloDrive estado={estadoDriveObra(obra, sincronizandoDrive)} t={t} />
              </span>
            )}
          </div>
          <p className="text-xs text-[var(--color-muted-foreground)]">
            {obra.details.fo.value ? `${codigoComRotulo(obra.details.fo.value, rotuloCodigo)} · ` : ""}
            {t("comum.atualizado_em")}: {formatarDataHora(obra.updatedAt, idioma)}
          </p>
        </div>
        <div key={aba} className="anim-entrar flex items-center gap-1">
          <div ref={setTopo} className="contents" />
          {principal && (
            <button type="button" onClick={principal.agir} className={`mr-1 ${botaoPrimario}`}>
              <principal.icone className="h-4 w-4" aria-hidden="true" />
              {principal.rotulo}
            </button>
          )}
          <BotaoIcone rotulo={t("dados.editar")} icone={Pencil} onClick={() => setEditandoDados(true)} />
          <BotaoIcone rotulo={t("retificacao.exportar_pasta_pc")} icone={FolderOutput} onClick={() => void onExportarPastaObra()} />
          {obra.status !== "completed" && <BotaoIcone rotulo={t("retificacao.concluir")} icone={CheckCircle2} onClick={() => void onConcluirObra()} />}
          <BotaoIcone rotulo={t("retificacao.mover_lixeira")} icone={Trash2} perigo onClick={() => setPedido({ pergunta: t("retificacao.confirmar_lixeira"), agir: onMoverObraLixeira })} />
        </div>
      </header>

      {layout.modoAbas === "topo" && (
        <Abas
          nome={obra.details.name.value}
          ativo={aba}
          onIr={(id) => setAba(id as Aba)}
          itens={itensAbas}
          rotuloAnterior={t("layout.rolar_esquerda")}
          rotuloSeguinte={t("layout.rolar_direita")}
        />
      )}

      <div className="flex min-h-0 flex-1">

      <div
        className="flex min-h-0 min-w-0 flex-1 flex-col gap-4 overflow-y-auto p-5"
        onDragOver={(e) => e.preventDefault()}
        onDrop={(e) => {
          e.preventDefault();
          const caminhos = Array.from(e.dataTransfer.files)
            .map((f) => (f as File & { path?: string }).path)
            .filter((p): p is string => Boolean(p));
          if (aba === "fotos" && caminhos.length > 0) void onEnviarArquivos("job", caminhos, false);
          if (aba === "desenho_tecnico" && caminhos.length > 0) void onEnviarArquivos("technical_drawing", caminhos, false);
        }}
      >
        <GravadorNota key={`gravador-${obra.id}`} idioma={idioma} pedido={gravacao} onPedidoAtendido={() => setGravacao(null)} onGravado={(tipo, base64, ms) => onGravacao(tipo, "", base64, ms)} />

        {aba === "fotos" && (
          <>
            {fotos.length === 0 && videos.length === 0 && pdfsGaleria.length === 0 ? (
              <Vazio icone={Camera} texto={t("fotos.vazio")} />
            ) : (
              <Galeria
                obra={obra}
                fotos={fotos}
                pdfs={pdfsGaleria}
                videos={videos}
                categorias={categorias}
                mostrarFiltros
                barraFixa
                filtroInicial={filtroGaleria}
                idioma={idioma}
                driveConectado={driveConectado}
                {...acoesFoto}
              />
            )}
            <p className="flex items-center justify-center gap-1.5 text-xs text-[var(--color-muted-foreground)]">
              <Upload className="h-3.5 w-3.5" aria-hidden="true" />
              {t("fotos.enviar_ou_arrastar")}
            </p>
            <Anexos obraId={obra.id} anexos={anexos.filter((a) => !ehArquivoPdf(a))} idioma={idioma} ler={onLerMiniaturaAnexo} {...acoesAnexo} />
          </>
        )}

        {aba === "desenho_tecnico" && (
          <DesenhoTecnico
            topo={topo}
            obra={obra}
            idioma={idioma}
            driveConectado={driveConectado}
            onEnviar={() => void onEscolherArquivos("technical_drawing", false)}
            scanner={scanner}
            {...acoesFoto}
          />
        )}

        {aba === "acesso" && (
          <AcessoPainel
            topo={topo}
            key={obra.id}
            obra={obra}
            idioma={idioma}
            driveConectado={driveConectado}
            {...acoesFoto}
            logistica={painelItens(["logistica"])}
            onAtualizarDados={onAtualizarDados}
            onInterpretarCoordenadas={onInterpretarCoordenadas}
            onAbrirLink={onAbrirLink}
            onAdicionarNota={async (tipo, texto, comoAcesso) => {
              await onAdicionarNota(tipo, texto, comoAcesso);
            }}
            onFoto={() => void onEscolherArquivos("access", false)}
            onVideo={(mutar) => void onEscolherArquivos("access", mutar)}
          />
        )}

        {aba === "notas" && (
          <NotasPainel
            topo={topo}
            key={obra.id}
            obra={obra}
            idioma={idioma}
            driveConectado={driveConectado}
            {...acoesFoto}
            onAdicionarNota={async (tipo, texto, comoAcesso) => {
              await onAdicionarNota(tipo, texto, comoAcesso);
            }}
            onEditarNota={onEditarNota}
            onEditarDesenho={(n) => { setEditandoDesenho(n); setDesenhando(true); }}
            onLerDesenho={onLerDesenho}
            onExcluirNota={onExcluirNota}
            onReordenarNotas={onReordenarNotas}
            onNotificar={onNotificar}
            onLerGravacao={onLerGravacao}
            onDesenhar={() => { setEditandoDesenho(null); setDesenhando(true); }}
            onGravar={(tipo) => setGravacao({ tipo })}
            onFoto={() => void onEscolherArquivos("note", false)}
          />
        )}

        {(aba === "equipamentos" || novaCategoria !== null) && (
          <EquipamentosPainel
            key={obra.id}
            obra={obra}
            idioma={idioma}
            driveConectado={driveConectado}
            categorias={categorias}
            usoCategorias={usoCategorias}
            nova={novaCategoria}
            onNova={setNovaCategoria}
            onSalvarEquipamento={onSalvarEquipamento}
            onLerFotoUrl={onLerFotoUrl}
            onVerFotosCategoria={(catId) => {
              setFiltroGaleria(`eq:${catId}`);
              setAba("fotos");
            }}
            onAdicionarNota={async (tipo, texto, comoAcesso) => {
              await onAdicionarNota(tipo, texto, comoAcesso);
            }}
            onEditarNota={onEditarNota}
            onLerMiniaturaAnexo={onLerMiniaturaAnexo}
            acoesAnexo={acoesAnexo}
            catalogo={catalogo}
            onExcluirEquipamento={onExcluirEquipamento}
            onAbrirGerenciarCategorias={onAbrirGerenciarCategorias}
            ocultarLista={aba !== "equipamentos"}
          />
        )}

        {aba === "itens" && painelItens(["bancada", "logistica"])}

        {aba === "conferencia" && (
          <ConferenciaPainel obra={obra} idioma={idioma} onAtualizar={onAtualizarConferencia} itensConfig={itensConferencia} />
        )}

        {aba === "projeto" && (
          <div className="space-y-3">
            {linkPastaDrive(obra.sheetFolderLink) && (
              <div className="flex items-center gap-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-3">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-[var(--color-surface-muted)] text-[var(--color-primary)]">
                  <FolderOpen className="size-5" aria-hidden="true" />
                </span>
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-semibold">{t("projeto_obra.pasta_drive")}</p>
                  <p className="text-xs text-[var(--color-muted-foreground)]">{t("projeto_obra.pasta_drive_sub")}</p>
                </div>
                <button
                  type="button"
                  onClick={() => onAbrirLink(obra.sheetFolderLink!)}
                  className="inline-flex shrink-0 items-center gap-1.5 rounded-lg bg-[var(--color-primary)] px-3 py-2 text-sm font-medium text-[var(--color-on-primary)] hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--color-primary)]"
                >
                  <ExternalLink className="size-4" aria-hidden="true" />
                  {t("projeto_obra.abrir_drive")}
                </button>
              </div>
            )}
            {projetos.length === 0 ? (
              <Vazio icone={ScrollText} texto={t("projeto_obra.vazio_pc")} />
            ) : (
              <>
                <p className="text-sm text-[var(--color-muted-foreground)]">{t("projeto_obra.explicacao_pc")}</p>
                <Anexos obraId={obra.id} anexos={projetos} idioma={idioma} ler={onLerMiniaturaAnexo} {...acoesAnexo} />
              </>
            )}
          </div>
        )}

        {aba === "relatorio" && (
          <Relatorio key={obra.id} obra={obra} idioma={idioma} categorias={categorias} itens={itensChecklist} itensConferencia={itensConferencia} logoEmpresaUrl={logoEmpresaUrl} onLerFotoUrl={onLerFotoUrl} onLerDesenho={onLerDesenho} onExportarPdf={onExportarPdf} />
        )}

        {aba === "predio" && obra.building && (
          <section className={`${cartao} space-y-3`}>
            <Interruptor
              rotulo={t("predio.por_apartamento")}
              ligado={obra.building.appliancesAt === "apartment"}
              onMudar={(v) => void onAtualizarModoPredio(v ? "apartment" : "building")}
            />
            <div className="flex gap-2">
              <input aria-label={t("predio.adicionar_apartamento")} placeholder={t("predio.apartamento_placeholder")} value={novoApt} onChange={(e) => setNovoApt(e.target.value)} className={campo} />
              <button
                type="button"
                disabled={!novoApt.trim()}
                onClick={async () => {
                  await onAdicionarApartamento(novoApt);
                  setNovoApt("");
                }}
                className={botaoPrimario}
              >
                {t("comum.adicionar")}
              </button>
            </div>
            <ul className="divide-y divide-[var(--color-border)]">
              {obra.building.apartments.filter((a) => !a.deletedAt).map((a) => (
                <li key={a.id} className="flex items-center justify-between py-2 text-sm">
                  <span className="font-semibold">{a.name}</span>
                  <span className="text-xs text-[var(--color-muted-foreground)]">{formatarDataHora(a.createdAt, idioma)}</span>
                </li>
              ))}
            </ul>
          </section>
        )}
      </div>

      {layout.modoAbas === "direita" && (
        <>
          {layout.direitaAberta && (
            <Divisor
              lado="seguinte"
              rotulo={t("layout.redimensionar_abas")}
              largura={larguraDireita}
              min={LIMITES.direita.min}
              max={LIMITES.direita.max}
              mudar={(px) => mudarLayout({ direitaFracao: limitar(px, LIMITES.direita.min, LIMITES.direita.max) / janela })}
              redefinir={() => mudarLayout({ direitaFracao: LAYOUT_PADRAO.direitaFracao })}
            />
          )}
          <AbasLaterais
            nome={obra.details.name.value}
            ativo={aba}
            onIr={(id) => setAba(id as Aba)}
            itens={itensAbas}
            aberta={layout.direitaAberta}
            largura={larguraDireita}
            onAlternar={() => mudarLayout({ direitaAberta: !layout.direitaAberta })}
            rotuloAlternar={layout.direitaAberta ? t("layout.recolher_abas") : t("layout.expandir_abas")}
          />
        </>
      )}
      </div>

      {editandoDados && (
        <Modal largo titulo={t("dados.editar")} fechar={t("comum.fechar")} onFechar={() => setEditandoDados(false)}>
          <DadosPainel key={obra.id} obra={obra} idioma={idioma} tecnicos={tecnicos} onAtualizarDados={onAtualizarDados} />
        </Modal>
      )}

      {desenhando && (
        <Modal
          largo
          titulo={t("notas.tipo_desenho")}
          fechar={t("comum.fechar")}
          onFechar={() => (desenhoAlterado ? setDescartarDesenho(true) : (setDesenhando(false), setEditandoDesenho(null)))}
        >
          <DesenhoCanvas
            key={editandoDesenho?.id ?? "novo"}
            notaInicial={editandoDesenho}
            lerDesenho={onLerDesenho}
            onAlterado={setDesenhoAlterado}
            obraId={obra.id}
            idioma={idioma}
            fotos={fotos}
            carregarFotoUrl={onLerFotoUrl}
            onSalvarDesenho={async (p) => {
              await onSalvarDesenho(p);
              setDesenhoAlterado(false);
              setEditandoDesenho(null);
              setDesenhando(false);
            }}
          />
        </Modal>
      )}
      <Descartar
        aberto={descartarDesenho}
        t={t}
        onContinuar={() => setDescartarDesenho(false)}
        onDescartar={() => {
          setDescartarDesenho(false);
          setDesenhoAlterado(false);
          setEditandoDesenho(null);
          setDesenhando(false);
        }}
      />
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
