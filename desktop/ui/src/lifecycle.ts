// Mesmos prazos do núcleo (core/src/ciclo.rs).
export const DIAS_NA_LISTA = 2;
export const DIAS_NO_ARQUIVO = 15;
const DIA = 86_400_000;

const idade = (inicio?: string | null) => (inicio ? Date.now() - Date.parse(inicio) : 0);

export const arquivada = (inicio?: string | null) => idade(inicio) >= DIAS_NA_LISTA * DIA;

export const diasAteLixeira = (inicio?: string | null) => Math.max(1, Math.ceil(((DIAS_NA_LISTA + DIAS_NO_ARQUIVO) * DIA - idade(inicio)) / DIA));

export function tamanhoLegivel(bytes: number) {
  if (bytes < 1024) return `${bytes} B`;
  const unidades = ["KB", "MB", "GB", "TB"];
  let v = bytes / 1024;
  let i = 0;
  while (v >= 1024 && i < unidades.length - 1) {
    v /= 1024;
    i++;
  }
  return `${v.toFixed(v < 10 ? 1 : 0)} ${unidades[i]}`;
}
