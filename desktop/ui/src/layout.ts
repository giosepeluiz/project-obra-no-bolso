// Preferências de layout da janela do PC (só deste computador, guardadas no localStorage):
// barras abertas ou recolhidas, larguras e onde ficam as abas da obra.
// As larguras são guardadas como fração da janela, para tudo crescer e encolher junto ao
// redimensionar; o tamanho final em pixels respeita sempre um mínimo e um máximo.
import { useEffect, useState, useSyncExternalStore } from "react";

export type ModoAbas = "topo" | "direita";

export interface Layout {
  /** Barra de ícones à esquerda. */
  trilhoAberto: boolean;
  /** Painel da lista de obras. */
  listaAberta: boolean;
  /** Largura da lista como fração da janela. */
  listaFracao: number;
  /** Abas da obra no topo (padrão) ou numa barra à direita. */
  modoAbas: ModoAbas;
  /** Barra das abas à direita: aberta (ícone e nome) ou recolhida (só ícones). */
  direitaAberta: boolean;
  /** Largura da barra da direita como fração da janela. */
  direitaFracao: number;
}

const CHAVE = "obra.layout.v1";
const PADRAO: Layout = {
  trilhoAberto: true,
  listaAberta: true,
  listaFracao: 0.25,
  modoAbas: "topo",
  direitaAberta: true,
  direitaFracao: 0.16,
};

/** Limites em pixels de cada bloco redimensionável. */
export const LIMITES = {
  lista: { min: 240, max: 520 },
  direita: { min: 170, max: 320 },
} as const;

function ler(): Layout {
  try {
    const bruto = JSON.parse(globalThis.localStorage?.getItem(CHAVE) ?? "null") as Partial<Layout> | null;
    if (!bruto || typeof bruto !== "object") return PADRAO;
    const fracao = (v: unknown, p: number) => (typeof v === "number" && v > 0.05 && v < 0.8 ? v : p);
    const listaAberta = bruto.listaAberta !== false;
    return {
      // Nunca as duas barras fechadas: o botão de reabrir uma fica na outra.
      trilhoAberto: bruto.trilhoAberto !== false || !listaAberta,
      listaAberta,
      listaFracao: fracao(bruto.listaFracao, PADRAO.listaFracao),
      modoAbas: bruto.modoAbas === "direita" ? "direita" : "topo",
      direitaAberta: bruto.direitaAberta !== false,
      direitaFracao: fracao(bruto.direitaFracao, PADRAO.direitaFracao),
    };
  } catch {
    return PADRAO;
  }
}

let atual: Layout = ler();
const ouvintes = new Set<() => void>();

export function mudarLayout(parcial: Partial<Layout>) {
  atual = { ...atual, ...parcial };
  try {
    globalThis.localStorage?.setItem(CHAVE, JSON.stringify(atual));
  } catch {
    // Sem armazenamento (testes): só não lembra na próxima vez.
  }
  ouvintes.forEach((f) => f());
}

/** Lê o layout e acompanha mudanças feitas em qualquer parte da tela (ex.: Personalizar). */
export function useLayout(): Layout {
  return useSyncExternalStore(
    (f) => {
      ouvintes.add(f);
      return () => ouvintes.delete(f);
    },
    () => atual,
  );
}

/** Largura atual da janela, atualizada ao redimensionar. */
export function useLarguraJanela(): number {
  const [w, setW] = useState(() => globalThis.innerWidth || 1280);
  useEffect(() => {
    const f = () => setW(globalThis.innerWidth || 1280);
    globalThis.addEventListener("resize", f);
    return () => globalThis.removeEventListener("resize", f);
  }, []);
  return w;
}

export const limitar = (v: number, min: number, max: number) => Math.round(Math.min(max, Math.max(min, v)));

/** Pixels de um bloco a partir da fração guardada, dentro dos limites. */
export function larguraEmPx(fracao: number, janela: number, lim: { min: number; max: number }) {
  return limitar(fracao * janela, lim.min, lim.max);
}

/** Restaura o layout padrão (como veio de fábrica). */
export function redefinirLayout() {
  mudarLayout(PADRAO);
}

export const LAYOUT_PADRAO = PADRAO;
