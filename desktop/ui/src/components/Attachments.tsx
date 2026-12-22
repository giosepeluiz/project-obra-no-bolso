// Anexos da obra em miniaturas, como as fotos. O PDF abre no clique e tem menu no botão direito.
import { useEffect, useRef, useState } from "react";
import { IcoArquivo, IcoBaixar, IcoCertoCheio, IcoCopiar, IcoDocumento, IcoElo, IcoFechar, IcoFora } from "../icons";
import type { Anexo, IdiomaApp } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { selecionarComTeclas } from "../data/selection";
import { BotaoIcone } from "./ui";
import { useLaco } from "./useLasso";
import { MenuContexto, type EstadoMenuContexto, type ItemMenuContexto } from "./ContextMenu";

type Ler = (obraId: string, anexoId: string) => Promise<string>;

/** Ações opcionais: sem elas o cartão só mostra (como antes). */
export interface AcoesAnexo {
  onAbrir?: (anexoId: string) => void;
  onBaixar?: (anexoId: string) => void;
  onBaixarVarios?: (anexoIds: string[], emZip: boolean) => void;
  onCopiar?: (anexoId: string) => void;
  onCopiarEndereco?: (fileId?: string | null) => void;
}

const ehPdf = (a: Anexo) => /\.pdf$/i.test(a.originalName || a.file);

function Cartao({ obraId, anexo, idioma, ler, acoes, marcado, clicar, abrirMenu }: {
  obraId: string;
  anexo: Anexo;
  idioma: IdiomaApp;
  ler: Ler;
  acoes: AcoesAnexo;
  marcado: boolean;
  clicar: (e: React.MouseEvent) => void;
  abrirMenu: (e: React.MouseEvent, a: Anexo) => void;
}) {
  const [imagem, setImagem] = useState("");
  useEffect(() => {
    let atual = true;
    setImagem("");
    // Só os PDFs têm miniatura; um PDF ilegível fica com o ícone.
    if (ehPdf(anexo)) ler(obraId, anexo.id).then((url) => atual && setImagem(url), () => {});
    return () => {
      atual = false;
    };
  }, [obraId, anexo.id]);
  const conteudo = (
    <>
      <div className="relative flex aspect-square items-center justify-center bg-[var(--color-surface-muted)]">
        {imagem ? (
          <img src={imagem} alt={anexo.originalName} className="h-full w-full bg-white object-cover object-top" />
        ) : (
          <IcoDocumento className="h-10 w-10 text-[var(--color-muted-foreground)]" aria-hidden="true" />
        )}
        {ehPdf(anexo) && (
          <span className="pointer-events-none absolute top-1.5 right-1.5 flex items-center gap-0.5 rounded bg-[#B3261E] px-1.5 py-0.5 text-[10px] font-bold tracking-wide text-white shadow">
            <IcoDocumento className="h-3 w-3" aria-hidden="true" />
            PDF
          </span>
        )}
      </div>
      <p className="truncate px-2 pt-1.5 text-xs font-medium" title={anexo.originalName}>{anexo.originalName}</p>
      <p className="px-2 pb-1.5 text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(anexo.createdAt, idioma)}</p>
    </>
  );
  return (
    <li data-laco={anexo.id} onContextMenu={(e) => abrirMenu(e, anexo)} className={`relative overflow-hidden rounded-lg border-2 bg-[var(--color-surface)] ${marcado ? "border-[var(--color-primary)]" : "border-[var(--color-border)]"}`}>
      {marcado && <IcoCertoCheio className="absolute top-1.5 left-1.5 z-10 h-5 w-5 rounded-full bg-[var(--color-surface)] text-[var(--color-primary)]" aria-hidden="true" />}
      {acoes.onAbrir ? (
        <button type="button" onClick={clicar} aria-pressed={marcado} className="block w-full cursor-pointer text-left" aria-label={anexo.originalName}>
          {conteudo}
        </button>
      ) : (
        conteudo
      )}
    </li>
  );
}

export function Anexos({ obraId, anexos, idioma, ler, ...acoes }: AcoesAnexo & { obraId: string; anexos: Anexo[]; idioma: IdiomaApp; ler: Ler }) {
  const t = (k: string, v?: Record<string, string | number>) => traduzir(idioma, k, v);
  const raiz = useRef<HTMLDivElement>(null);
  const [marcados, setMarcados] = useState<string[]>([]);
  const [ancora, setAncora] = useState<string | null>(null);
  const ids = anexos.map((a) => a.id);
  const escolhidos = marcados.filter((id) => ids.includes(id));
  const laco = useLaco(raiz, escolhidos, setMarcados);
  useEffect(() => {
    const tecla = (e: KeyboardEvent) => e.key === "Escape" && setMarcados([]);
    window.addEventListener("keydown", tecla);
    return () => window.removeEventListener("keydown", tecla);
  }, []);
  /** Clique abre; com Ctrl, Shift ou já em seleção, marca, como nas fotos. */
  const clicar = (e: React.MouseEvent, a: Anexo) => {
    const teclas = { ctrl: e.ctrlKey || e.metaKey, shift: e.shiftKey };
    if (escolhidos.length === 0 && !teclas.ctrl && !teclas.shift) return acoes.onAbrir?.(a.id);
    const r = selecionarComTeclas(ids, escolhidos, ancora, a.id, teclas);
    setMarcados(r.selecionadas);
    setAncora(r.ancora);
  };
  const [menu, setMenu] = useState<EstadoMenuContexto | null>(null);
  if (anexos.length === 0) return null;
  const abrirMenu = (e: React.MouseEvent, a: Anexo) => {
    const itens: ItemMenuContexto[] = [];
    if (acoes.onAbrir) itens.push({ rotulo: t("pdf.abrir"), icone: IcoFora, agir: () => acoes.onAbrir!(a.id) });
    if (acoes.onBaixar) itens.push({ rotulo: t("comum.baixar"), icone: IcoBaixar, agir: () => acoes.onBaixar!(a.id) });
    if (acoes.onCopiar) itens.push({ rotulo: t("menu_ctx.copiar"), icone: IcoCopiar, agir: () => acoes.onCopiar!(a.id) });
    if (acoes.onCopiarEndereco) itens.push({ rotulo: t("menu_ctx.copiar_endereco"), icone: IcoElo, agir: () => acoes.onCopiarEndereco!(a.fileId) });
    if (itens.length === 0) return;
    e.preventDefault();
    setMenu({ x: e.clientX, y: e.clientY, itens });
  };
  return (
    <div ref={raiz}>
      {escolhidos.length > 0 && (
        <div className="mb-2 flex items-center gap-1">
          <span role="status" className="px-1 text-xs font-semibold">{t("fotos.selecionadas_n", { n: escolhidos.length })}</span>
          {acoes.onBaixarVarios && <BotaoIcone rotulo={t("fotos.baixar_originais")} icone={IcoBaixar} onClick={() => acoes.onBaixarVarios!(escolhidos, false)} />}
          {acoes.onBaixarVarios && <BotaoIcone rotulo={t("fotos.baixar_zip")} icone={IcoArquivo} onClick={() => acoes.onBaixarVarios!(escolhidos, true)} />}
          <BotaoIcone rotulo={t("comum.limpar_selecao")} icone={IcoFechar} onClick={() => setMarcados([])} />
        </div>
      )}
      <ul className="grid grid-cols-[repeat(auto-fill,minmax(9rem,1fr))] gap-3">
        {anexos.map((a) => (
          <Cartao key={a.id} obraId={obraId} anexo={a} idioma={idioma} ler={ler} acoes={acoes} marcado={escolhidos.includes(a.id)} clicar={(e) => clicar(e, a)} abrirMenu={abrirMenu} />
        ))}
      </ul>
      {laco}
      <MenuContexto estado={menu} onFechar={() => setMenu(null)} />
    </div>
  );
}
