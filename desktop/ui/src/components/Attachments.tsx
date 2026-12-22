// Anexos da obra em miniaturas, como as fotos. O PDF abre no clique e tem menu no botão direito.
import { useEffect, useState } from "react";
import { Copy, Download, ExternalLink, FileText, Link2 } from "lucide-react";
import type { Anexo, IdiomaApp } from "../types";
import { formatarDataHora, traduzir } from "../i18n";
import { MenuContexto, type EstadoMenuContexto, type ItemMenuContexto } from "./ContextMenu";

type Ler = (obraId: string, anexoId: string) => Promise<string>;

/** Ações opcionais: sem elas o cartão só mostra (como antes). */
export interface AcoesAnexo {
  onAbrir?: (anexoId: string) => void;
  onBaixar?: (anexoId: string) => void;
  onCopiar?: (anexoId: string) => void;
  onCopiarEndereco?: (fileId?: string | null) => void;
}

const ehPdf = (a: Anexo) => /\.pdf$/i.test(a.originalName || a.file);

function Cartao({ obraId, anexo, idioma, ler, acoes, abrirMenu }: {
  obraId: string;
  anexo: Anexo;
  idioma: IdiomaApp;
  ler: Ler;
  acoes: AcoesAnexo;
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
          <FileText className="h-10 w-10 text-[var(--color-muted-foreground)]" aria-hidden="true" />
        )}
        {ehPdf(anexo) && (
          <span className="pointer-events-none absolute top-1.5 right-1.5 flex items-center gap-0.5 rounded bg-[#B3261E] px-1.5 py-0.5 text-[10px] font-bold tracking-wide text-white shadow">
            <FileText className="h-3 w-3" aria-hidden="true" />
            PDF
          </span>
        )}
      </div>
      <p className="truncate px-2 pt-1.5 text-xs font-medium" title={anexo.originalName}>{anexo.originalName}</p>
      <p className="px-2 pb-1.5 text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(anexo.createdAt, idioma)}</p>
    </>
  );
  return (
    <li onContextMenu={(e) => abrirMenu(e, anexo)} className="overflow-hidden rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)]">
      {acoes.onAbrir ? (
        <button type="button" onClick={() => acoes.onAbrir!(anexo.id)} className="block w-full cursor-pointer text-left" aria-label={anexo.originalName}>
          {conteudo}
        </button>
      ) : (
        conteudo
      )}
    </li>
  );
}

export function Anexos({ obraId, anexos, idioma, ler, ...acoes }: AcoesAnexo & { obraId: string; anexos: Anexo[]; idioma: IdiomaApp; ler: Ler }) {
  const t = (k: string) => traduzir(idioma, k);
  const [menu, setMenu] = useState<EstadoMenuContexto | null>(null);
  if (anexos.length === 0) return null;
  const abrirMenu = (e: React.MouseEvent, a: Anexo) => {
    const itens: ItemMenuContexto[] = [];
    if (acoes.onAbrir) itens.push({ rotulo: t("pdf.abrir"), icone: ExternalLink, agir: () => acoes.onAbrir!(a.id) });
    if (acoes.onBaixar) itens.push({ rotulo: t("comum.baixar"), icone: Download, agir: () => acoes.onBaixar!(a.id) });
    if (acoes.onCopiar) itens.push({ rotulo: t("menu_ctx.copiar"), icone: Copy, agir: () => acoes.onCopiar!(a.id) });
    if (acoes.onCopiarEndereco) itens.push({ rotulo: t("menu_ctx.copiar_endereco"), icone: Link2, agir: () => acoes.onCopiarEndereco!(a.fileId) });
    if (itens.length === 0) return;
    e.preventDefault();
    setMenu({ x: e.clientX, y: e.clientY, itens });
  };
  return (
    <>
      <ul className="grid grid-cols-[repeat(auto-fill,minmax(9rem,1fr))] gap-3">
        {anexos.map((a) => (
          <Cartao key={a.id} obraId={obraId} anexo={a} idioma={idioma} ler={ler} acoes={acoes} abrirMenu={abrirMenu} />
        ))}
      </ul>
      <MenuContexto estado={menu} onFechar={() => setMenu(null)} />
    </>
  );
}
