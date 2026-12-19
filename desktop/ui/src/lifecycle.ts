// Mesmos prazos do núcleo (core/src/ciclo.rs).
export const DIAS_NA_LISTA = 2;
export const DIAS_NO_ARQUIVO = 15;
const DIA = 86_400_000;

/** Prazo escolhido em Personalizar: ausente = 2 dias; 0 = nunca vai sozinha para o Arquivo (null). */
export const diasNaLista = (escolha?: number | null): number | null =>
  escolha === undefined || escolha === null ? DIAS_NA_LISTA : escolha === 0 ? null : escolha;

type ObraCiclo = { cycleAt?: string | null; archivedAt?: string | null };

/** Momento em que a obra entrou (ou entra) no Arquivo; null = não entra sozinha. */
function entradaNoArquivo(o: ObraCiclo, dias: number | null): number | null {
  if (o.archivedAt) {
    const a = Date.parse(o.archivedAt);
    if (!Number.isNaN(a)) return a;
  }
  if (dias === null || !o.cycleAt) return null;
  const inicio = Date.parse(o.cycleAt);
  return Number.isNaN(inicio) ? null : inicio + dias * DIA;
}

export const arquivada = (o: ObraCiclo, dias: number | null = DIAS_NA_LISTA) => {
  const entrada = entradaNoArquivo(o, dias);
  return entrada !== null && Date.now() >= entrada;
};

export const diasAteLixeira = (o: ObraCiclo, dias: number | null = DIAS_NA_LISTA) => {
  const entrada = entradaNoArquivo(o, dias) ?? Date.now();
  return Math.max(1, Math.ceil((entrada + DIAS_NO_ARQUIVO * DIA - Date.now()) / DIA));
};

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
