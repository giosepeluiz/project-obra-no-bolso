// Nome automático da retificação (espelha core/src/regras/nome.rs).
export const MAX_FO = 5;

export const limparFo = (fo: string) => fo.replace(/\D/g, "").slice(0, MAX_FO);

export function nomeAutomatico(fo: string, cliente: string, dono: string): string {
  const numero = fo.trim().replace(/^fo/i, "").trim();
  const pessoas = [cliente.trim(), dono.trim()].filter(Boolean).join(" / ");
  return [numero && `FO ${numero}`, pessoas].filter(Boolean).join(" – ").toUpperCase();
}
