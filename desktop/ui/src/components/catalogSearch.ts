// Procura na base de encastres, feita em memória.
import type { ItemCatalogo } from "../types";

export const normalizar = (s: string) => s.normalize("NFD").toUpperCase().replace(/[^A-Z0-9]/g, "");

export function unicos(lista: ItemCatalogo[]) {
  const vistos = new Map<string, ItemCatalogo>();
  for (const i of lista) {
    const chave = `${normalizar(i.brand)}|${normalizar(i.model)}`;
    if (!vistos.has(chave)) vistos.set(chave, i);
  }
  return [...vistos.values()];
}

export const marcasDe = (lista: ItemCatalogo[]) => [...new Set(lista.map((i) => i.brand).filter(Boolean))].sort((a, b) => a.localeCompare(b));

/** Todas as palavras têm de aparecer na marca, no modelo ou na referência. */
export function filtrar(lista: ItemCatalogo[], consulta: string, marca = "") {
  const palavras = consulta.split(/\s+/).map(normalizar).filter(Boolean);
  const daMarca = marca ? lista.filter((i) => normalizar(i.brand).startsWith(normalizar(marca))) : lista;
  // Marca escrita que não existe na base não esconde os modelos.
  return (daMarca.length ? daMarca : lista).filter((i) => {
    const alvo = normalizar(`${i.brand} ${i.model} ${i.reference ?? ""}`);
    return palavras.every((p) => alvo.includes(p));
  });
}
