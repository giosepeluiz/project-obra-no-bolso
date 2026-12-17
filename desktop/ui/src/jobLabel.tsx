// Nome do código da obra (padrão "FO"): a pessoa pode trocar ou deixar vazio. Espelha core/src/rules/name.rs.
import { createContext, useContext } from "react";
import type { ConfigSincronizada } from "./types";

export const ROTULO_PADRAO = "FO";
export const MAX_ROTULO = 16;
export const MAX_CODIGO = 12;

/** Rótulo vigente: ausente na configuração = "FO"; vazio é uma escolha válida. */
export function rotuloDaConfig(cfg?: ConfigSincronizada | null): string {
  const v = cfg?.jobCodeLabel?.value;
  return v === undefined || v === null ? ROTULO_PADRAO : v.trim();
}

export const RotuloCodigoContext = createContext<string>(ROTULO_PADRAO);
export const useRotuloCodigo = () => useContext(RotuloCodigoContext);

/** Letras, algarismos e . - / _ , até 12 caracteres (o padrão FO continua sendo só número). */
export const limparCodigo = (codigo: string) => codigo.replace(/[^\p{L}\p{N}._/-]/gu, "").slice(0, MAX_CODIGO);

/** "123" + "FO" → "FO 123"; rótulo vazio → "123"; repetição do prefixo é removida. */
export function codigoComRotulo(codigo: string, rotulo: string): string {
  const bruto = codigo.trim();
  if (!bruto) return "";
  const rot = rotulo.trim();
  const maiusculo = bruto.toUpperCase();
  let sem = bruto;
  if (rot && maiusculo.startsWith(rot.toUpperCase())) sem = bruto.slice(rot.length).trim();
  else if (maiusculo.startsWith("FO")) sem = bruto.slice(2).trim();
  if (!sem) return "";
  return rot ? `${rot} ${sem}` : sem;
}

/** Texto do campo na tela: o próprio rótulo ou, sem rótulo, a palavra "Código". */
export const nomeDoCampo = (rotulo: string, padrao: string) => rotulo.trim() || padrao;
