// Anexos da obra em miniaturas, como as fotos.
import { useEffect, useState } from "react";
import { FileText } from "lucide-react";
import type { Anexo, IdiomaApp } from "../types";
import { formatarDataHora } from "../i18n";

type Ler = (obraId: string, anexoId: string) => Promise<string>;

function Cartao({ obraId, anexo, idioma, ler }: { obraId: string; anexo: Anexo; idioma: IdiomaApp; ler: Ler }) {
  const [imagem, setImagem] = useState("");
  useEffect(() => {
    let atual = true;
    setImagem("");
    // Só os PDFs têm miniatura; um PDF ilegível fica com o ícone.
    if (/\.pdf$/i.test(anexo.originalName)) ler(obraId, anexo.id).then((url) => atual && setImagem(url), () => {});
    return () => {
      atual = false;
    };
  }, [obraId, anexo.id]);
  return (
    <li className="overflow-hidden rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)]">
      <div className="flex aspect-square items-center justify-center bg-[var(--color-surface-muted)]">
        {imagem ? (
          <img src={imagem} alt={anexo.originalName} className="h-full w-full bg-white object-cover object-top" />
        ) : (
          <FileText className="h-10 w-10 text-[var(--color-muted-foreground)]" aria-hidden="true" />
        )}
      </div>
      <p className="truncate px-2 pt-1.5 text-xs font-medium" title={anexo.originalName}>{anexo.originalName}</p>
      <p className="px-2 pb-1.5 text-[11px] text-[var(--color-muted-foreground)]">{formatarDataHora(anexo.createdAt, idioma)}</p>
    </li>
  );
}

export function Anexos({ obraId, anexos, idioma, ler }: { obraId: string; anexos: Anexo[]; idioma: IdiomaApp; ler: Ler }) {
  if (anexos.length === 0) return null;
  return (
    <ul className="grid grid-cols-[repeat(auto-fill,minmax(9rem,1fr))] gap-3">
      {anexos.map((a) => (
        <Cartao key={a.id} obraId={obraId} anexo={a} idioma={idioma} ler={ler} />
      ))}
    </ul>
  );
}
