// Divisão arrastável que muda a largura da barra lateral (mouse ou setas do teclado).
import { useState } from "react";

const PADRAO = 320;
const MIN = 280;
const MAX = 560;
const CHAVE = "obra.larguraLateral";

const limitar = (v: number) => Math.round(Math.min(MAX, Math.max(MIN, v)));

export function useLarguraLateral() {
  const [largura, setLargura] = useState(() => {
    const salva = Number(globalThis.localStorage?.getItem(CHAVE));
    return salva ? limitar(salva) : PADRAO;
  });
  const mudar = (v: number) => {
    const nova = limitar(v);
    setLargura(nova);
    globalThis.localStorage?.setItem(CHAVE, String(nova));
  };
  return { largura, mudar, redefinir: () => mudar(PADRAO) };
}

export function Divisor({ rotulo, largura, mudar, redefinir }: {
  rotulo: string;
  largura: number;
  mudar: (v: number) => void;
  redefinir: () => void;
}) {
  return (
    <div
      role="separator"
      aria-orientation="vertical"
      aria-label={rotulo}
      aria-valuenow={largura}
      aria-valuemin={MIN}
      aria-valuemax={MAX}
      title={rotulo}
      tabIndex={0}
      onPointerDown={(e) => {
        e.preventDefault();
        e.currentTarget.setPointerCapture?.(e.pointerId);
      }}
      onPointerMove={(e) => {
        // A barra começa na borda esquerda da janela: a posição do ponteiro é a largura.
        if (e.currentTarget.hasPointerCapture?.(e.pointerId)) mudar(e.clientX);
      }}
      onDoubleClick={redefinir}
      onKeyDown={(e) => {
        if (e.key === "ArrowLeft") mudar(largura - 16);
        if (e.key === "ArrowRight") mudar(largura + 16);
        if (e.key === "Home") redefinir();
      }}
      className="w-1.5 shrink-0 cursor-col-resize touch-none border-l border-[var(--color-border)] hover:bg-[var(--color-primary)] focus-visible:bg-[var(--color-primary)]"
    />
  );
}
