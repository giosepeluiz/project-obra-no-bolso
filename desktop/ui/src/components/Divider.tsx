// Divisória arrastável entre dois blocos (mouse ou setas do teclado), sempre dentro dos limites.

/**
 * `lado` diz qual bloco a divisória mede: "anterior" (o bloco à esquerda dela, ex.: a lista)
 * ou "seguinte" (o bloco à direita, ex.: a barra das abas).
 */
export function Divisor({ rotulo, largura, min, max, mudar, redefinir, lado = "anterior" }: {
  rotulo: string;
  largura: number;
  min: number;
  max: number;
  mudar: (px: number) => void;
  redefinir: () => void;
  lado?: "anterior" | "seguinte";
}) {
  const passo = lado === "anterior" ? 16 : -16;
  return (
    <div
      role="separator"
      aria-orientation="vertical"
      aria-label={rotulo}
      aria-valuenow={largura}
      aria-valuemin={min}
      aria-valuemax={max}
      title={rotulo}
      tabIndex={0}
      onPointerDown={(e) => {
        e.preventDefault();
        e.currentTarget.setPointerCapture?.(e.pointerId);
        // Enquanto se arrasta, a barra segue o ponteiro sem animação.
        document.documentElement.dataset.arrastando = "sim";
      }}
      onPointerMove={(e) => {
        if (!e.currentTarget.hasPointerCapture?.(e.pointerId)) return;
        if (lado === "anterior") {
          const inicio = e.currentTarget.previousElementSibling?.getBoundingClientRect().left ?? 0;
          mudar(e.clientX - inicio);
        } else {
          const fim = e.currentTarget.nextElementSibling?.getBoundingClientRect().right ?? globalThis.innerWidth;
          mudar(fim - e.clientX);
        }
      }}
      onLostPointerCapture={() => { delete document.documentElement.dataset.arrastando; }}
      onDoubleClick={redefinir}
      onKeyDown={(e) => {
        if (e.key === "ArrowLeft") mudar(largura - passo);
        if (e.key === "ArrowRight") mudar(largura + passo);
        if (e.key === "Home") redefinir();
      }}
      className="group relative z-10 -mx-2.5 flex w-2 shrink-0 cursor-col-resize touch-none items-center justify-center"
    >
      <span className="h-10 w-1 rounded-full bg-[var(--color-border)] opacity-0 transition-opacity group-hover:opacity-100 group-focus-visible:opacity-100" />
    </div>
  );
}
