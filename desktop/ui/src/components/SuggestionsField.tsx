// Campo de texto com sugestões: setas escolhem, Enter preenche.
import { useState } from "react";
import { campo } from "./ui";

export interface Opcao {
  id: string;
  titulo: string;
  detalhe?: string;
  escolher: () => void;
}

export function CampoSugestoes({ rotulo, valor, onMudar, opcoes }: {
  rotulo: string;
  valor: string;
  onMudar: (v: string) => void;
  opcoes: Opcao[];
}) {
  const [aberto, setAberto] = useState(false);
  const [ativo, setAtivo] = useState(0);
  // Uma marca já escrita por inteiro não se volta a sugerir; modelos e referências sim, para preencher o resto.
  const itens = aberto && !(opcoes.length === 1 && !opcoes[0].detalhe && opcoes[0].titulo === valor) ? opcoes.slice(0, 30) : [];

  const escolher = (o: Opcao) => {
    o.escolher();
    setAberto(false);
  };

  return (
    <div className="relative">
      <input
        role="combobox"
        aria-expanded={itens.length > 0}
        aria-label={rotulo}
        placeholder={rotulo}
        value={valor}
        maxLength={120}
        onFocus={() => {
          setAberto(true);
          setAtivo(0);
        }}
        onClick={() => setAberto(true)}
        onChange={(e) => {
          onMudar(e.target.value);
          setAberto(true);
          setAtivo(0);
        }}
        onBlur={() => setAberto(false)}
        onKeyDown={(e) => {
          if (itens.length === 0) return;
          if (e.key === "ArrowDown" || e.key === "ArrowUp") {
            e.preventDefault();
            setAtivo((a) => (a + (e.key === "ArrowDown" ? 1 : itens.length - 1)) % itens.length);
          } else if (e.key === "Enter") {
            e.preventDefault();
            escolher(itens[Math.min(ativo, itens.length - 1)]);
          } else if (e.key === "Escape") {
            e.stopPropagation();
            setAberto(false);
          }
        }}
        className={`${campo} w-full`}
      />
      {itens.length > 0 && (
        <ul role="listbox" aria-label={rotulo} className="absolute left-0 z-20 mt-1 max-h-56 w-max min-w-full max-w-[26rem] overflow-auto rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] p-1 shadow-lg">
          {itens.map((o, n) => (
            <li
              key={o.id}
              role="option"
              aria-selected={n === ativo}
              // mousedown: escolhe antes de o campo perder o foco.
              onMouseDown={(e) => {
                e.preventDefault();
                escolher(o);
              }}
              onMouseEnter={() => setAtivo(n)}
              className={`cursor-pointer rounded-md px-2.5 py-1.5 text-sm ${n === ativo ? "bg-[var(--status-info-bg)] text-[var(--status-info-fg)]" : "hover:bg-[var(--color-surface-muted)]"}`}
            >
              <span className="font-semibold">{o.titulo}</span>
              {o.detalhe && <span className="text-[var(--color-muted-foreground)]">{` · ${o.detalhe}`}</span>}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
