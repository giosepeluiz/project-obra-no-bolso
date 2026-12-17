// Galeria única: miniaturas, detalhes ou lista, com seleção, download e Lixeira.
import { useEffect, useState } from "react";
import { Archive, CheckSquare, ChevronLeft, ChevronRight, Download, Image as ImagemIcone, LayoutGrid, List, Rows3, Square, Trash2, X } from "lucide-react";
import type { Foto, IdiomaApp, Obra } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { nomesDasFotos } from "../photoNames";
import { BotaoIcone, DuplaConfirmacao, SeloDrive, estadoDriveFoto, type Pedido } from "./ui";

type Visao = "miniaturas" | "detalhes" | "lista";

export interface AcoesFoto {
  onLerFotoUrl: (obraId: string, fotoId: string, miniatura: boolean) => Promise<string>;
  onExportarFotos: (fotoIds: string[], emZip: boolean) => Promise<void>;
  onMoverFotoLixeira: (fotoId: string) => Promise<void>;
}

const visaoInicial = (): Visao => {
  const v = globalThis.localStorage?.getItem("obra.visaoGaleria");
  return v === "detalhes" || v === "lista" ? v : "miniaturas";
};

export function Galeria({ obra, fotos, idioma, driveConectado = false, onLerFotoUrl, onExportarFotos, onMoverFotoLixeira }: AcoesFoto & {
  obra: Obra;
  fotos: Foto[];
  idioma: IdiomaApp;
  driveConectado?: boolean;
}) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const [visao, setVisao] = useState<Visao>(visaoInicial);
  const [marcadas, setMarcadas] = useState<string[]>([]);
  const [urls, setUrls] = useState<Record<string, string>>({});
  const [aberta, setAberta] = useState<number | null>(null);
  const [grande, setGrande] = useState("");
  const [pedido, setPedido] = useState<Pedido | null>(null);

  const nomes = nomesDasFotos(obra);
  const chave = fotos.map((f) => f.id).join(",");
  const selecionadas = marcadas.filter((id) => fotos.some((f) => f.id === id));
  const atual = aberta === null ? undefined : fotos[aberta];

  useEffect(() => {
    let vivo = true;
    for (const id of chave ? chave.split(",") : []) {
      void onLerFotoUrl(obra.id, id, true).then((u) => vivo && u && setUrls((a) => ({ ...a, [id]: u })));
    }
    return () => {
      vivo = false;
    };
  }, [obra.id, chave]);

  useEffect(() => {
    setGrande("");
    if (!atual) return;
    let vivo = true;
    void onLerFotoUrl(obra.id, atual.id, false).then((u) => vivo && setGrande(u));
    return () => {
      vivo = false;
    };
  }, [obra.id, atual?.id]);

  function trocarVisao(v: Visao) {
    setVisao(v);
    globalThis.localStorage?.setItem("obra.visaoGaleria", v);
  }

  const marcar = (id: string) =>
    setMarcadas((a) => (a.includes(id) ? a.filter((x) => x !== id) : [...a, id]));

  const apagar = (ids: string[]) => {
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
        if (e.key === "ArrowRight") setAberta(Math.min(aberta + 1, fotos.length - 1));
        if (e.key === "ArrowLeft") setAberta(Math.max(aberta - 1, 0));
      } else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "a") {
        e.preventDefault();
        setMarcadas(fotos.map((f) => f.id));
      } else if (e.key === "Escape") {
        setMarcadas([]);
      } else if (e.key === "Delete") {
        apagar(selecionadas);
      }
    };
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  });

  if (fotos.length === 0) return null;

  const todas = selecionadas.length === fotos.length;
  const detalhe = (f: Foto) =>
    `${formatarDataHora(f.capturedAt, idioma)} · ${Math.max(1, Math.round(f.bytes / 1024))} KB · ${f.format.toUpperCase()}`;

  const miniatura = (f: Foto, i: number, classe: string) => (
    <button type="button" onClick={() => setAberta(i)} aria-label={nomes[f.id]} className={`shrink-0 cursor-pointer overflow-hidden bg-[var(--color-surface-muted)] ${classe}`}>
      {urls[f.id] ? (
        <img src={urls[f.id]} alt="" loading="lazy" className="h-full w-full object-cover" />
      ) : (
        <span className="flex h-full w-full items-center justify-center">
          <ImagemIcone className="h-5 w-5 text-[var(--color-muted-foreground)]" aria-hidden="true" />
        </span>
      )}
    </button>
  );

  const caixa = (f: Foto) => (
    <input type="checkbox" className="h-4 w-4 shrink-0 cursor-pointer" aria-label={`${t("fotos.selecionar")} ${nomes[f.id]}`} checked={selecionadas.includes(f.id)} onChange={() => marcar(f.id)} />
  );

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-1">
          <BotaoIcone rotulo={todas ? t("fotos.limpar_selecao") : t("fotos.selecionar_todas")} icone={todas ? CheckSquare : Square} onClick={() => setMarcadas(todas ? [] : fotos.map((f) => f.id))} />
          {selecionadas.length > 0 && (
            <>
              <span role="status" className="px-1 text-xs font-semibold">{t("fotos.selecionadas_n", { n: selecionadas.length })}</span>
              <BotaoIcone rotulo={t("fotos.baixar_originais")} icone={Download} onClick={() => void onExportarFotos(selecionadas, false)} />
              <BotaoIcone rotulo={t("fotos.baixar_zip")} icone={Archive} onClick={() => void onExportarFotos(selecionadas, true)} />
              <BotaoIcone rotulo={t("fotos.mover_lixeira")} icone={Trash2} perigo onClick={() => apagar(selecionadas)} />
            </>
          )}
        </div>
        <div className="flex items-center gap-1">
          <BotaoIcone rotulo={t("fotos.vista_miniaturas")} icone={LayoutGrid} ativo={visao === "miniaturas"} onClick={() => trocarVisao("miniaturas")} />
          <BotaoIcone rotulo={t("fotos.vista_detalhes")} icone={Rows3} ativo={visao === "detalhes"} onClick={() => trocarVisao("detalhes")} />
          <BotaoIcone rotulo={t("fotos.vista_lista")} icone={List} ativo={visao === "lista"} onClick={() => trocarVisao("lista")} />
        </div>
      </div>

      {visao === "miniaturas" ? (
        <ul className="grid grid-cols-[repeat(auto-fill,minmax(130px,1fr))] gap-2">
          {fotos.map((f, i) => (
            <li key={f.id} title={nomes[f.id]} className={`relative overflow-hidden rounded-lg border-2 ${selecionadas.includes(f.id) ? "border-[var(--color-primary)]" : "border-transparent"}`}>
              {miniatura(f, i, "block aspect-square w-full")}
              <span className="absolute top-1.5 left-1.5 flex">{caixa(f)}</span>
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
          {fotos.map((f, i) => (
            <li key={f.id} className="flex items-center gap-3 px-3 py-2">
              {caixa(f)}
              {visao === "detalhes" && miniatura(f, i, "h-16 w-16 rounded-lg")}
              <button type="button" onClick={() => setAberta(i)} className="min-w-0 flex-1 cursor-pointer text-left">
                <span className="block truncate text-sm font-medium">{nomes[f.id]}</span>
                {visao === "detalhes" && <span className="block text-xs text-[var(--color-muted-foreground)]">{detalhe(f)}</span>}
              </button>
              {driveConectado && <SeloDrive estado={estadoDriveFoto(f)} t={t} />}
              <BotaoIcone rotulo={`${t("comum.baixar")} ${nomes[f.id]}`} icone={Download} onClick={() => void onExportarFotos([f.id], false)} />
            </li>
          ))}
        </ul>
      )}

      {atual && aberta !== null && (
        <div role="dialog" aria-modal="true" aria-label={nomes[atual.id]} className="fixed inset-0 z-40 flex flex-col bg-black/90 p-4 text-white">
          <div className="flex items-center justify-between gap-3 pb-3">
            <span className="min-w-0 truncate text-sm font-semibold">{nomes[atual.id]}</span>
            <div className="flex gap-1">
              <BotaoIcone rotulo={t("comum.baixar")} icone={Download} onClick={() => void onExportarFotos([atual.id], false)} />
              <BotaoIcone rotulo={t("comum.excluir")} icone={Trash2} onClick={() => apagar([atual.id])} />
              <BotaoIcone rotulo={t("comum.fechar")} icone={X} onClick={() => setAberta(null)} />
            </div>
          </div>
          <div className="flex min-h-0 flex-1 items-center justify-center gap-3">
            <BotaoIcone rotulo={t("fotos.anterior")} icone={ChevronLeft} disabled={aberta === 0} onClick={() => setAberta(aberta - 1)} />
            <div className="flex h-full min-w-0 flex-1 items-center justify-center">
              {grande ? <img src={grande} alt={nomes[atual.id]} className="max-h-full max-w-full object-contain" /> : <span className="text-sm">{t("comum.carregando")}</span>}
            </div>
            <BotaoIcone rotulo={t("fotos.proxima")} icone={ChevronRight} disabled={aberta === fotos.length - 1} onClick={() => setAberta(aberta + 1)} />
          </div>
        </div>
      )}
      <DuplaConfirmacao pedido={pedido} t={t} onFechar={() => setPedido(null)} />
    </div>
  );
}
