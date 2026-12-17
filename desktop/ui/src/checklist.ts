import type { ItemChecklist } from "./types";

const FABRICA: [string, ItemChecklist["group"], ItemChecklist["type"]][] = [
  ["rodatampos", "bancada", "simNao"],
  ["rasgos", "bancada", "lado"],
  ["rebaixo", "bancada", "lado"],
  ["doseador", "bancada", "lado"],
  ["triturador", "bancada", "lado"],
  ["filtro-agua", "bancada", "lado"],
  ["tomada-bancada", "bancada", "simNao"],
  ["estacionamento", "logistica", "nivel"],
  ["mais-pessoas", "logistica", "simNao"],
  ["carro", "logistica", "simNao"],
  ["grua", "logistica", "simNao"],
  ["elevador", "logistica", "simNao"],
  ["dificuldade-escadas", "logistica", "nivel"],
  ["escadas", "logistica", "simNao"],
];

// "escadas" ficou aposentado (a pergunta era ao contrário); as respostas antigas continuam nele.
const APOSENTADO = "2026-12-14T00:00:00Z";

/** Espelha `itens_de_fabrica` do núcleo, para quando a lista nunca foi alterada. */
export const ITENS_FABRICA: ItemChecklist[] = FABRICA.map(([id, group, type]) => ({
  id, group, type, label: "", factoryDefault: true, deletedAt: id === "escadas" ? APOSENTADO : null,
}));

/** Espelha `atualizar_lista` do núcleo, para listas guardadas antes dos novos itens de fábrica. */
export function atualizarItens(lista: ItemChecklist[]): ItemChecklist[] {
  let out = lista;
  if (!out.some((i) => i.id === "filtro-agua")) {
    const filtro = ITENS_FABRICA.find((i) => i.id === "filtro-agua")!;
    const pTrit = out.findIndex((i) => i.id === "triturador");
    const pos = pTrit >= 0 ? pTrit + 1 : out.findIndex((i) => i.id === "tomada-bancada");
    out = pos >= 0 ? [...out.slice(0, pos), filtro, ...out.slice(pos)] : [...out, filtro];
  }
  if (out.some((i) => i.id === "dificuldade-escadas")) return out;
  const p = out.findIndex((i) => i.id === "escadas");
  if (p >= 0 && (out[p].deletedAt || out[p].label)) return out;
  const novo = ITENS_FABRICA.find((i) => i.id === "dificuldade-escadas")!;
  if (p < 0) return [...out, novo];
  return [...out.slice(0, p), novo, { ...out[p], deletedAt: APOSENTADO }, ...out.slice(p + 1)];
}

/** Nome digitado pela pessoa ou, nos itens de fábrica, o traduzido. */
export const nomeDoItem = (item: ItemChecklist, t: (k: string) => string) =>
  item.label || t(`itens.f.${item.id}`);
