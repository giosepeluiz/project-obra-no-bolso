// Texto da nota escrita com formatação (o mesmo do Android em core/TextoRico.kt).
// A formatação fica no próprio texto, linha a linha, para a junção entre aparelhos continuar a valer:
//   ⟦T⟧ ou ⟦S⟧ no começo da linha = título ou subtítulo
//   ⟦n;i;c:#B5594C|palavras⟧ = trecho formatado (n negrito, i itálico, s sublinhado, r riscado,
//   c: cor, m: marca-texto, t: tamanho p/g/e, f: fonte mao/serif/mono)

export type EstiloLinha = "" | "T" | "S";
export type Tamanho = "p" | "g" | "e";
export type Fonte = "mao" | "serif" | "mono";

/** Um atributo por letra e um estilo por linha. As letras são unidades UTF-16, como no Android. */
export interface TextoRico {
  t: string;
  a: string[];
  l: EstiloLinha[];
}

export const MAX_VISIVEL = 5000;
const ORDEM = "nisrcmtf";
const VALIDO = /^(?:[nisr]|[cm]:#[0-9A-Fa-f]{6}|t:[pge]|f:(?:mao|serif|mono))$/;
const semMarcas = (s: string) => s.replace(/[⟦⟧]/g, "").replace(/\r\n?/g, "\n");

export function atributos(a: string): Record<string, string> {
  return Object.fromEntries(a.split(";").filter(Boolean).map((p) => [p[0], p.slice(2)]));
}
const juntarAtributos = (m: Record<string, string>) =>
  [...ORDEM].filter((k) => k in m).map((k) => (m[k] ? `${k}:${m[k]}` : k)).join(";");
const limpar = (codigos: string) => juntarAtributos(atributos(codigos.split(";").filter((c) => VALIDO.test(c)).join(";")));

export function lerRico(texto: string): TextoRico {
  const doc: TextoRico = { t: "", a: [], l: [] };
  texto.replace(/\r\n?/g, "\n").split("\n").forEach((linha, i) => {
    if (i > 0) {
      doc.t += "\n";
      doc.a.push("");
    }
    const est = /^⟦([TS])⟧/.exec(linha);
    doc.l.push((est?.[1] ?? "") as EstiloLinha);
    const por = (s: string, a: string) => {
      const limpo = semMarcas(s);
      doc.t += limpo;
      for (let k = 0; k < limpo.length; k++) doc.a.push(a);
    };
    let resto = 0;
    const corpo = est ? linha.slice(3) : linha;
    // Marca sem fecho (texto cortado) vale até o fim da linha.
    for (const m of corpo.matchAll(/⟦([^⟦⟧|]*)\|([^⟦⟧]*)⟧?/g)) {
      por(corpo.slice(resto, m.index), "");
      por(m[2], limpar(m[1]));
      resto = m.index + m[0].length;
    }
    por(corpo.slice(resto), "");
  });
  return doc;
}

/** Trechos seguidos com os mesmos atributos, linha a linha. */
export function linhasDe(doc: TextoRico): { estilo: EstiloLinha; texto: string; inicio: number; trechos: { t: string; a: string }[] }[] {
  let inicio = 0;
  return doc.t.split("\n").map((texto, i) => {
    const trechos: { t: string; a: string }[] = [];
    for (let k = 0; k < texto.length; k++) {
      const a = doc.a[inicio + k];
      const ultimo = trechos[trechos.length - 1];
      if (ultimo && ultimo.a === a) ultimo.t += texto[k];
      else trechos.push({ t: texto[k], a });
    }
    const linha = { estilo: doc.l[i] ?? "", texto, inicio, trechos };
    inicio += texto.length + 1;
    return linha;
  });
}

export const escreverRico = (doc: TextoRico): string =>
  linhasDe(doc).map((l) => (l.estilo && l.texto ? `⟦${l.estilo}⟧` : "") + l.trechos.map((r) => (r.a ? `⟦${r.a}|${r.t}⟧` : r.t)).join("")).join("\n");

/** Só o texto: mantém as quebras de linha e deixa uma linha em branco depois do título. */
export function semFormato(texto: string): string {
  if (!texto.includes("⟦")) return texto;
  const linhas = linhasDe(lerRico(texto));
  return linhas.map((l, i) => (l.estilo === "T" && l.texto.trim() && linhas[i + 1]?.texto.trim() ? `${l.texto}\n` : l.texto)).join("\n");
}

// ---------- Listas ----------

export interface MarcaLista { recuo: string; marca: string; tamanho: number; ordenada: boolean }

/** "- ", "* ", "• " são lista; "1. ", "1) ", "a. ", "a) " são lista ordenada. */
export function marcaDeLista(linha: string): MarcaLista | null {
  const m = /^(\s*)([-–*•]|(?:\d{1,3}|[A-Za-z])[.)])[ \t]/.exec(linha);
  return m && { recuo: m[1], marca: m[2], tamanho: m[0].length, ordenada: m[2].length > 1 };
}
export function proximaMarca(m: MarcaLista): string {
  if (!m.ordenada) return `${m.recuo}${m.marca} `;
  const fim = m.marca.slice(-1);
  const v = m.marca.slice(0, -1);
  const seg = /\d/.test(v) ? String(Number(v) + 1) : /[zZ]/.test(v) ? v : String.fromCharCode(v.charCodeAt(0) + 1);
  return `${m.recuo}${seg}${fim} `;
}

// ---------- Mudanças ----------

const linhaDe = (t: string, pos: number) => t.slice(0, pos).split("\n").length - 1;

export function substituir(doc: TextoRico, ini: number, fim: number, novo: string, a = ""): TextoRico {
  const texto = semMarcas(novo).slice(0, Math.max(0, MAX_VISIVEL - (doc.t.length - (fim - ini))));
  const [p, u] = [linhaDe(doc.t, ini), linhaDe(doc.t, fim)];
  const linhas = texto.split("\n").length;
  const l = [...doc.l.slice(0, p + 1), ...Array<EstiloLinha>(linhas - 1).fill(""), ...doc.l.slice(u + 1)];
  return { t: doc.t.slice(0, ini) + texto + doc.t.slice(fim), a: [...doc.a.slice(0, ini), ...[...Array(texto.length).keys()].map((k) => (texto[k] === "\n" ? "" : a)), ...doc.a.slice(fim)], l };
}

/** Liga, troca (`valor`) ou tira (`null`) um atributo no trecho. */
export function formatar(doc: TextoRico, ini: number, fim: number, chave: string, valor: string | null): TextoRico {
  return { ...doc, a: doc.a.map((x, i) => (i < ini || i >= fim || doc.t[i] === "\n" ? x : mudarAtributo(x, chave, valor))) };
}
export function mudarAtributo(a: string, chave: string, valor: string | null): string {
  const m = atributos(a);
  if (valor === null) delete m[chave];
  else m[chave] = valor;
  return juntarAtributos(m);
}
export function temEmTudo(doc: TextoRico, ini: number, fim: number, chave: string): boolean {
  let algum = false;
  for (let i = ini; i < fim; i++) {
    if (doc.t[i] === "\n") continue;
    if (!(chave in atributos(doc.a[i]))) return false;
    algum = true;
  }
  return algum;
}
export function estilizar(doc: TextoRico, ini: number, fim: number, estilo: EstiloLinha): TextoRico {
  const [p, u] = [linhaDe(doc.t, ini), linhaDe(doc.t, fim)];
  return { ...doc, l: doc.l.map((x, i) => (i >= p && i <= u ? estilo : x)) };
}
export const estiloEm = (doc: TextoRico, pos: number): EstiloLinha => doc.l[linhaDe(doc.t, pos)] ?? "";

/** Enter: continua a lista, sai dela na linha vazia, e depois de um título volta ao texto normal. */
export function quebrar(doc: TextoRico, ini: number, fim: number): { doc: TextoRico; pos: number } {
  const inicio = doc.t.lastIndexOf("\n", ini - 1) + 1;
  const linha = doc.t.slice(inicio, (doc.t.indexOf("\n", ini) + 1 || doc.t.length + 1) - 1);
  const m = marcaDeLista(linha);
  if (m && ini >= inicio + m.tamanho) {
    if (ini === fim && !linha.slice(m.tamanho).trim()) return { doc: substituir(doc, inicio, inicio + linha.length, ""), pos: inicio };
    const novo = `\n${proximaMarca(m)}`;
    const d = substituir(doc, ini, fim, novo);
    return { doc: d, pos: Math.min(d.t.length, ini + novo.length) };
  }
  const d = substituir(doc, ini, fim, "\n");
  return { doc: d, pos: Math.min(d.t.length, ini + 1) };
}

/** Põe ou tira a lista nas linhas escolhidas. */
export function alternarLista(doc: TextoRico, ini: number, fim: number, ordenada: boolean): { doc: TextoRico; ini: number; fim: number } {
  const alvo = linhasDe(doc).filter((l) => l.inicio <= fim && l.inicio + l.texto.length >= ini);
  const jaTem = alvo.every((l) => marcaDeLista(l.texto)?.ordenada === ordenada);
  let d = doc;
  let [i, f] = [ini, fim];
  let desvio = 0;
  alvo.forEach((l, n) => {
    const m = marcaDeLista(l.texto);
    const novo = jaTem ? "" : ordenada ? `${n + 1}. ` : "- ";
    const pos = l.inicio + desvio;
    d = substituir(d, pos, pos + (m?.tamanho ?? 0), novo);
    const dif = novo.length - (m?.tamanho ?? 0);
    if (n === 0) i = Math.max(pos, i + dif);
    f = Math.max(pos, f + dif);
    desvio += dif;
  });
  return { doc: d, ini: i, fim: Math.max(i, f) };
}

// ---------- HTML (tela, copiar e imprimir) ----------

export const escaparHtml = (s: string) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
const FONTES: Record<string, string> = { mao: "'Segoe Print','Comic Sans MS',cursive", serif: "Georgia,serif", mono: "Consolas,monospace" };
const TAMANHOS: Record<string, string> = { p: "0.82em", g: "1.3em", e: "1.7em" };

/** `naTela`: a cor mistura-se com a do texto, para se ler também no tema escuro. */
export function css(a: string, naTela: boolean): Record<string, string> {
  const m = atributos(a);
  const s: Record<string, string> = {};
  if ("n" in m) s["font-weight"] = "700";
  if ("i" in m) s["font-style"] = "italic";
  const riscos = [..."sr"].filter((k) => k in m).map((k) => (k === "s" ? "underline" : "line-through"));
  if (riscos.length) s["text-decoration"] = riscos.join(" ");
  if (m.c) s.color = naTela ? `color-mix(in srgb, ${m.c} 60%, var(--color-foreground))` : m.c;
  if (m.m) s["background-color"] = naTela ? `color-mix(in srgb, ${m.m} 45%, transparent)` : `${m.m}99`;
  if (m.t) s["font-size"] = TAMANHOS[m.t];
  if (m.f) s["font-family"] = FONTES[m.f];
  return s;
}
const estiloCss = (a: string, naTela: boolean) => Object.entries(css(a, naTela)).map(([k, v]) => `${k}:${v}`).join(";");

/** Para colar formatado em outro programa. */
export function paraHtml(texto: string): string {
  return linhasDe(lerRico(texto)).map((l) => {
    const dentro = l.trechos.map((r) => (r.a ? `<span style="${escaparHtml(estiloCss(r.a, false))}">${escaparHtml(r.t)}</span>` : escaparHtml(r.t))).join("") || "<br>";
    return l.estilo === "T" ? `<h1>${dentro}</h1>` : l.estilo === "S" ? `<h2>${dentro}</h2>` : `<p style="margin:0">${dentro}</p>`;
  }).join("");
}

/** O miolo do editor: uma `div` por linha, com o texto tal como é (as posições têm de bater certo). */
export function htmlEditor(doc: TextoRico): string {
  return linhasDe(doc).map((l) => {
    const m = marcaDeLista(l.texto);
    const dentro = l.trechos.map((r) => `<span${r.a ? ` data-a="${r.a}" style="${escaparHtml(estiloCss(r.a, true))}"` : ""}>${escaparHtml(r.t)}</span>`).join("") || "<br>";
    return `<div${l.estilo ? ` data-e="${l.estilo}"` : ""}${m ? ' data-lista=""' : ""}>${dentro}</div>`;
  }).join("");
}
