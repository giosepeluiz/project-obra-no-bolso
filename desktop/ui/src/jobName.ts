// Nome automático da retificação (espelha core/src/rules/name.rs).
import { codigoComRotulo, limparCodigo, ROTULO_PADRAO } from "./jobLabel";

export const MAX_FO = 5;

/** No padrão "FO" o código é só número (até 5 algarismos); com outro nome, aceita letras e símbolos simples. */
export const limparFo = (fo: string, rotulo: string = ROTULO_PADRAO) =>
  rotulo === ROTULO_PADRAO ? fo.replace(/\D/g, "").slice(0, MAX_FO) : limparCodigo(fo);

export function nomeAutomatico(fo: string, cliente: string, dono: string, rotulo: string = ROTULO_PADRAO): string {
  const codigo = codigoComRotulo(fo, rotulo);
  const pessoas = [cliente.trim(), dono.trim()].filter(Boolean).join(" / ");
  return [codigo, pessoas].filter(Boolean).join(" – ").toUpperCase();
}
