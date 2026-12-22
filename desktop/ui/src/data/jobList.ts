import type { Obra } from "../types";

export type FiltroLista =
  | "todas"
  | "hoje"
  | "futuras"
  | "planilha"
  | "prepared"
  | "in_progress"
  | "completed"
  | "building";

export type AgrupamentoLista = "data" | "estado" | "nenhum";

export type OrdemLista = "data_asc" | "data_desc" | "nome_asc" | "nome_desc" | "recente";

export interface GrupoObras {
  chave: string;
  titulo: string;
  itens: Obra[];
}

export interface RotulosLista {
  hoje: string;
  semData: string;
  anteriores: string;
  planilha: string;
  preparada: string;
  emObra: string;
  concluida: string;
}

/**
 * Extrai a data de visita no formato canônico `AAAA-MM-DD`, aceitando
 * `YYYY-MM-DD`, `DD-MM-YYYY`, `DD/MM/YYYY`, `DD.MM.YYYY` (inclusive `"18-12-2026 - 6ª FEIRA"`).
 */
export function extrairDataVisitaIso(bruto: string): string | null {
  const txt = bruto.trim();
  if (!txt) return null;
  const iso = /\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b/.exec(txt);
  if (iso) {
    const a = Number(iso[1]);
    const m = Number(iso[2]);
    const d = Number(iso[3]);
    if (m >= 1 && m <= 12 && d >= 1 && d <= 31) {
      return `${String(a).padStart(4, "0")}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
    }
  }
  const dmy = /\b(\d{1,2})[-/.](\d{1,2})[-/.](20\d{2}|\d{2})\b/.exec(txt);
  if (dmy) {
    const d = Number(dmy[1]);
    const m = Number(dmy[2]);
    const brutoAno = Number(dmy[3]);
    const a = brutoAno < 100 ? 2000 + brutoAno : brutoAno;
    if (m >= 1 && m <= 12 && d >= 1 && d <= 31) {
      return `${String(a).padStart(4, "0")}-${String(m).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
    }
  }
  return null;
}

function formatarCabecalhoData(iso: string, hojeIso: string, idioma: string, rotuloHoje: string): string {
  if (iso === hojeIso) return `${rotuloHoje} · ${formatarDataCurta(iso, idioma)}`;
  return formatarDataCurta(iso, idioma);
}

function formatarDataCurta(iso: string, idioma: string): string {
  const [a, m, d] = iso.split("-").map(Number);
  const dt = new Date(a, (m || 1) - 1, d || 1);
  try {
    return new Intl.DateTimeFormat(idioma, {
      weekday: "short",
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
    }).format(dt);
  } catch {
    return `${String(d).padStart(2, "0")}/${String(m).padStart(2, "0")}/${a}`;
  }
}

function compararDatasAsc(a: Obra, b: Obra, hojeIso: string): number {
  const da = extrairDataVisitaIso(a.details.visitDate.value);
  const db = extrairDataVisitaIso(b.details.visitDate.value);
  const rank = (d: string | null) => {
    if (!d) return 3;
    if (d === hojeIso) return 0;
    if (d > hojeIso) return 1;
    return 2;
  };
  const ra = rank(da);
  const rb = rank(db);
  if (ra !== rb) return ra - rb;
  if (da && db && da !== db) {
    return ra === 2 ? db.localeCompare(da) : da.localeCompare(db);
  }
  return a.details.name.value.localeCompare(b.details.name.value);
}

function compararObras(a: Obra, b: Obra, ordem: OrdemLista, hojeIso: string): number {
  switch (ordem) {
    case "data_asc":
      return compararDatasAsc(a, b, hojeIso);
    case "data_desc": {
      const da = extrairDataVisitaIso(a.details.visitDate.value) ?? "";
      const db = extrairDataVisitaIso(b.details.visitDate.value) ?? "";
      if (da !== db) return db.localeCompare(da);
      return a.details.name.value.localeCompare(b.details.name.value);
    }
    case "nome_asc":
      return a.details.name.value.localeCompare(b.details.name.value);
    case "nome_desc":
      return b.details.name.value.localeCompare(a.details.name.value);
    case "recente":
      return b.updatedAt.localeCompare(a.updatedAt);
  }
}

/** Filtra, ordena e agrupa as obras da lista principal (padrão: agrupado por data crescente a partir de hoje). */
export function organizarObras(
  obras: Obra[],
  opts: {
    busca: string;
    filtro: FiltroLista;
    agrupamento: AgrupamentoLista;
    ordem: OrdemLista;
    hojeIso: string;
    idioma: string;
    rotulos: RotulosLista;
    /** Mais texto onde procurar (num prédio, os apartamentos). */
    textoExtra?: (o: Obra) => string;
  },
): GrupoObras[] {
  const q = opts.busca.trim().toLowerCase();
  const filtradas = obras.filter((o) => {
    const dataIso = extrairDataVisitaIso(o.details.visitDate.value);
    if (opts.filtro === "hoje" && dataIso !== opts.hojeIso) return false;
    if (opts.filtro === "futuras" && (!dataIso || dataIso < opts.hojeIso)) return false;
    if (opts.filtro === "planilha" && !o.spreadsheetOnly) return false;
    if (opts.filtro === "prepared" && o.status !== "prepared") return false;
    if (opts.filtro === "in_progress" && o.status !== "in_progress") return false;
    if (opts.filtro === "completed" && o.status !== "completed") return false;
    if (opts.filtro === "building" && o.type !== "building") return false;

    if (!q) return true;
    const texto = [
      o.details.name.value,
      o.details.fo.value,
      o.details.client.value,
      o.details.address.value,
      o.details.technician.value,
      opts.textoExtra?.(o) ?? "",
    ]
      .join(" ")
      .toLowerCase();
    return texto.includes(q);
  });

  const ordenadas = [...filtradas].sort((a, b) => compararObras(a, b, opts.ordem, opts.hojeIso));
  if (ordenadas.length === 0) return [];

  if (opts.agrupamento === "nenhum") {
    return [{ chave: "todas", titulo: "", itens: ordenadas }];
  }

  if (opts.agrupamento === "estado") {
    const mapa = new Map<string, Obra[]>();
    const labels: Record<string, string> = {
      planilha: opts.rotulos.planilha,
      prepared: opts.rotulos.preparada,
      in_progress: opts.rotulos.emObra,
      completed: opts.rotulos.concluida,
    };
    const ordemChaves = ["planilha", "prepared", "in_progress", "completed"];
    for (const o of ordenadas) {
      const k = o.spreadsheetOnly ? "planilha" : o.status;
      const atual = mapa.get(k) ?? [];
      atual.push(o);
      mapa.set(k, atual);
    }
    return ordemChaves
      .filter((k) => (mapa.get(k)?.length ?? 0) > 0)
      .map((k) => ({ chave: k, titulo: labels[k] ?? k, itens: mapa.get(k)! }));
  }

  // Agrupamento padrão: data (Hoje primeiro -> datas futuras em ordem crescente -> anteriores -> sem data)
  const hojeItens: Obra[] = [];
  const futurasMap = new Map<string, Obra[]>();
  const anterioresMap = new Map<string, Obra[]>();
  const semDataItens: Obra[] = [];

  for (const o of ordenadas) {
    const d = extrairDataVisitaIso(o.details.visitDate.value);
    if (!d) {
      semDataItens.push(o);
    } else if (d === opts.hojeIso) {
      hojeItens.push(o);
    } else if (d > opts.hojeIso) {
      const l = futurasMap.get(d) ?? [];
      l.push(o);
      futurasMap.set(d, l);
    } else {
      const l = anterioresMap.get(d) ?? [];
      l.push(o);
      anterioresMap.set(d, l);
    }
  }

  const grupos: GrupoObras[] = [];
  if (hojeItens.length > 0) {
    grupos.push({
      chave: opts.hojeIso,
      titulo: formatarCabecalhoData(opts.hojeIso, opts.hojeIso, opts.idioma, opts.rotulos.hoje),
      itens: hojeItens,
    });
  }
  const futurasDatas = Array.from(futurasMap.keys()).sort((a, b) =>
    opts.ordem === "data_desc" ? b.localeCompare(a) : a.localeCompare(b),
  );
  for (const d of futurasDatas) {
    grupos.push({
      chave: d,
      titulo: formatarCabecalhoData(d, opts.hojeIso, opts.idioma, opts.rotulos.hoje),
      itens: futurasMap.get(d)!,
    });
  }
  const anterioresDatas = Array.from(anterioresMap.keys()).sort((a, b) =>
    opts.ordem === "data_asc" ? b.localeCompare(a) : a.localeCompare(b),
  );
  for (const d of anterioresDatas) {
    grupos.push({
      chave: d,
      titulo: `${opts.rotulos.anteriores} · ${formatarDataCurta(d, opts.idioma)}`,
      itens: anterioresMap.get(d)!,
    });
  }
  if (semDataItens.length > 0) {
    grupos.push({ chave: "sem_data", titulo: opts.rotulos.semData, itens: semDataItens });
  }
  return grupos;
}
