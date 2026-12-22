// Prédio e apartamentos: espelha `obra_core::rules::building`.
// Cada apartamento é uma obra completa que guarda só o que é diferente do prédio.
import type { CampoVersionado, DadosObra, Equipamento, ItemChecklist, Obra, Resposta } from "../types";
import { nomeDoItem } from "../checklist";
import { nomeEquipamento } from "../components/applianceName";

type Tr = (k: string, v?: Record<string, string | number>) => string;

export const CAMPOS_HERDAVEIS = [
  "fo", "quote", "client", "owner", "phone", "ownerPhone", "contact", "material", "thickness", "edges",
  "installation", "details", "visitDate", "technician", "address",
] as const satisfies readonly (keyof DadosObra)[];

/** Nome sem acentos nem sinais, com números e letras separados: "1ºEsq." → "1 ESQ". */
const normalizar = (nome: string) =>
  nome.toUpperCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^A-Z0-9-]+/g, " ")
    .replace(/(\d)(?=[A-Z])|([A-Z])(?=\d)/g, "$& ").trim();

/** Compara com os números como números, e antes das letras. */
function compararNatural(a: string, b: string): number {
  const partir = (s: string) => (s.match(/\d+|[^\d]+/g) ?? []).map((p) => p.replace(/^[ -]+|[ -]+$/g, "")).filter(Boolean);
  const [x, y] = [partir(a), partir(b)];
  for (let i = 0; i < Math.min(x.length, y.length); i++) {
    const [nx, ny] = [/^\d/.test(x[i]), /^\d/.test(y[i])];
    const c = nx && ny ? Number(x[i]) - Number(y[i]) : nx !== ny ? (nx ? -1 : 1) : x[i] < y[i] ? -1 : x[i] > y[i] ? 1 : 0;
    if (c) return c;
  }
  return x.length - y.length;
}

/** Bloco, andar e lado, escritos de qualquer jeito ("1º ESQ", "1 Esquerdo", "Apto 1-ESQ"). */
function chaveApartamento(nome: string) {
  const norma = normalizar(nome);
  let resto = norma;
  const b = /\bBL(?:OCO|OC|OQUE)?\b[ -]*([A-Z]+|\d+)/.exec(norma);
  if (b) resto = norma.slice(0, b.index) + norma.slice(b.index + b[0].length).replace(/^(-\s*|\s+-\s+)/, "");
  resto = resto.replace(/\b(?:APTO|APT|AP|APARTAMENTO|FRACAO|ANDAR|PISO)\b-?/g, "");
  const frente = /\b(?:FRT|FTE|FRENTE)\b/.test(resto);
  const lado = /\b(?:ESQ|ESQUERD[OA])\b/.test(resto) ? (frente ? 2 : 1) : /\b(?:DTO|DRT|DIR|DIREIT[OA])\b/.test(resto) ? (frente ? 4 : 5) : frente ? 3 : 6;
  resto = resto.replace(/\b(?:FRT|FTE|FRENTE|ESQ|ESQUERD[OA]|DTO|DRT|DIR|DIREIT[OA])\b-?/g, "").trim();
  const cave = /^(?:CAVE|CV)\b[ -]*(\d{0,9})/.exec(resto);
  const andar = /^(?:R ?-? ?C|RES DO CHAO|TERREO)\b/.test(resto) ? 0 : cave ? -Math.max(1, Number(cave[1])) : Number(/^-?\d{1,9}/.exec(resto)?.[0] ?? Number.MAX_SAFE_INTEGER);
  return { bloco: b?.[1] ?? "", andar, lado, norma };
}

/** Ordem crescente: bloco, andar, lado e, no resto, os números como números (2A antes de 10A). */
export function compararApartamentos(a: string, b: string): number {
  const [x, y] = [chaveApartamento(a), chaveApartamento(b)];
  return compararNatural(x.bloco, y.bloco) || x.andar - y.andar || x.lado - y.lado || compararNatural(x.norma, y.norma) || (a < b ? -1 : a > b ? 1 : 0);
}

/** Ordem da tela do prédio. A crescente é o padrão. */
export const ORDENS_APARTAMENTOS = ["asc", "desc", "measured", "pending"] as const;
export type OrdemApartamentos = (typeof ORDENS_APARTAMENTOS)[number];
export const lerOrdem = (v: unknown): OrdemApartamentos => ORDENS_APARTAMENTOS.find((o) => o === v) ?? "asc";

/** Quando o apartamento foi medido: a data guardada ou a primeira foto, vídeo ou desenho; sem nenhum, a conclusão. */
export function medidoEm(o: Obra): number {
  const datas = [
    o.measuredAt ?? "",
    ...o.photos.filter((f) => !f.deletedAt).map((f) => f.capturedAt),
    ...o.accessVideos.filter((v) => !v.deletedAt).map((v) => v.createdAt),
    ...o.notes.filter((n) => !n.deletedAt && n.type === "drawing").map((n) => n.createdAt),
  ].map(Date.parse).filter(Number.isFinite);
  if (datas.length) return datas.reduce((a, b) => Math.min(a, b));
  return Date.parse(o.completion.completedAt ?? "") || Number.MAX_SAFE_INTEGER;
}

/** Os empates (e os que ainda não foram medidos, no fim) ficam em ordem crescente. */
export function ordenarApartamentos(apartamentos: Obra[], ordem: OrdemApartamentos): Obra[] {
  const crescente = [...apartamentos].sort((a, b) => compararApartamentos(a.details.name.value, b.details.name.value));
  if (ordem === "desc") return crescente.reverse();
  if (ordem === "pending") return crescente.sort((a, b) => Number(a.status === "completed") - Number(b.status === "completed"));
  if (ordem === "measured") return crescente.map((o) => ({ o, em: medidoEm(o) })).sort((a, b) => a.em - b.em).map((x) => x.o);
  return crescente;
}

export const predioDe = (obras: Obra[], obra: Obra): Obra | null =>
  obra.buildingId ? (obras.find((o) => o.id === obra.buildingId) ?? null) : null;

export const apartamentosDe = (obras: Obra[], predioId: string): Obra[] =>
  ordenarApartamentos(obras.filter((o) => o.buildingId === predioId && !o.deletedAt), "asc");

/** O que aparece nas listas: os apartamentos ficam dentro do prédio. Sem o prédio, aparecem soltos para não sumirem. */
export function obrasSoltas(obras: Obra[]): Obra[] {
  const ids = new Set(obras.map((o) => o.id));
  return obras.filter((o) => !o.buildingId || !ids.has(o.buildingId));
}

const vazio: CampoVersionado<string> = { value: "", createdAt: "", updatedAt: "", updatedBy: "", version: 0, history: [] };

export function equipamentosDoApartamento(apto: Obra, predio: Obra): Equipamento[] {
  const proprios = apto.appliances.filter((e) => !e.deletedAt);
  const fora = new Set([...(apto.hiddenAppliances ?? []), ...proprios.map((e) => e.replacesApplianceId)]);
  return [...predio.appliances.filter((e) => !e.deletedAt && !fora.has(e.id)), ...proprios];
}

/** O apartamento com o que herda do prédio. Só para mostrar: nunca gravar. */
export function obraEfetiva(apto: Obra, predio: Obra | null): Obra {
  if (!predio) return apto;
  const details = { ...apto.details };
  for (const c of CAMPOS_HERDAVEIS) {
    if (!details[c]?.value.trim()) details[c] = { ...(details[c] ?? vazio), value: predio.details[c]?.value ?? "" };
  }
  const propria = apto.location.captured || apto.location.expected;
  return {
    ...apto,
    details,
    appliances: equipamentosDoApartamento(apto, predio),
    items: { answers: { ...predio.items?.answers, ...apto.items?.answers } },
    location: propria ? apto.location : predio.location,
    sheetFolderLink: apto.sheetFolderLink ?? predio.sheetFolderLink,
  };
}

export function textoResposta(r: Resposta, t: Tr): string {
  return [
    r.has === null || r.has === undefined ? "" : t(r.has ? "comum.sim" : "comum.nao"),
    r.side ? t(r.side === "left" ? "itens.esquerda" : "itens.direita") : "",
    r.notes,
  ].filter(Boolean).join(" · ");
}

const CAMPO_I18N: Partial<Record<(typeof CAMPOS_HERDAVEIS)[number], string>> = {
  quote: "campo.orc", client: "campo.cliente", owner: "campo.dono_obra", phone: "campo.telefone",
  ownerPhone: "campo.telefone_dono", contact: "campo.contato", material: "campo.material", thickness: "campo.espessura",
  edges: "campo.frentes", installation: "campo.instalacao", details: "campo.pormenores", visitDate: "campo.data_visita",
  technician: "campo.tecnico", address: "campo.morada", fo: "campo.codigo",
};

/** O que este apartamento tem de diferente, em frases curtas (cartões e relatório do prédio). */
export function diferencas(apto: Obra, predio: Obra, itens: ItemChecklist[], t: Tr): string[] {
  const nome = (e: Equipamento) =>
    `${e.label}: ${nomeEquipamento(e.brand, e.model, e.cutoutSize, e.reference, e.category) || "—"}`;
  const ocultos = predio.appliances.filter((e) => !e.deletedAt && apto.hiddenAppliances?.includes(e.id));
  const respostas = apto.items?.answers ?? {};
  return [
    ...ocultos.map((e) => t("predio.sem_item", { item: e.label })),
    ...apto.appliances.filter((e) => !e.deletedAt).map(nome),
    ...CAMPOS_HERDAVEIS.filter((c) => apto.details[c]?.value.trim()).map((c) => `${t(CAMPO_I18N[c]!)}: ${apto.details[c]!.value}`),
    ...itens.filter((i) => respostas[i.id]).map((i) => `${nomeDoItem(i, t)}: ${textoResposta(respostas[i.id], t)}`),
  ];
}

/** "1º ESQ, 1º DTO; 2º ESQ" → nomes separados. */
export const separarNomes = (texto: string): string[] =>
  texto.split(/[\n,;]+/).map((n) => n.trim().replace(/\s+/g, " ")).filter(Boolean);

/** Andares e lados → nomes ("R/C ESQ", "1º ESQ"…). O andar 0 é o rés do chão. */
export function gerarNomes(de: number, ate: number, lados: string): string[] {
  if (!Number.isInteger(de) || !Number.isInteger(ate) || de < 0 || ate < de || ate > 100) return [];
  const ls = separarNomes(lados.toUpperCase().replace(/\s+/g, ","));
  return Array.from({ length: ate - de + 1 }, (_, i) => (de + i === 0 ? "R/C" : `${de + i}º`)).flatMap((andar) =>
    ls.length ? ls.map((l) => `${andar} ${l}`) : [andar],
  );
}

/** Obras cujas fotos a galeria mostra: "todos", "predio" (só as dele) ou o id de um apartamento. */
export function obrasDaGaleria(obra: Obra, apartamentos: Obra[], escolha: string): Obra[] {
  if (apartamentos.length === 0 || escolha === "predio") return [obra];
  const apto = apartamentos.find((a) => a.id === escolha);
  return apto ? [apto] : [obra, ...apartamentos];
}

/** Id da obra (prédio ou apartamento) dona de uma foto, vídeo ou anexo. */
export const donoDoArquivo = (obras: Obra[], id: string): string | undefined =>
  obras.find((o) => o.photos.some((f) => f.id === id) || o.accessVideos.some((v) => v.id === id) || o.attachments.some((a) => a.id === id))?.id;
