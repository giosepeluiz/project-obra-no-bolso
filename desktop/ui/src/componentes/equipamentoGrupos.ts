import type { CategoriaEquipamento } from "../tipos";

export const SECOES = ["cozinha", "wc", "lavandaria", "outros"] as const;
export type Secao = (typeof SECOES)[number];

// Categorias de fábrica que estavam juntas num só grupo.
const POR_ID: Record<string, Secao> = { "lavatorio-wc": "wc", "base-duche": "wc", tanque: "lavandaria" };

/** Cozinha, WC, Lavandaria ou Outros, sem alterar a categoria guardada. */
export function secaoDe(categoriaId: string, categorias: CategoriaEquipamento[]): Secao {
  if (POR_ID[categoriaId]) return POR_ID[categoriaId];
  const grupo = categorias.find((c) => c.id === categoriaId)?.grupo.trim().toLowerCase() ?? "";
  return SECOES.find((s) => s === grupo) ?? "outros";
}
