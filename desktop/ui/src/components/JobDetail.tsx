// Tela de uma obra: cabeçalho com as ações, abas e conteúdo.
import { useEffect, useState } from "react";
import {
  IcoBancada, IcoBancadaEquip, IcoCamera, IcoCelular, IcoCertoCheio, IcoDocumento,
  IcoEsquadro, IcoFora, IcoImagemMais, IcoLapis, IcoLixo, IcoMais,
  IcoMandar, IcoMonitor, IcoNota, IcoPasta, IcoPastaBaixa, IcoPastaSai, IcoPlanta,
  IcoPorta, IcoPrancheta, IcoPredio, IcoSubir, IcoVEsq,
} from "../icons";
import type {
  CategoriaEquipamento, Conferencia, ContextoFoto, IdiomaApp, ItemChecklist, ItemConferenciaConfig, Nota, Resposta,
  EquipamentoNoApartamento, Obra, RespostaCoordenada, TipoNota,
} from "../types";
import type { EquipamentoPayload, NotaDesenhoPayload, NovaObraPayload } from "../api/tauri";
import { formatarDataHora, traduzir } from "../i18n";
import { codigoComRotulo, useRotuloCodigo } from "../jobLabel";
import type { Passo } from "../data/jobSend";
import { EnviarObra } from "./SendJob";
import { DesenhoCanvas, esquecerRascunhoDesenho } from "./DrawingCanvas";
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
import { ApartamentosPainel, NovosApartamentosModal } from "./ApartmentsPanel";
import { obraEfetiva, obrasDaGaleria, ordenarApartamentos, type OrdemApartamentos } from "../data/building";
import { nomesDasFotos } from "../photoNames";
import type { ListaTecnicos } from "./jobFields";
import { Abas, AbasLaterais, BotaoIcone, DuplaConfirmacao, MenuAcao, Modal, SeloDrive, estadoDriveObra, Vazio, botaoPrimario, campo, type Pedido } from "./ui";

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
  /** Preenchido quando a obra é um apartamento. */
  predio?: Obra | null;
  /** Preenchido quando a obra é um prédio. */
  apartamentos?: Obra[];
  ordemApartamentos?: OrdemApartamentos;
  onOrdemApartamentos?: (ordem: OrdemApartamentos) => void;
  onAbrirObra: (id: string) => void;
  idioma: IdiomaApp;
  driveConectado?: boolean;
  sincronizandoDrive?: boolean;
  categorias: CategoriaEquipamento[];
  usoCategorias: Record<string, number>;
  /** `destinoId`: apartamento escolhido na galeria do prédio; ausente = esta obra. */
  onEnviarArquivos: (contexto: ContextoFoto, caminhos: string[], mutarAudio: boolean, destinoId?: string) => Promise<void>;
  onEscolherArquivos: (contexto: ContextoFoto, mutarAudio: boolean, destinoId?: string) => Promise<void>;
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
  onBaixarAnexos?: () => Promise<void>;
  onEnviarWhatsApp?: (passo: Passo, parte: number, texto: string) => Promise<{ files: number; missing: number }>;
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
  onAdicionarApartamentos: (nomes: string[]) => Promise<void>;
  onMarcarEquipamento: (equipamentoId: string, modo: EquipamentoNoApartamento) => Promise<Obra>;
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
  predio = null,
  apartamentos = [],
  ordemApartamentos = "asc",
  onOrdemApartamentos,
  onAbrirObra,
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
  onBaixarAnexos,
  onEnviarWhatsApp,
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
  onAdicionarApartamentos,
  onMarcarEquipamento,
  onSalvarDesenho,
  logoEmpresaUrl,
  onLerDesenho,
  onExportarPdf,
  onGravacao,
  onLerGravacao,
  onAbrirLink,
}: Props) {
  const rotuloCodigo = useRotuloCodigo();
  const [aba, setAba] = useState<Aba>(obra.type === "building" ? "predio" : "fotos");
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
  const [aptoGaleria, setAptoGaleria] = useState("todos");
  const [enviando, setEnviando] = useState(false);
  const [novosApts, setNovosApts] = useState(false);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);

  useEffect(() => {
    setAba(obra.type === "building" ? "predio" : "fotos");
    setNovosApts(false);
    setDesenhando(false);
    setEditandoDados(false);
    setNovaCategoria(null);
    setFiltroGaleria("todas");
    setAptoGaleria("todos");
  }, [obra.id]);

  // Edição pedida pelo menu de botão direito da lista; vem depois do reinício acima.
  useEffect(() => {
    if (editarSolicitado && editarSolicitado.id === obra.id) setEditandoDados(true);
  }, [editarSolicitado?.n]);

  // O apartamento com o que vem do prédio (só para mostrar; grava-se sempre em `obra`).
  const efetiva = obraEfetiva(obra, predio);
  const localDoPredio = Boolean(predio) && !obra.location.captured && !obra.location.expected;

  // Galeria: num prédio, as fotos de todos os apartamentos ou só as do escolhido no menu.
  const daGaleria = obrasDaGaleria(obra, apartamentos, aptoGaleria);
  const aptoEscolhido = daGaleria[0].id === obra.id ? undefined : daGaleria[0];
  const fotosDe = (o: Obra) => o.photos.filter((f) => !f.deletedAt && f.context !== "note" && f.context !== "technical_drawing");
  const fotos = daGaleria.flatMap(fotosDe);
  const videos = daGaleria.flatMap((o) => o.accessVideos.filter((v) => !v.deletedAt));
  const desenhosTecnicos = obra.photos.filter((f) => !f.deletedAt && f.context === "technical_drawing");
  // PDFs da obra; os de um equipamento ficam no equipamento (voltam aqui se ele for apagado).
  const idsEquip = new Set(obra.appliances.filter((e) => !e.deletedAt).map((e) => e.id));
  const anexos = obra.attachments.filter((a) => !a.deletedAt && a.kind !== "project" && (!a.applianceId || !idsEquip.has(a.applianceId)));
  const projetos = obra.attachments.filter((a) => !a.deletedAt && a.kind === "project");
  // Na aba Fotos, os PDFs da obra e os dos equipamentos fazem parte da galeria.
  const ehArquivoPdf = (a: { originalName: string; file: string }) => /\.pdf$/i.test(a.originalName || a.file);
  const pdfsDe = (o: Obra) => o.attachments.filter((a) => !a.deletedAt && a.kind !== "project" && ehArquivoPdf(a));
  const pdfsGaleria = daGaleria.flatMap(pdfsDe);
  const etiquetasGaleria = daGaleria.length > 1
    ? Object.fromEntries(daGaleria.slice(1).flatMap((a) => [...fotosDe(a).map((f) => f.id), ...pdfsDe(a).map((p) => `pdf:${p.id}`)].map((id) => [id, a.details.name.value])))
    : {};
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
    onBaixarVarios: (ids, emZip) => void onExportarFotos(ids.map((id) => `pdf:${id}`), emZip),
    onCopiar: onCopiarArquivo ? (id) => void onCopiarArquivo("attachment", id) : undefined,
    onCopiarEndereco: onCopiarEnderecoDrive,
  };

  // No relatório e no PDF, o apartamento sai com o nome do prédio à frente.
  const paraRelatorio = predio
    ? { ...efetiva, details: { ...efetiva.details, name: { ...obra.details.name, value: `${predio.details.name.value} · ${obra.details.name.value}` } } }
    : obra;

  const criadaNoPc = obra.origin === "pc" || (!obra.origin && obra.status === "prepared");
  const OrigemIcone = criadaNoPc ? IcoMonitor : IcoCelular;
  const origemRotulo = t(criadaNoPc ? "obra.origem_pc" : "obra.origem_android");

  const painelItens = (grupos: ("bancada" | "logistica")[]) => (
    <ItensObraPainel
      key={obra.id}
      grupos={grupos}
      obra={efetiva}
      proprias={predio ? (obra.items?.answers ?? {}) : undefined}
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
          ...(obra.type === "building" ? [{ id: "predio", rotulo: t("aba.predio"), icone: IcoPredio, selo: apartamentos.length }] : []),
          { id: "fotos", rotulo: t("aba.fotos"), icone: IcoCamera, selo: fotos.length + videos.length },
          { id: "desenho_tecnico", rotulo: t("desenho_tecnico.titulo"), icone: IcoEsquadro, selo: desenhosTecnicos.length },
          { id: "projeto", rotulo: t("projeto_obra.titulo"), icone: IcoPlanta, selo: projetos.length },
          { id: "acesso", rotulo: t("aba.acesso_obra"), icone: IcoPorta },
          { id: "notas", rotulo: t("notas.titulo"), icone: IcoNota },
          { id: "equipamentos", rotulo: t("equipamentos.titulo"), icone: IcoBancadaEquip },
          { id: "itens", rotulo: t("aba.itens"), icone: IcoBancada },
          { id: "conferencia", rotulo: t("aba.conferencia"), icone: IcoPrancheta },
          { id: "relatorio", rotulo: t("aba.relatorio"), icone: IcoDocumento },
        ];

  // Onde ficam as seções e o tamanho da barra da direita (só deste computador).
  const layout = useLayout();
  const janela = useLarguraJanela();
  const larguraDireita = larguraEmPx(layout.direitaFracao, janela, LIMITES.direita);

  const principal =
    aba === "fotos"
      ? { rotulo: t("retificacao.enviar_arquivos_pc"), icone: IcoImagemMais, agir: () => void onEscolherArquivos("job", false, aptoEscolhido?.id) }
      : aba === "equipamentos"
        ? { rotulo: t("equipamentos.novo"), icone: IcoMais, agir: () => setNovaCategoria("") }
        : aba === "predio"
          ? { rotulo: t("predio.adicionar"), icone: IcoMais, agir: () => setNovosApts(true) }
          : undefined;

  // A ordem escolhida vale na tela; relatório e pastas ficam sempre na crescente.
  const aptosNaOrdem = ordenarApartamentos(apartamentos, ordemApartamentos);
  const seletorApto = apartamentos.length > 0 ? (
    <div className="flex flex-wrap items-center gap-2">
      <label htmlFor="galeria-apartamento" className="text-sm font-medium">{t("predio.galeria_de")}</label>
      <select
        id="galeria-apartamento"
        value={aptoEscolhido?.id ?? (aptoGaleria === "predio" ? "predio" : "todos")}
        onChange={(e) => {
          setAptoGaleria(e.target.value);
          setFiltroGaleria("todas");
        }}
        className={`${campo} !w-auto min-w-44`}
      >
        <option value="todos">{t("predio.galeria_todos")}</option>
        <option value="predio">{t("predio.galeria_so_predio")} ({fotosDe(obra).length})</option>
        {aptosNaOrdem.map((a) => (
          <option key={a.id} value={a.id}>{a.details.name.value} ({fotosDe(a).length})</option>
        ))}
      </select>
      {aptoEscolhido && (
        <button type="button" onClick={() => onAbrirObra(aptoEscolhido.id)} className="inline-flex items-center gap-1.5 rounded-lg border border-[var(--color-border)] px-3 py-2 text-sm font-medium hover:bg-[var(--color-surface-muted)] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--color-primary)]">
          <IcoPorta className="size-4" aria-hidden="true" />
          {t("predio.galeria_abrir")}
        </button>
      )}
    </div>
  ) : null;

  return (
    <div className="relative flex h-full min-h-0 gap-3">
      <div className="painel flex min-w-0 flex-1 flex-col overflow-hidden">
      <header className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--color-border)] bg-[var(--color-surface)] px-5 py-3">
        <div className="min-w-0 flex-1">
          {predio && (
            <button
              type="button"
              title={t("predio.voltar_predio")}
              onClick={() => onAbrirObra(predio.id)}
              className="-ml-1.5 flex max-w-full cursor-pointer items-center gap-0.5 rounded-md py-0.5 pr-1.5 text-xs font-semibold text-[var(--color-primary)] hover:bg-[var(--color-surface-muted)]"
            >
              <IcoVEsq className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span className="truncate">{predio.details.name.value}</span>
            </button>
          )}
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
            {efetiva.details.fo.value ? `${codigoComRotulo(efetiva.details.fo.value, rotuloCodigo)} · ` : ""}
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
          <BotaoIcone rotulo={t("dados.editar")} icone={IcoLapis} onClick={() => setEditandoDados(true)} />
          {onBaixarAnexos && (
            <MenuAcao
              estreito
              paraBaixo
              semBorda
              rotulo={t("envio.baixar_ou_enviar")}
              icone={IcoPastaBaixa}
              itens={[
                { rotulo: t("envio.baixar"), icone: IcoPastaBaixa, agir: () => void onBaixarAnexos() },
                ...(onEnviarWhatsApp ? [{ rotulo: t("envio.titulo"), icone: IcoMandar, agir: () => setEnviando(true) }] : []),
              ]}
            />
          )}
          <BotaoIcone rotulo={t("retificacao.exportar_pasta_pc")} icone={IcoPastaSai} onClick={() => void onExportarPastaObra()} />
          {obra.status !== "completed" && <BotaoIcone rotulo={t("retificacao.concluir")} icone={IcoCertoCheio} onClick={() => void onConcluirObra()} />}
          <BotaoIcone rotulo={t("retificacao.mover_lixeira")} icone={IcoLixo} perigo onClick={() => setPedido({ pergunta: t(predio ? "predio.confirmar_lixeira_apto" : obra.type === "building" ? "predio.confirmar_lixeira" : "retificacao.confirmar_lixeira"), agir: onMoverObraLixeira })} />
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

      <div
        className="flex min-h-0 min-w-0 flex-1 flex-col gap-4 overflow-y-auto p-5"
        onDragOver={(e) => e.preventDefault()}
        onDrop={(e) => {
          e.preventDefault();
          const caminhos = Array.from(e.dataTransfer.files)
            .map((f) => (f as File & { path?: string }).path)
            .filter((p): p is string => Boolean(p));
          if (aba === "fotos" && caminhos.length > 0) void onEnviarArquivos("job", caminhos, false, aptoEscolhido?.id);
          if (aba === "desenho_tecnico" && caminhos.length > 0) void onEnviarArquivos("technical_drawing", caminhos, false);
        }}
      >
        <GravadorNota key={`gravador-${obra.id}`} idioma={idioma} pedido={gravacao} onPedidoAtendido={() => setGravacao(null)} onGravado={(tipo, base64, ms) => onGravacao(tipo, "", base64, ms)} />

        {aba === "fotos" && (
          <>
            {fotos.length === 0 && videos.length === 0 && pdfsGaleria.length === 0 ? (
              <>
                {seletorApto}
                <Vazio icone={IcoCamera} texto={t(apartamentos.length > 0 ? "predio.galeria_vazia" : "fotos.vazio")} />
              </>
            ) : (
              <Galeria
                escopo={aptoGaleria}
                outroFiltro={seletorApto}
                obra={apartamentos.length > 0 ? { ...obra, appliances: daGaleria.flatMap((o) => o.appliances) } : obra}
                nomesProntos={apartamentos.length > 0 ? Object.assign({}, ...daGaleria.map(nomesDasFotos)) : undefined}
                etiquetas={etiquetasGaleria}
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
              <IcoSubir className="h-3.5 w-3.5" aria-hidden="true" />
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
            obra={efetiva}
            localDoPredio={localDoPredio}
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
            predio={predio}
            valeParaTodos={apartamentos.length > 0}
            onMarcarNoApartamento={onMarcarEquipamento}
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
          <ConferenciaPainel obra={efetiva} idioma={idioma} onAtualizar={onAtualizarConferencia} itensConfig={itensConferencia} />
        )}

        {aba === "projeto" && (
          <div className="space-y-3">
            {linkPastaDrive(efetiva.sheetFolderLink) && (
              <div className="flex items-center gap-3 rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] p-3">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-[var(--color-surface-muted)] text-[var(--color-primary)]">
                  <IcoPasta className="size-5" aria-hidden="true" />
                </span>
                <div className="min-w-0 flex-1">
                  <p className="text-sm font-semibold">{t("projeto_obra.pasta_drive")}</p>
                  <p className="text-xs text-[var(--color-muted-foreground)]">{t("projeto_obra.pasta_drive_sub")}</p>
                </div>
                <button
                  type="button"
                  onClick={() => onAbrirLink(efetiva.sheetFolderLink!)}
                  className="inline-flex shrink-0 items-center gap-1.5 rounded-lg bg-[var(--color-primary)] px-3 py-2 text-sm font-medium text-[var(--color-on-primary)] hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--color-primary)]"
                >
                  <IcoFora className="size-4" aria-hidden="true" />
                  {t("projeto_obra.abrir_drive")}
                </button>
              </div>
            )}
            {projetos.length === 0 ? (
              <Vazio icone={IcoPlanta} texto={t("projeto_obra.vazio_pc")} />
            ) : (
              <>
                <p className="text-sm text-[var(--color-muted-foreground)]">{t("projeto_obra.explicacao_pc")}</p>
                <Anexos obraId={obra.id} anexos={projetos} idioma={idioma} ler={onLerMiniaturaAnexo} {...acoesAnexo} />
              </>
            )}
          </div>
        )}

        {aba === "relatorio" && (
          <Relatorio key={obra.id} obra={paraRelatorio} apartamentos={apartamentos} idioma={idioma} categorias={categorias} itens={itensChecklist} itensConferencia={itensConferencia} logoEmpresaUrl={logoEmpresaUrl} onLerFotoUrl={onLerFotoUrl} onLerDesenho={onLerDesenho} onExportarPdf={onExportarPdf} />
        )}

        {aba === "predio" && (
          <ApartamentosPainel predio={obra} apartamentos={aptosNaOrdem} itens={itensChecklist} idioma={idioma} ordem={ordemApartamentos} onOrdem={onOrdemApartamentos} onAbrir={onAbrirObra} />
        )}
      </div>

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

      {editandoDados && (
        <Modal largo titulo={t("dados.editar")} fechar={t("comum.fechar")} onFechar={() => setEditandoDados(false)}>
          <DadosPainel key={obra.id} obra={obra} predio={predio} idioma={idioma} tecnicos={tecnicos} onAtualizarDados={onAtualizarDados} />
        </Modal>
      )}

      {desenhando && (
        <DesenhoCanvas
          key={editandoDesenho?.id ?? "novo"}
          notaInicial={editandoDesenho}
          lerDesenho={onLerDesenho}
          onAlterado={setDesenhoAlterado}
          onFechar={() => (desenhoAlterado ? setDescartarDesenho(true) : (setDesenhando(false), setEditandoDesenho(null)))}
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
      )}
      {enviando && onEnviarWhatsApp && <EnviarObra obra={obra} efetiva={efetiva} apartamentos={obra.type === "building" ? apartamentos : []} t={t} onEnviar={onEnviarWhatsApp} onFechar={() => setEnviando(false)} />}
      {novosApts && <NovosApartamentosModal idioma={idioma} existentes={apartamentos.map((a) => a.details.name.value)} onAdicionar={onAdicionarApartamentos} onFechar={() => setNovosApts(false)} />}
      <Descartar
        aberto={descartarDesenho}
        t={t}
        onContinuar={() => setDescartarDesenho(false)}
        onDescartar={() => {
          setDescartarDesenho(false);
          setDesenhoAlterado(false);
          esquecerRascunhoDesenho(obra.id, editandoDesenho?.id);
          setEditandoDesenho(null);
          setDesenhando(false);
        }}
      />
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
