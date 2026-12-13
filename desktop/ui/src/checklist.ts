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
  ["escadas", "logistica", "simNao"],
];

/** Espelha `itens_de_fabrica` do núcleo, para quando a lista nunca foi alterada. */
export const ITENS_FABRICA: ItemChecklist[] = FABRICA.map(([id, grupo, tipo]) => ({
  id, grupo, tipo, rotulo: "", padraoFabrica: true, excluidoEm: null,
}));

/** Nome digitado pela pessoa ou, nos itens de fábrica, o traduzido. */
export const nomeDoItem = (item: ItemChecklist, t: (k: string) => string) =>
  item.rotulo || t(`itens.f.${item.id}`);
