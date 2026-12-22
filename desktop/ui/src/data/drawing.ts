// Modelo da nota desenhada, igual ao do Android (core/Desenho.kt).
// O desenho viaja dentro do próprio PNG, num bloco à parte ("obTr") que os outros programas ignoram:
// quem abre a nota continua os traços de onde ficaram, em qualquer aparelho, sem arquivo a mais no Drive.

export const PINCEIS = ["lapis", "caneta", "tinteiro", "pincel", "aquarela", "canetao", "marca_texto", "giz", "spray"] as const;
export const FORMAS = ["linha", "seta", "retangulo", "elipse"] as const;
export type Ferramenta = (typeof PINCEIS)[number] | (typeof FORMAS)[number] | "borracha" | "texto";
const TODAS: readonly string[] = [...PINCEIS, ...FORMAS, "borracha", "texto"];

export const FOLHAS = ["branca", "quadriculada", "pautada", "pontilhada", "isometrica"] as const;
export type Folha = (typeof FOLHAS)[number];

/** Tons de escrever primeiro; depois os pastel. */
export const CORES: [string, string][] = [
  ["preto", "#15191E"], ["grafite", "#4A5057"], ["marinho", "#1F3A5F"], ["petroleo", "#3F7A8C"], ["musgo", "#5E8466"], ["tijolo", "#B5594C"],
  ["vinho", "#8A4153"], ["ameixa", "#7E5A8C"], ["castanho", "#6B4A35"], ["ocre", "#C29A4B"], ["prata", "#A9B0B8"], ["branco", "#FFFFFF"],
  ["rosa", "#E3A6B0"], ["coral", "#E59A86"], ["pessego", "#EDBE92"], ["manteiga", "#E8D28A"], ["salvia", "#A9BE93"], ["menta", "#93C7AE"],
  ["agua", "#8FC3C8"], ["ceu", "#93B8DA"], ["nevoa", "#8C9CC9"], ["lavanda", "#B3A3D6"], ["malva", "#C79BC0"], ["areia", "#CDBBA0"],
];
export const ESPESSURA_MAX = 40;

export interface Item {
  f: Ferramenta;
  c: string;
  e: number;
  /** x, y, pressão (0 a 1), repetidos. */
  p: number[];
  t?: string;
}

export interface Desenho {
  v: 1;
  w: number;
  h: number;
  folha: Folha;
  /** Desenho antigo, sem traços guardados: imagem PNG que a borracha também apaga. */
  base?: string;
  /** Foto de fundo (JPEG), que a borracha não toca. */
  fundo?: string;
  itens: Item[];
}

const num = (n: unknown, min: number, max: number, padrao: number) =>
  typeof n === "number" && Number.isFinite(n) ? Math.min(max, Math.max(min, n)) : padrao;
const base64 = (s: unknown) => (typeof s === "string" && s.length < 40_000_000 && /^[A-Za-z0-9+/=]+$/.test(s) ? s : undefined);

/** Lê o que veio de um arquivo; o que não se entende fica de fora. */
export function lerDesenho(json: string): Desenho | null {
  let o: Record<string, unknown>;
  try {
    o = JSON.parse(json) as Record<string, unknown>;
  } catch {
    return null;
  }
  if (!o || o.v !== 1 || !Array.isArray(o.itens)) return null;
  const itens: Item[] = [];
  for (const i of o.itens.slice(0, 20_000) as Record<string, unknown>[]) {
    if (!i || !Array.isArray(i.p) || i.p.length < 3) continue;
    const p = (i.p as unknown[]).slice(0, Math.floor(i.p.length / 3) * 3).map((n, k) => (k % 3 === 2 ? num(n, 0, 1, 0.5) : num(n, -20_000, 20_000, 0)));
    itens.push({
      f: (TODAS.includes(String(i.f)) ? i.f : "caneta") as Ferramenta,
      c: /^#[0-9A-Fa-f]{6}$/.test(String(i.c)) ? String(i.c) : "#15191E",
      e: num(i.e, 0.5, 200, 4),
      p,
      ...(typeof i.t === "string" ? { t: i.t.slice(0, 200) } : {}),
    });
  }
  const base = base64(o.base);
  const fundo = base64(o.fundo);
  return {
    v: 1, w: num(o.w, 50, 8000, 800), h: num(o.h, 50, 8000, 600),
    folha: FOLHAS.includes(o.folha as Folha) ? (o.folha as Folha) : "branca",
    ...(base ? { base } : {}), ...(fundo ? { fundo } : {}), itens,
  };
}

/** Uma casa decimal na posição e duas na pressão chegam, e o arquivo fica pequeno. */
export const escreverDesenho = (d: Desenho): string =>
  JSON.stringify({ ...d, itens: d.itens.map((i) => ({ ...i, p: i.p.map((n, k) => (k % 3 === 2 ? Math.round(n * 100) / 100 : Math.round(n * 10) / 10)) })) });

// ---------- O bloco dentro do PNG ----------

const TIPO = [0x6f, 0x62, 0x54, 0x72]; // "obTr"

function crc32(b: Uint8Array): number {
  let c = 0xffffffff;
  for (const x of b) {
    c ^= x;
    for (let k = 0; k < 8; k++) c = c & 1 ? (c >>> 1) ^ 0xedb88320 : c >>> 1;
  }
  return (c ^ 0xffffffff) >>> 0;
}

function blocos(png: Uint8Array): { tipo: number; de: number; ate: number }[] {
  const v = new DataView(png.buffer, png.byteOffset, png.byteLength);
  const out: { tipo: number; de: number; ate: number }[] = [];
  if (png.length < 8 || v.getUint32(0) !== 0x89504e47) return out;
  for (let i = 8; i + 12 <= png.length; ) {
    const ate = i + 12 + v.getUint32(i);
    if (ate > png.length) break;
    out.push({ tipo: v.getUint32(i + 4), de: i, ate });
    i = ate;
  }
  return out;
}
const TIPO_NUM = ((TIPO[0] << 24) | (TIPO[1] << 16) | (TIPO[2] << 8) | TIPO[3]) >>> 0;

export function guardarNoPng(png: Uint8Array, json: string): Uint8Array {
  const lista = blocos(png);
  if (lista.length === 0) return png;
  const dados = new TextEncoder().encode(json);
  const novo = new Uint8Array(12 + dados.length);
  const v = new DataView(novo.buffer);
  v.setUint32(0, dados.length);
  novo.set(TIPO, 4);
  novo.set(dados, 8);
  v.setUint32(8 + dados.length, crc32(novo.subarray(4, 8 + dados.length)));
  const partes = [png.subarray(0, 8), png.subarray(lista[0].de, lista[0].ate), novo, ...lista.slice(1).filter((b) => b.tipo !== TIPO_NUM).map((b) => png.subarray(b.de, b.ate))];
  const out = new Uint8Array(partes.reduce((n, p) => n + p.length, 0));
  let i = 0;
  for (const p of partes) {
    out.set(p, i);
    i += p.length;
  }
  return out;
}

export function lerDoPng(png: Uint8Array): Desenho | null {
  const b = blocos(png).find((x) => x.tipo === TIPO_NUM);
  return b ? lerDesenho(new TextDecoder().decode(png.subarray(b.de + 8, b.ate - 4))) : null;
}

export function deBase64(s: string): Uint8Array {
  const t = atob(s.includes(",") ? s.slice(s.indexOf(",") + 1) : s);
  return Uint8Array.from(t, (c) => c.charCodeAt(0));
}
export function paraBase64(b: Uint8Array): string {
  let t = "";
  for (let i = 0; i < b.length; i += 0x8000) t += String.fromCharCode(...b.subarray(i, i + 0x8000));
  return btoa(t);
}

// ---------- Geometria dos traços ----------

export interface PontoTraco {
  x: number;
  y: number;
  /** Largura do traço neste ponto. */
  l: number;
}

/** Largura de cada pincel conforme a pressão `p` e a direção do traço (`ang`, em radianos). */
export function larguraDe(f: Ferramenta, e: number, p: number, ang: number): number {
  switch (f) {
    case "lapis": return e * 0.55 * (0.6 + 0.8 * p);
    case "caneta": return e * (0.85 + 0.3 * p);
    // O aparo é inclinado a 45 graus: o traço engrossa e afina com a direção.
    case "tinteiro": return e * (0.35 + 1.1 * Math.abs(Math.sin(ang - Math.PI / 4))) * (0.5 + p);
    case "pincel": return e * 2.2 * (0.2 + 1.6 * p);
    case "aquarela": return e * 4 * (0.7 + 0.6 * p);
    case "canetao": return e * 2.6;
    case "marca_texto": return e * 4;
    case "giz": return e * 2.4 * (0.7 + 0.6 * p);
    case "borracha": return e * 3;
    default: return e;
  }
}

/** Curva suave que passa entre os pontos, com a largura em cada passo. */
export function tracar(item: Item): PontoTraco[] {
  const { p, f, e } = item;
  const n = p.length / 3;
  const out: PontoTraco[] = [];
  const X = (i: number) => p[i * 3];
  const Y = (i: number) => p[i * 3 + 1];
  const P = (i: number) => p[i * 3 + 2];
  if (n === 1) return [{ x: X(0), y: Y(0), l: larguraDe(f, e, P(0), 0) }];
  let ang = Math.atan2(Y(1) - Y(0), X(1) - X(0));
  let l = larguraDe(f, e, P(0), ang);
  out.push({ x: X(0), y: Y(0), l });
  for (let i = 1; i < n; i++) {
    const ini = { x: (X(i - 1) + X(Math.max(0, i - 2))) / 2, y: (Y(i - 1) + Y(Math.max(0, i - 2))) / 2 };
    const a = i === 1 ? { x: X(0), y: Y(0) } : ini;
    const fim = i === n - 1 ? { x: X(i), y: Y(i) } : { x: (X(i) + X(i - 1)) / 2, y: (Y(i) + Y(i - 1)) / 2 };
    const dist = Math.hypot(fim.x - a.x, fim.y - a.y);
    if (dist < 0.05) continue;
    const novo = Math.atan2(fim.y - a.y, fim.x - a.x);
    const alvo = larguraDe(f, e, P(i), novo);
    const passos = Math.min(24, Math.max(1, Math.ceil(dist / 2)));
    const l0 = l;
    for (let k = 1; k <= passos; k++) {
      const u = k / passos;
      const v = 1 - u;
      out.push({ x: v * v * a.x + 2 * v * u * X(i - 1) + u * u * fim.x, y: v * v * a.y + 2 * v * u * Y(i - 1) + u * u * fim.y, l: l0 + (alvo - l0) * u });
    }
    l = alvo;
    ang = novo;
  }
  if (f === "pincel" && out.length > 2) afinar(out, e * 5);
  return out;
}

/** O pincel entra e sai fino. */
function afinar(pts: PontoTraco[], alcance: number) {
  for (const lista of [pts, [...pts].reverse()]) {
    let d = 0;
    for (let i = 0; i < lista.length && d < alcance; i++) {
      if (i > 0) d += Math.hypot(lista[i].x - lista[i - 1].x, lista[i].y - lista[i - 1].y);
      lista[i].l *= 0.25 + 0.75 * Math.min(1, d / alcance);
    }
  }
}

/** Sorteio sempre igual: o mesmo spray sai igual no PC e no celular. */
export function sorteio(semente: number): () => number {
  let s = (semente >>> 0) || 1;
  return () => {
    s = (Math.imul(s, 1103515245) + 12345) >>> 0;
    return ((s >>> 8) & 0xffff) / 0x10000;
  };
}

/** Pontos de tinta do spray: x, y e raio. */
export function gotas(item: Item): [number, number, number][] {
  const r = sorteio(Math.round(Math.abs(item.p[0]) * 10) * 31 + Math.round(Math.abs(item.p[1]) * 10));
  const out: [number, number, number][] = [];
  const raio = item.e * 3;
  let resto = 0;
  const pts = tracar({ ...item, f: "caneta" });
  pts.forEach((pt, i) => {
    resto += i === 0 ? 12 : Math.hypot(pt.x - pts[i - 1].x, pt.y - pts[i - 1].y) * 1.5;
    for (; resto >= 1 && out.length < 30_000; resto--) {
      const a = r() * Math.PI * 2;
      const d = raio * Math.sqrt(r()) * (0.35 + 0.65 * r());
      out.push([pt.x + Math.cos(a) * d, pt.y + Math.sin(a) * d, 0.4 + r() * (0.5 + item.e * 0.05)]);
    }
  });
  return out;
}

/** Folha ajustada ao espaço: escala e posição do canto. */
export function encaixar(w: number, h: number, larg: number, alt: number): { z: number; x: number; y: number } {
  const z = Math.min(larg / w, alt / h);
  return { z, x: (larg - w * z) / 2, y: (alt - h * z) / 2 };
}
