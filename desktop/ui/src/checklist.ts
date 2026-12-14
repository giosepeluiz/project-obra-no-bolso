import type { ItemChecklist } from "./tipos";

const FABRICA: [string, ItemChecklist["grupo"], ItemChecklist["tipo"]][] = [
  ["rodatampos", "bancada", "simNao"],
  ["rasgos", "bancada", "lado"],
  ["rebaixo", "bancada", "lado"],
  ["doseador", "bancada", "lado"],
  ["triturador", "bancada", "lado"],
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
export const ITENS_FABRICA: ItemChecklist[] = FABRICA.map(([id, grupo, tipo]) => ({
  id, grupo, tipo, rotulo: "", padraoFabrica: true, excluidoEm: id === "escadas" ? APOSENTADO : null,
}));

/** Espelha `atualizar_lista` do núcleo, para listas guardadas antes do item das escadas. */
export function atualizarItens(lista: ItemChecklist[]): ItemChecklist[] {
  if (lista.some((i) => i.id === "dificuldade-escadas")) return lista;
  const p = lista.findIndex((i) => i.id === "escadas");
  if (p >= 0 && (lista[p].excluidoEm || lista[p].rotulo)) return lista;
  const novo = ITENS_FABRICA.find((i) => i.id === "dificuldade-escadas")!;
  if (p < 0) return [...lista, novo];
  return [...lista.slice(0, p), novo, { ...lista[p], excluidoEm: APOSENTADO }, ...lista.slice(p + 1)];
}

/** Nome digitado pela pessoa ou, nos itens de fábrica, o traduzido. */
export const nomeDoItem = (item: ItemChecklist, t: (k: string) => string) =>
  item.rotulo || t(`itens.f.${item.id}`);
