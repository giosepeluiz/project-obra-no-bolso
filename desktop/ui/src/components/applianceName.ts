// Nome no formato da marmoraria: Marca MODELO (encastre) – Ref. REFERÊNCIA
import type { ItemCatalogo } from "../types";

/** Categoria da base → categoria de fábrica da app. */
export const CATEGORIA_APP: Record<string, string> = {
  hobs: "placa",
  sinks: "lava-loica",
  laundry_sinks: "tanque",
  washbasins: "lavatorio-wc",
  fireplaces: "lareira",
  sockets: "tomada-bancada",
  faucets: "torneira",
};

const INSTALACAO: Record<string, string> = { superior: "SUPERIOR", inferior: "INFERIOR", pousado: "POUSADO", "à face": "À FACE" };
const CUBAS = ["lava-loica", "tanque", "lavatorio-wc"];

export function nomeEquipamento(marca: string, modelo: string, medida: string, referencia: string, categoriaId: string) {
  const base = `${marca} ${modelo}`.trim();
  if (!base) return "";
  // Texto vindo da planilha já pode trazer a medida ou a referência: não repete.
  const so = (s: string) => s.replace(/[^\p{L}\p{N}]/gu, "").toUpperCase();
  const jaTem = (parte: string) => so(parte) !== "" && so(base).includes(so(parte));
  // Nas cubas a medida vai sozinha; nos outros leva a palavra "encastre".
  const corte = medida.trim() && !jaTem(medida) ? ` (${CUBAS.includes(categoriaId) ? "" : "encastre "}${medida.trim()})` : "";
  return `${base}${corte}${referencia.trim() && !jaTem(referencia) ? ` – Ref. ${referencia.trim()}` : ""}`;
}

export const camposDoItem = (i: ItemCatalogo) => ({
  marca: i.brand,
  modelo: i.model,
  referencia: i.reference ?? "",
  medida: i.cutout ?? "",
  instalacao: INSTALACAO[i.type ?? ""] ?? "",
  obs: i.info ?? "",
});
