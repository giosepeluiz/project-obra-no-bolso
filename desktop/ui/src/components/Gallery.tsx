// Galeria única: miniaturas, detalhes ou lista, cache em memória, filtros, vídeos, arrasto e menu de contexto.
import { useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import {
  IcoArquivo, IcoBaixar, IcoCaixa, IcoCaixaCerta, IcoCartoes, IcoCopiar,
  IcoDocumento, IcoElo, IcoFechar, IcoFileiras, IcoFora, IcoGirarDir,
  IcoGirarEsq, IcoImagem, IcoImprimir, IcoLista, IcoLixo, IcoPartilhar,
  IcoVDir, IcoVEsq,
} from "../icons";
import type { Anexo, CategoriaEquipamento, Foto, IdiomaApp, Obra, VideoAcesso } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { nomesDasFotos } from "../photoNames";
import { carregarComCache, chaveFotoCache, obterMidiaCache } from "../photoCache";
import { selecionarComTeclas } from "../data/selection";
import { useLaco } from "./useLasso";
import { MenuContexto, type EstadoMenuContexto, type ItemMenuContexto } from "./ContextMenu";
import { ListaVideos, type AcoesVideo } from "./VideoCard";
import { BotaoIcone, DuplaConfirmacao, SeloDrive, campo, estadoDriveFoto, type Pedido } from "./ui";

type Visao = "miniaturas" | "detalhes" | "lista";

export interface AcoesFoto extends AcoesVideo {
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onExportarFotos: (fotoIds: string[], emZip: boolean) => Promise<void>;
  onMoverFotoLixeira: (fotoId: string) => Promise<void>;
  onImprimirFoto?: (fotoId: string) => Promise<void>;
  /** Gira o arquivo das fotos: 90 para a direita, -90 para a esquerda. */
  onGirarFotos?: (fotoIds: string[], graus: number) => Promise<void>;
  /** PDFs: miniatura, página grande no visor e abrir no leitor do sistema. */
  onLerMiniaturaAnexo?: (obraId: string, anexoId: string) => Promise<string>;
  onLerPaginaAnexo?: (obraId: string, anexoId: string, largura: number) => Promise<string>;
  onAbrirAnexo?: (anexoId: string) => Promise<void>;
}

/**
 * PDFs entram na galeria como itens com id "pdf:<id do anexo>": a mesma grade, a mesma
 * seleção (Ctrl/Shift), o mesmo visor e as setas do teclado. O selo "PDF" os diferencia.
 */
const PREFIXO_PDF = "pdf:";
export const ehPdf = (id: string) => id.startsWith(PREFIXO_PDF);
const idAnexo = (id: string) => id.slice(PREFIXO_PDF.length);
function pdfComoFoto(a: Anexo): Foto {
  return {
    id: PREFIXO_PDF + a.id, context: "job", file: a.file, fileId: a.fileId ?? null, sha256: a.sha256, md5: "",
    bytes: a.bytes, format: "pdf", capturedAt: a.createdAt, updatedAt: a.updatedAt, device: "",
    uploadStatus: a.fileId ? "confirmado" : "preparado",
  };
}

// Tamanho das miniaturas (Ctrl + roda do mouse), guardado só neste computador.
const TAMANHO_MIN = 80;
const TAMANHO_MAX = 320;
const TAMANHO_PADRAO = 130;
const tamanhoInicial = (): number => {
  const n = Number(globalThis.localStorage?.getItem("obra.tamanhoMiniatura"));
  return Number.isFinite(n) && n >= TAMANHO_MIN && n <= TAMANHO_MAX ? n : TAMANHO_PADRAO;
};

const visaoInicial = (): Visao => {
  const v = globalThis.localStorage?.getItem("obra.visaoGaleria");
  return v === "detalhes" || v === "lista" ? v : "miniaturas";
};

export function Galeria({
  obra,
  fotos,
  videos = [],
  categorias = [],
  mostrarFiltros = false,
  barraFixa = false,
  filtroInicial = "todas",
  idioma,
  driveConectado = false,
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
  pdfs = [],
  nomesProntos,
  etiquetas = {},
  outroFiltro,
  escopo = "",
}: AcoesFoto & {
  obra: Obra;
  fotos: Foto[];
  /** PDFs mostrados junto das fotos (da obra e dos equipamentos). */
  pdfs?: Anexo[];
  videos?: VideoAcesso[];
  /** Nomes já calculados, quando as fotos são de mais de uma obra (prédio e apartamentos). */
  nomesProntos?: Record<string, string>;
  /** Texto curto sobre a miniatura (de que apartamento é a foto). */
  etiquetas?: Record<string, string>;
  /** Outro filtro, na mesma linha e antes do tipo de foto (apartamento). */
  outroFiltro?: ReactNode;
  /** Muda quando o outro filtro muda: a seleção e o tipo voltam ao início. */
  escopo?: string;
  categorias?: CategoriaEquipamento[];
  mostrarFiltros?: boolean;
  /** Barra de seleção presa no topo da área que rola (aba Fotos e vídeos). */
  barraFixa?: boolean;
  filtroInicial?: string;
  idioma: IdiomaApp;
  driveConectado?: boolean;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [visao, setVisao] = useState<Visao>(visaoInicial);
  const [filtro, setFiltro] = useState<string>(filtroInicial || "todas");
  const [marcadas, setMarcadas] = useState<string[]>([]);
  // Última foto clicada na seleção: ponto de partida do Shift + clique.
  const [ancora, setAncora] = useState<string | null>(null);
  const [urls, setUrls] = useState<Record<string, string>>({});
  const [aberta, setAberta] = useState<number | null>(null);
  const [grande, setGrande] = useState("");
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [menuCtx, setMenuCtx] = useState<EstadoMenuContexto | null>(null);
  const swipeX = useRef<number | null>(null);
  const [tamanho, setTamanho] = useState<number>(tamanhoInicial);
  const raiz = useRef<HTMLDivElement | null>(null);

  // Ctrl + roda muda o tamanho das miniaturas. O ouvinte não é passivo para impedir o zoom da janela.
  useEffect(() => {
    const el = raiz.current;
    if (!el) return;
    const roda = (e: WheelEvent) => {
      if (!e.ctrlKey) return;
      e.preventDefault();
      setTamanho((atual) => {
        const novo = Math.min(TAMANHO_MAX, Math.max(TAMANHO_MIN, atual + (e.deltaY < 0 ? 20 : -20)));
        globalThis.localStorage?.setItem("obra.tamanhoMiniatura", String(novo));
        return novo;
      });
    };
    el.addEventListener("wheel", roda, { passive: false });
    return () => el.removeEventListener("wheel", roda);
  });

  useEffect(() => {
    setFiltro(filtroInicial || "todas");
    setMarcadas([]);
    setAberta(null);
  }, [obra.id, filtroInicial, escopo]);

  const equipamentosAtivos = useMemo(
    () => obra.appliances.filter((e) => !e.deletedAt),
    [obra.appliances]
  );

  const opcoesEquipamento = useMemo(() => {
    const mapa = new Map<string, string>();
    for (const eq of equipamentosAtivos) {
      const cat = categorias.find((c) => c.id === eq.category);
      const rotulo = cat?.label || eq.label || eq.category;
      if (!mapa.has(eq.category)) mapa.set(eq.category, rotulo);
    }
    return Array.from(mapa.entries()).map(([id, rotulo]) => ({ id, rotulo }));
  }, [equipamentosAtivos, categorias]);

  // Fotos e PDFs numa lista só, na ordem em que aparecem (e em que as setas andam).
  const itens = useMemo(() => [...fotos, ...pdfs.map(pdfComoFoto)], [fotos, pdfs]);
  const pdfPorId = useMemo(() => new Map(pdfs.map((a) => [PREFIXO_PDF + a.id, a])), [pdfs]);

  const fotosFiltradas = useMemo(() => {
    if (!mostrarFiltros || filtro === "todas") return itens;
    if (filtro === "obra") {
      return itens.filter((f) => (ehPdf(f.id) ? !pdfPorId.get(f.id)?.applianceId : f.context === "job" || f.context === "facade" || f.context === "draft"));
    }
    if (filtro === "acesso") {
      return itens.filter((f) => !ehPdf(f.id) && f.context === "access");
    }
    if (filtro === "videos") return [];
    if (filtro.startsWith("eq:")) {
      const catId = filtro.slice(3);
      const doFiltro = equipamentosAtivos.filter((e) => e.category === catId);
      const idsFotosEq = new Set(doFiltro.flatMap((e) => e.photos ?? []));
      const idsEq = new Set(doFiltro.map((e) => e.id));
      return itens.filter((f) => (ehPdf(f.id) ? idsEq.has(pdfPorId.get(f.id)?.applianceId ?? "") : idsFotosEq.has(f.id)));
    }
    return itens;
  }, [itens, pdfPorId, mostrarFiltros, filtro, equipamentosAtivos]);

  const videosVisiveis = useMemo(() => {
    if (!mostrarFiltros) return videos;
    if (filtro === "todas" || filtro === "acesso" || filtro === "videos") return videos;
    return [];
  }, [videos, mostrarFiltros, filtro]);

  const nomes: Record<string, string> = { ...(nomesProntos ?? nomesDasFotos(obra)), ...Object.fromEntries(pdfs.map((a) => [PREFIXO_PDF + a.id, a.originalName])) };
  /** Foto pela rotina das fotos; PDF pela primeira página (pequena na grade, grande no visor). */
  const lerUrl = (id: string, mini: boolean): Promise<string> => {
    if (!ehPdf(id)) return onLerFotoUrl(obra.id, id, mini);
    if (onLerPaginaAnexo) return onLerPaginaAnexo(obra.id, idAnexo(id), mini ? 320 : 1400);
    return onLerMiniaturaAnexo ? onLerMiniaturaAnexo(obra.id, idAnexo(id)) : Promise.reject(new Error("sem leitor de PDF"));
  };
  // A chave inclui o arquivo: foto girada ganha arquivo novo e a miniatura velha não é reaproveitada.
  const chaveDe = (f: Foto) => `${f.id}|${f.file}`;
  const chave = fotosFiltradas.map(chaveDe).join(",");
  const selecionadas = marcadas.filter((id) => fotosFiltradas.some((f) => f.id === id));
  const atual = aberta === null ? undefined : fotosFiltradas[aberta];
  const laco = useLaco(raiz, selecionadas, setMarcadas, aberta === null);

  useEffect(() => {
    let vivo = true;
    // Miniaturas leves vêm da pasta `_thumbnails/` sem ocupar o cache de imagens em tela cheia.
    for (const k of chave ? chave.split(",") : []) {
      if (urls[k]) continue;
      const id = k.split("|")[0];
      void lerUrl(id, true).then(
        (u) => vivo && u && setUrls((a) => (a[k] === u ? a : { ...a, [k]: u })),
        () => {}
      );
    }
    return () => {
      vivo = false;
    };
  }, [obra.id, chave]);

  useEffect(() => {
    if (!atual) {
      setGrande("");
      return;
    }
    const cacheKey = chaveFotoCache(obra.id, chaveDe(atual), false);
    const hit = obterMidiaCache(cacheKey);
    if (hit) {
      setGrande(hit);
      return;
    }
    setGrande("");
    let vivo = true;
    void carregarComCache(cacheKey, () => lerUrl(atual.id, false)).then(
      (u) => vivo && setGrande(u),
      () => {}
    );
    return () => {
      vivo = false;
    };
  }, [obra.id, atual?.id, atual?.file]);

  function trocarVisao(v: Visao) {
    setVisao(v);
    globalThis.localStorage?.setItem("obra.visaoGaleria", v);
  }

  const marcar = (id: string) => {
    setMarcadas((a) => (a.includes(id) ? a.filter((x) => x !== id) : [...a, id]));
    setAncora(id);
  };

  // PDFs não vão para a Lixeira pela galeria; só as fotos da seleção.
  const apagar = (todos: string[]) => {
    const ids = todos.filter((id) => !ehPdf(id));
    if (ids.length === 0) return;
    setPedido({
      pergunta: t("fotos.confirmar_lixeira", { n: ids.length }),
      agir: async () => {
        for (const id of ids) await onMoverFotoLixeira(id);
        setMarcadas([]);
        setAberta(null);
      },
    });
  };

  useEffect(() => {
    const tecla = (e: KeyboardEvent) => {
      const alvo = e.target as HTMLElement | null;
      if (alvo && ["INPUT", "TEXTAREA", "SELECT"].includes(alvo.tagName) && e.key !== "Escape") return;
      if (pedido) return;
      if (aberta !== null) {
        if (e.key === "Escape") setAberta(null);
        if (e.key === "ArrowRight") setAberta(Math.min(aberta + 1, fotosFiltradas.length - 1));
        if (e.key === "ArrowLeft") setAberta(Math.max(aberta - 1, 0));
      } else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "a") {
        e.preventDefault();
        setMarcadas(fotosFiltradas.map((f) => f.id));
      } else if (e.key === "Escape") {
        setMarcadas([]);
      } else if (e.key === "Delete") {
        apagar(selecionadas);
      }
    };
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  });

  if (itens.length === 0 && videos.length === 0) return null;

  const abrirPdf = (id: string) => {
    if (onAbrirAnexo) void onAbrirAnexo(idAnexo(id));
  };

  const itensMenuFoto = (f: Foto): ItemMenuContexto[] => {
    const pdf = ehPdf(f.id);
    const itens: ItemMenuContexto[] = [];
    if (pdf && onAbrirAnexo) itens.push({ rotulo: t("pdf.abrir"), icone: IcoFora, agir: () => abrirPdf(f.id) });
    itens.push({ rotulo: t("comum.baixar"), icone: IcoBaixar, agir: () => onExportarFotos([f.id], false) });
    // "Baixar selecionadas" só aparece com seleção; inclui a foto clicada se ela não estiver marcada.
    if (selecionadas.length > 0) {
      const ids = selecionadas.includes(f.id) ? selecionadas : [...selecionadas, f.id];
      itens.push({ rotulo: t("fotos.baixar_selecionadas_n", { n: ids.length }), icone: IcoBaixar, agir: () => onExportarFotos(ids, false) });
      itens.push({ rotulo: t("fotos.baixar_zip"), icone: IcoArquivo, agir: () => onExportarFotos(ids, true) });
    }
    if (onGirarFotos && !pdf) {
      // Com seleção, gira todas as marcadas (e a clicada); sem seleção, só a clicada. PDF não gira.
      const alvo = (selecionadas.length > 0 ? (selecionadas.includes(f.id) ? selecionadas : [...selecionadas, f.id]) : [f.id]).filter((id) => !ehPdf(id));
      const n = alvo.length;
      itens.push({
        rotulo: n > 1 ? t("fotos.girar_direita_n", { n }) : t("fotos.girar_direita"),
        icone: IcoGirarDir,
        agir: () => onGirarFotos(alvo, 90),
      });
      itens.push({
        rotulo: n > 1 ? t("fotos.girar_esquerda_n", { n }) : t("fotos.girar_esquerda"),
        icone: IcoGirarEsq,
        agir: () => onGirarFotos(alvo, -90),
      });
    }
    if (onCopiarArquivo) {
      itens.push({ rotulo: t("menu_ctx.copiar"), icone: IcoCopiar, agir: () => (pdf ? onCopiarArquivo("attachment", idAnexo(f.id)) : onCopiarArquivo("photo", f.id)) });
    }
    if (onCopiarEnderecoDrive) {
      itens.push({ rotulo: t("menu_ctx.copiar_endereco"), icone: IcoElo, agir: () => onCopiarEnderecoDrive(f.fileId) });
    }
    if (onCompartilharArquivo && !pdf) {
      itens.push({ rotulo: t("menu_ctx.compartilhar"), icone: IcoPartilhar, agir: () => onCompartilharArquivo("photo", f.id) });
    }
    if (onImprimirFoto && !pdf) {
      itens.push({ rotulo: t("menu_ctx.imprimir"), icone: IcoImprimir, agir: () => onImprimirFoto(f.id) });
    }
    return itens;
  };

  const abrirMenuFoto = (e: React.MouseEvent, f: Foto) => {
    const itens = itensMenuFoto(f);
    if (itens.length === 0) return;
    e.preventDefault();
    setMenuCtx({ x: e.clientX, y: e.clientY, itens });
  };

  const todas = fotosFiltradas.length > 0 && selecionadas.length === fotosFiltradas.length;
  const detalhe = (f: Foto) =>
    `${formatarDataHora(f.capturedAt, idioma)} · ${Math.max(1, Math.round(f.bytes / 1024))} KB · ${f.format.toUpperCase()}`;

  // Com alguma foto marcada, o clique marca/desmarca em vez de abrir o visor.
  const emSelecao = selecionadas.length > 0;
  /** Clique simples abre (ou marca, com seleção); Ctrl marca/desmarca e Shift marca o intervalo, como no Windows. */
  const clicar = (f: Foto, i: number, e?: { ctrlKey: boolean; metaKey: boolean; shiftKey: boolean }) => {
    const teclas = { ctrl: Boolean(e?.ctrlKey || e?.metaKey), shift: Boolean(e?.shiftKey) };
    if (!emSelecao && !teclas.ctrl && !teclas.shift) {
      // Abrir também fixa a âncora: o próximo Shift + clique parte desta foto.
      setAncora(f.id);
      setAberta(i);
      return;
    }
    const res = selecionarComTeclas(fotosFiltradas.map((x) => x.id), selecionadas, ancora, f.id, teclas);
    setMarcadas(res.selecionadas);
    setAncora(res.ancora);
  };
  // Shift + clique não seleciona o texto da página.
  const semTextoNoShift = (e: { shiftKey: boolean; preventDefault: () => void }) => {
    if (e.shiftKey) e.preventDefault();
  };

  const miniatura = (f: Foto, i: number, classe: string) => {
    const url = urls[chaveDe(f)];
    return (
      <button type="button" onMouseDown={semTextoNoShift} onClick={(e) => clicar(f, i, e)} aria-label={nomes[f.id]} aria-pressed={emSelecao ? selecionadas.includes(f.id) : undefined} className={`shrink-0 cursor-pointer overflow-hidden bg-[var(--color-surface-muted)] ${classe}`}>
        {url ? (
          <img src={url} alt="" loading="lazy" className={`h-full w-full object-cover ${ehPdf(f.id) ? "bg-white object-top" : ""}`} />
        ) : (
          <span className="flex h-full w-full items-center justify-center">
            {ehPdf(f.id) ? (
              <IcoDocumento className="h-5 w-5 text-[var(--color-muted-foreground)]" aria-hidden="true" />
            ) : (
              <IcoImagem className="h-5 w-5 text-[var(--color-muted-foreground)]" aria-hidden="true" />
            )}
          </span>
        )}
      </button>
    );
  };

  const caixa = (f: Foto) => (
    <input type="checkbox" className="h-4 w-4 shrink-0 cursor-pointer" aria-label={`${t("fotos.selecionar")} ${nomes[f.id]}`} checked={selecionadas.includes(f.id)} onMouseDown={semTextoNoShift} onChange={() => {}} onClick={(e) => {
      // Na caixinha, Shift marca o intervalo somando ao que já está; sem Shift, inverte só esta.
      if (!e.shiftKey) return marcar(f.id);
      const res = selecionarComTeclas(fotosFiltradas.map((x) => x.id), selecionadas, ancora, f.id, { ctrl: true, shift: true });
      setMarcadas(res.selecionadas);
      setAncora(res.ancora);
    }} />
  );

  return (
    <div ref={raiz} className="space-y-3">
      {/* Barra fixa no topo da área que rola (as margens negativas cobrem o recuo do painel). */}
      <div className={`flex flex-wrap items-center justify-between gap-2 ${barraFixa ? "sticky -top-5 z-20 -mx-5 -mt-5 border-b border-[var(--color-border)] bg-[var(--color-surface)] px-5 py-3" : ""}`}>
        <div className="flex flex-wrap items-center gap-2">
          {fotosFiltradas.length > 0 && (
            <BotaoIcone rotulo={todas ? t("fotos.limpar_selecao") : t("fotos.selecionar_todas")} icone={todas ? IcoCaixaCerta : IcoCaixa} onClick={() => setMarcadas(todas ? [] : fotosFiltradas.map((f) => f.id))} />
          )}
          {outroFiltro}
          {mostrarFiltros && (
            <label className="flex items-center gap-2 text-sm font-medium">
              {outroFiltro ? t("galeria.tipo") : null}
            <select
              aria-label={t("galeria.tipo")}
              value={filtro}
              onChange={(e) => {
                setFiltro(e.target.value);
                setAberta(null);
                setMarcadas([]);
              }}
              className={`${campo} !w-auto min-w-44`}
            >
              <option value="todas">{t("galeria.filtro_todas")}</option>
              <option value="obra">{t("galeria.filtro_obra")}</option>
              <option value="acesso">{t("galeria.filtro_acesso")}</option>
              {videos.length > 0 && <option value="videos">{t("galeria.videos")}</option>}
              {opcoesEquipamento.map((op) => (
                <option key={op.id} value={`eq:${op.id}`}>{op.rotulo}</option>
              ))}
            </select>
            </label>
          )}
          {selecionadas.length > 0 && (
            <>
              <span role="status" className="px-1 text-xs font-semibold">{t("fotos.selecionadas_n", { n: selecionadas.length })}</span>
              <BotaoIcone rotulo={t("fotos.baixar_originais")} icone={IcoBaixar} onClick={() => void onExportarFotos(selecionadas, false)} />
              <BotaoIcone rotulo={t("fotos.baixar_zip")} icone={IcoArquivo} onClick={() => void onExportarFotos(selecionadas, true)} />
              {selecionadas.some((id) => !ehPdf(id)) && (
                <BotaoIcone rotulo={t("fotos.mover_lixeira")} icone={IcoLixo} perigo onClick={() => apagar(selecionadas)} />
              )}
            </>
          )}
        </div>
        {fotosFiltradas.length > 0 && (
          <div className="flex items-center gap-1">
            <BotaoIcone rotulo={t("fotos.vista_miniaturas")} icone={IcoCartoes} ativo={visao === "miniaturas"} onClick={() => trocarVisao("miniaturas")} />
            <BotaoIcone rotulo={t("fotos.vista_detalhes")} icone={IcoFileiras} ativo={visao === "detalhes"} onClick={() => trocarVisao("detalhes")} />
            <BotaoIcone rotulo={t("fotos.vista_lista")} icone={IcoLista} ativo={visao === "lista"} onClick={() => trocarVisao("lista")} />
          </div>
        )}
      </div>

      {fotosFiltradas.length > 0 && (visao === "miniaturas" ? (
        <ul className="grid gap-2" style={{ gridTemplateColumns: `repeat(auto-fill,minmax(${tamanho}px,1fr))` }}>
          {fotosFiltradas.map((f, i) => (
            <li
              key={f.id}
              data-laco={f.id}
              title={nomes[f.id]}
              onContextMenu={(e) => abrirMenuFoto(e, f)}
              className={`relative overflow-hidden rounded-lg border-2 ${selecionadas.includes(f.id) ? "border-[var(--color-primary)]" : "border-transparent"}`}
            >
              {miniatura(f, i, "block aspect-square w-full")}
              <span className="absolute top-1.5 left-1.5 flex">{caixa(f)}</span>
              {ehPdf(f.id) && <SeloPdf />}
              {etiquetas[f.id] && (
                <span className="pointer-events-none absolute bottom-1.5 left-1.5 max-w-[calc(100%-2.5rem)] truncate rounded bg-black/70 px-1.5 py-0.5 text-xs font-medium text-white">{etiquetas[f.id]}</span>
              )}
              {driveConectado && (
                <span className="pointer-events-none absolute right-1.5 bottom-1.5 flex">
                  <SeloDrive estado={estadoDriveFoto(f)} t={t} emMiniatura />
                </span>
              )}
            </li>
          ))}
        </ul>
      ) : (
        <ul className="divide-y divide-[var(--color-border)] rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)]">
          {fotosFiltradas.map((f, i) => (
            <li key={f.id} data-laco={f.id} onContextMenu={(e) => abrirMenuFoto(e, f)} className={`flex items-center gap-3 px-3 py-2 ${selecionadas.includes(f.id) ? "bg-[var(--status-info-bg)]" : ""}`}>
              {caixa(f)}
              {visao === "detalhes" && miniatura(f, i, "h-16 w-16 rounded-lg")}
              <button type="button" onMouseDown={semTextoNoShift} onClick={(e) => clicar(f, i, e)} className="min-w-0 flex-1 cursor-pointer text-left">
                <span className="flex min-w-0 items-center gap-1.5 text-sm font-medium">
                  {ehPdf(f.id) && <IcoDocumento className="h-4 w-4 shrink-0 text-[var(--color-muted-foreground)]" aria-label="PDF" />}
                  <span className="truncate">{nomes[f.id]}</span>
                </span>
                {visao === "detalhes" && <span className="block text-xs text-[var(--color-muted-foreground)]">{detalhe(f)}</span>}
              </button>
              {driveConectado && <SeloDrive estado={estadoDriveFoto(f)} t={t} />}
              <BotaoIcone rotulo={`${t("comum.baixar")} ${nomes[f.id]}`} icone={IcoBaixar} onClick={() => void onExportarFotos([f.id], false)} />
            </li>
          ))}
        </ul>
      ))}

      {videosVisiveis.length > 0 && (
        <section className="space-y-2 pt-2">
          <h3 className="text-sm font-bold">{t("galeria.videos")}</h3>
          <ListaVideos
            obraId={obra.id}
            videos={videosVisiveis}
            idioma={idioma}
            driveConectado={driveConectado}
            onLerVideoUrl={onLerVideoUrl}
            onCopiarArquivo={onCopiarArquivo}
            onCompartilharArquivo={onCompartilharArquivo}
            onCopiarEnderecoDrive={onCopiarEnderecoDrive}
            onBaixarVideo={onBaixarVideo}
          />
        </section>
      )}

      {atual && aberta !== null && (
        <div role="dialog" aria-modal="true" aria-label={nomes[atual.id]} className="visor fixed inset-0 z-40 flex flex-col bg-black/90 p-4 text-white">
          <div className="flex items-center justify-between gap-3 pb-3">
            <span className="min-w-0 truncate text-sm font-semibold">{nomes[atual.id]}</span>
            <div className="flex gap-1">
              {ehPdf(atual.id) && onAbrirAnexo && <BotaoIcone rotulo={t("pdf.abrir")} icone={IcoFora} onClick={() => abrirPdf(atual.id)} />}
              <BotaoIcone rotulo={t("comum.baixar")} icone={IcoBaixar} onClick={() => void onExportarFotos([atual.id], false)} />
              {!ehPdf(atual.id) && <BotaoIcone rotulo={t("comum.excluir")} icone={IcoLixo} onClick={() => apagar([atual.id])} />}
              <BotaoIcone rotulo={t("comum.fechar")} icone={IcoFechar} onClick={() => setAberta(null)} />
            </div>
          </div>
          <div
            className="flex min-h-0 flex-1 select-none items-center justify-center gap-3"
            onContextMenu={(e) => abrirMenuFoto(e, atual)}
            onPointerDown={(e) => { swipeX.current = e.clientX; }}
            onPointerUp={(e) => {
              if (swipeX.current === null) return;
              const dx = e.clientX - swipeX.current;
              swipeX.current = null;
              if (dx <= -50 && aberta < fotosFiltradas.length - 1) setAberta(aberta + 1);
              if (dx >= 50 && aberta > 0) setAberta(aberta - 1);
            }}
          >
            <BotaoIcone rotulo={t("fotos.anterior")} icone={IcoVEsq} disabled={aberta === 0} onClick={() => setAberta(aberta - 1)} />
            <div className="flex h-full min-w-0 flex-1 items-center justify-center">
              {grande ? (
                <img
                  src={grande}
                  alt={nomes[atual.id]}
                  draggable={false}
                  onDoubleClick={() => ehPdf(atual.id) && abrirPdf(atual.id)}
                  className={`max-h-full max-w-full object-contain ${ehPdf(atual.id) ? "bg-white" : ""}`}
                />
              ) : (
                <span className="text-sm">{t("comum.carregando")}</span>
              )}
            </div>
            <BotaoIcone rotulo={t("fotos.proxima")} icone={IcoVDir} disabled={aberta === fotosFiltradas.length - 1} onClick={() => setAberta(aberta + 1)} />
          </div>
        </div>
      )}
      {laco}
      <MenuContexto estado={menuCtx} onFechar={() => setMenuCtx(null)} />
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}

/** Selo no canto da miniatura que diferencia o PDF das fotos. */
function SeloPdf() {
  return (
    <span className="pointer-events-none absolute top-1.5 right-1.5 flex items-center gap-0.5 rounded bg-[#B3261E] px-1.5 py-0.5 text-[10px] font-bold tracking-wide text-white shadow">
      <IcoDocumento className="h-3 w-3" aria-hidden="true" />
      PDF
    </span>
  );
}
