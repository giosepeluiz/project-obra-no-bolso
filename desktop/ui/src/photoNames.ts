// Mesmo padrão do núcleo (core/src/regras/foto.rs): "Obra ou cliente_data_hora".
import type { Obra } from "./types";

const limpar = (texto: string) =>
  texto
    // eslint-disable-next-line no-control-regex
    .replace(/[\u0000-\u001f\u007f-\u009f\\/:*?"<>|]/g, " ")
    .split(/\s+/)
    .filter(Boolean)
    .join(" ")
    .replace(/^[ .]+|[ .]+$/g, "")
    .slice(0, 60)
    .trimEnd();

export function nomeBaseFoto(obra: string, cliente: string, capturadaEm: string): string {
  const nome = limpar(obra.trim() ? obra : cliente) || "Obra";
  const d = new Date(capturadaEm);
  if (Number.isNaN(d.getTime())) return `${nome}_sem-data`;
  const p = (n: number) => String(n).padStart(2, "0");
  return `${nome}_${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}_${p(d.getHours())}-${p(d.getMinutes())}-${p(d.getSeconds())}`;
}

export function nomesDasFotos(obra: Obra): Record<string, string> {
  const usados: Record<string, number> = {};
  const saida: Record<string, string> = {};
  const ordem = [...obra.photos].sort((a, b) => a.capturedAt.localeCompare(b.capturedAt) || a.id.localeCompare(b.id));
  for (const f of ordem) {
    const base = nomeBaseFoto(obra.details.name.value, obra.details.client.value, f.capturedAt);
    const n = (usados[base] = (usados[base] ?? 0) + 1);
    saida[f.id] = n === 1 ? base : `${base} (${n})`;
  }
  return saida;
}
