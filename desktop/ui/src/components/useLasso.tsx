// Seleção por retângulo, como no Windows: arrastar de uma parte vazia marca os itens que ele toca.
import { useEffect, useRef, useState, type ReactNode, type RefObject } from "react";
import { createPortal } from "react-dom";

const NAO_COMECA = "button,a,input,select,textarea,label,img,p,h1,h2,h3,video,audio,canvas,[draggable=true],[role=dialog],[role=menu],[role=separator],[contenteditable]";

export interface Caixa { x: number; y: number; w: number; h: number }
export const seTocam = (a: Caixa, b: Caixa) => a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;

/** Quem rola a lista: é nele que o arrasto pode começar, também fora da grade. */
function quemRola(el: HTMLElement): HTMLElement {
  for (let p = el.parentElement; p; p = p.parentElement) if (/(auto|scroll)/.test(getComputedStyle(p).overflowY)) return p;
  return el;
}

/**
 * Os itens são os elementos com `data-laco="id"` dentro de `raiz`. Com Ctrl ou Shift, o retângulo soma ao
 * que já estava marcado. Devolve o retângulo para desenhar.
 */
export function useLaco(raiz: RefObject<HTMLElement | null>, marcadas: string[], onMarcar: (ids: string[]) => void, ativo = true): ReactNode {
  const [caixa, setCaixa] = useState<Caixa | null>(null);
  const agora = useRef({ marcadas, onMarcar, ativo });
  agora.current = { marcadas, onMarcar, ativo };

  useEffect(() => {
    const el = raiz.current;
    if (!el) return;
    const area = quemRola(el);
    let ini: { x: number; y: number; antes: string[]; comecou: boolean } | null = null;
    let rato = { x: 0, y: 0 };
    let relogio = 0;
    // As contas são no espaço do conteúdo, que não muda quando a lista rola.
    const noConteudo = (x: number, y: number) => {
      const r = area.getBoundingClientRect();
      return { x: x - r.left + area.scrollLeft, y: y - r.top + area.scrollTop };
    };
    const atualizar = () => {
      if (!ini) return;
      const p = noConteudo(rato.x, rato.y);
      const c = { x: Math.min(ini.x, p.x), y: Math.min(ini.y, p.y), w: Math.abs(p.x - ini.x), h: Math.abs(p.y - ini.y) };
      if (!ini.comecou && Math.hypot(c.w, c.h) < 6) return;
      ini.comecou = true;
      const ids = [...el.querySelectorAll<HTMLElement>("[data-laco]")].filter((i) => {
        const r = i.getBoundingClientRect();
        const o = noConteudo(r.left, r.top);
        return seTocam(c, { ...o, w: r.width, h: r.height });
      }).map((i) => i.dataset.laco!);
      agora.current.onMarcar([...new Set([...ini.antes, ...ids])]);
      const r = area.getBoundingClientRect();
      const esq = Math.max(r.left, r.left + c.x - area.scrollLeft);
      const topo = Math.max(r.top, r.top + c.y - area.scrollTop);
      setCaixa({ x: esq, y: topo, w: Math.min(r.right, r.left + c.x + c.w - area.scrollLeft) - esq, h: Math.min(r.bottom, r.top + c.y + c.h - area.scrollTop) - topo });
    };
    const rolar = () => {
      const r = area.getBoundingClientRect();
      const passo = rato.y < r.top + 30 ? -14 : rato.y > r.bottom - 30 ? 14 : 0;
      if (passo && ini?.comecou) {
        area.scrollTop += passo;
        atualizar();
      }
      relogio = requestAnimationFrame(rolar);
    };
    const mover = (e: PointerEvent) => {
      rato = { x: e.clientX, y: e.clientY };
      atualizar();
    };
    const fim = () => {
      if (ini?.comecou) {
        // O clique que vem ao soltar não abre nada.
        const engolir = (e: MouseEvent) => e.stopPropagation();
        window.addEventListener("click", engolir, { capture: true, once: true });
        window.setTimeout(() => window.removeEventListener("click", engolir, true), 0);
      } else if (ini && ini.antes.length === 0 && agora.current.marcadas.length > 0) agora.current.onMarcar([]);
      ini = null;
      setCaixa(null);
      cancelAnimationFrame(relogio);
      window.removeEventListener("pointermove", mover);
      window.removeEventListener("pointerup", fim);
      window.removeEventListener("pointercancel", fim);
    };
    const baixar = (e: PointerEvent) => {
      const alvo = e.target as HTMLElement;
      if (!agora.current.ativo || e.button !== 0 || e.pointerType === "touch" || alvo.closest(NAO_COMECA)) return;
      // Clicar na barra de rolagem não é arrastar.
      const r = area.getBoundingClientRect();
      if (alvo === area && area.clientWidth > 0 && e.clientX > r.left + area.clientWidth) return;
      e.preventDefault();
      (document.activeElement as HTMLElement | null)?.blur?.();
      rato = { x: e.clientX, y: e.clientY };
      ini = { ...noConteudo(e.clientX, e.clientY), antes: e.ctrlKey || e.metaKey || e.shiftKey ? agora.current.marcadas : [], comecou: false };
      window.addEventListener("pointermove", mover);
      window.addEventListener("pointerup", fim);
      window.addEventListener("pointercancel", fim);
      relogio = requestAnimationFrame(rolar);
    };
    // Sem isto o texto da página ficava selecionado junto.
    const semTexto = (e: Event) => ini && e.preventDefault();
    area.addEventListener("pointerdown", baixar);
    area.addEventListener("selectstart", semTexto);
    return () => {
      area.removeEventListener("pointerdown", baixar);
      area.removeEventListener("selectstart", semTexto);
      if (ini) fim();
    };
  }, [ativo]);

  return caixa && createPortal(
    <div data-testid="laco" className="pointer-events-none fixed z-30 border border-[var(--color-primary)] bg-[var(--color-primary)]/15" style={{ left: caixa.x, top: caixa.y, width: Math.max(0, caixa.w), height: Math.max(0, caixa.h) }} />,
    document.body,
  );
}
