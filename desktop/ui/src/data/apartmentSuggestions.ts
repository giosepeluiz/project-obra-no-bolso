// Autocompletar de nomes de apartamento: aprende o padrão com os que já existem e com o que se escreve.
// Não usa internet nem IA. As mesmas regras estão no Android, em `SugestoesApartamento`.
import { separarNomes } from "./building";

type Tipo = "lado" | "letra" | "numero" | "";
interface Unidade { bloco: string; sep: string; andar: number; tipo: Tipo; lado: string; meio: string }

const MAX = 6;
/** Ordem em que se oferecem os lados. */
const LADOS = ["ESQ", "DTO", "FRT", "FRT-ESQ", "FRT-DTO"];
const EXTENSO: Record<string, string> = { ESQ: "Esquerdo", DTO: "Direito", FRT: "Frente", "FRT-ESQ": "Frente-Esquerdo", "FRT-DTO": "Frente-Direito" };
const ESQ = ["ESQ", "ESQUERDO", "ESQUERDA"];
const DTO = ["DTO", "DIREITO", "DIREITA", "DRT"];
const FRT = ["FRT", "FRENTE"];
const FORMAS: Record<string, string[]> = {
  ESQ, DTO, FRT,
  "FRT-ESQ": ["FE", ...FRT.flatMap((f) => ESQ.map((e) => f + e))],
  "FRT-DTO": ["FD", ...FRT.flatMap((f) => DTO.map((d) => f + d))],
};
const junto = (s: string) => s.toUpperCase().replace(/[\s.\-/]/g, "");
const RE_BLOCO = /^(?:BLOCO\s*|BL\.?\s+)([A-Z0-9]{1,3})(?![A-Z0-9])(\s*[-–:]?\s*)/;

/** Nome completo → partes; null quando não segue nenhum padrão conhecido (ex.: "LOJA"). */
function ler(nome: string): Unidade | null {
  let r = nome.trim().toUpperCase();
  const b = RE_BLOCO.exec(r);
  if (b) r = r.slice(b[0].length);
  const base = { bloco: b?.[1] ?? "", sep: b?.[2] || " ", meio: "" };
  const n = /^(\d{1,2})(\d{2})$/.exec(r);
  if (n) return { ...base, andar: Number(n[1]), tipo: "numero", lado: n[2] };
  const m = /^(R\/?C|CAVE|CV|\d{1,2})(\s*[º°ª]?\s*)(.*)$/.exec(r);
  if (!m) return null;
  const andar = m[1].startsWith("R") ? 0 : m[1].startsWith("C") ? -1 : Number(m[1]);
  if (!m[3]) return { ...base, andar, tipo: "", lado: "" };
  const lado = LADOS.find((l) => FORMAS[l].includes(junto(m[3])));
  if (lado) return { ...base, andar, tipo: "lado", lado };
  return /^[A-Z]$/.test(m[3]) ? { ...base, andar, tipo: "letra", lado: m[3], meio: m[2] } : null;
}

const unicos = <T,>(l: T[]) => [...new Set(l)];

/** Sugestões para o último nome que está a ser escrito. Uma que acaba em espaço é só o começo ("BLOCO A "). */
export function sugerirApartamentos(texto: string, existentes: string[]): string[] {
  const corte = Math.max(texto.lastIndexOf("\n"), texto.lastIndexOf(","), texto.lastIndexOf(";")) + 1;
  const pedaco = texto.slice(corte).trim().toUpperCase();
  const nomes = [...existentes, ...separarNomes(texto.slice(0, corte))];
  const lidos = nomes.map(ler).filter((u): u is Unidade => u !== null);
  const ultimo = lidos[lidos.length - 1];
  const tipo = ultimo?.tipo;
  const doTipo = (t: Tipo) => lidos.filter((u) => u.tipo === t);

  // Escreve como a pessoa já escreve: por extenso ou abreviado, maiúsculas ou não.
  const extenso = nomes.some((n) => /ESQUERD|DIREIT|FRENTE/i.test(n));
  const maiusculas = !nomes.some((n) => /[a-zà-ú]/.test(n));
  const sep = [...lidos].reverse().find((u) => u.bloco)?.sep ?? " ";
  const meio = [...doTipo("letra")].reverse()[0]?.meio ?? "";
  const nomeBloco = (b: string) => `${maiusculas ? "BLOCO" : "Bloco"} ${b}`;
  const escrever = (bloco: string, andar: number, t: Tipo, lado: string) => {
    const piso = andar === 0 ? "R/C" : andar < 0 ? "CAVE" : String(andar);
    const porExtenso = maiusculas ? EXTENSO[lado]?.toUpperCase() : EXTENSO[lado];
    const nome =
      t === "numero" ? piso + lado
      : t === "letra" ? piso + (andar > 0 ? meio : " ") + lado
      : [piso + (andar > 0 ? "º" : ""), extenso ? porExtenso : lado].filter(Boolean).join(" ");
    return (bloco ? nomeBloco(bloco) + sep : "") + nome;
  };

  const usadosDe = (t: Tipo) => {
    const l = unicos(doTipo(t).map((u) => u.lado));
    return t === "lado" ? LADOS.filter((x) => l.includes(x)) : l.sort();
  };
  const proximoLado = (t: Tipo): string[] => {
    const u = usadosDe(t);
    if (t === "lado") return LADOS.filter((l) => !u.includes(l)).slice(0, 1);
    const fim = u[u.length - 1];
    if (t === "letra") return !fim ? ["A"] : fim < "Z" ? [String.fromCharCode(fim.charCodeAt(0) + 1)] : [];
    if (t === "numero") return Number(fim ?? 0) < 99 ? [String(Number(fim ?? 0) + 1).padStart(2, "0")] : [];
    return [];
  };

  /** O que costuma vir a seguir: o que falta no andar, depois os andares vizinhos. */
  const seguintes = (bloco: string): string[] => {
    if (tipo === undefined) return ["1º ESQ", "1A", "101"].map((n) => (bloco ? `${nomeBloco(bloco)} ${n}` : n));
    const todos = doTipo(tipo);
    const aqui = todos.filter((u) => u.bloco === bloco);
    const lados = usadosDe(tipo);
    if (!aqui.length) {
      const primeiro = Math.min(...todos.map((u) => u.andar));
      return lados.map((l) => escrever(bloco, primeiro, tipo, l));
    }
    const andares = unicos(aqui.map((u) => u.andar)).sort((a, b) => a - b);
    const atual = aqui[aqui.length - 1].andar;
    const saida = [atual, ...andares.filter((a) => a !== atual)].flatMap((a) => lados.map((l) => escrever(bloco, a, tipo, l)));
    if (unicos(todos.map((u) => u.andar)).length === 1) saida.push(...proximoLado(tipo).map((l) => escrever(bloco, atual, tipo, l)));
    const [baixo, alto] = [andares[0] - 1, andares[andares.length - 1] + 1];
    if (alto <= 99) saida.push(...lados.map((l) => escrever(bloco, alto, tipo, l)));
    if (baixo >= (tipo === "numero" ? 1 : 0)) saida.push(...lados.map((l) => escrever(bloco, baixo, tipo, l)));
    return saida;
  };

  const escolher = (): string[] => {
    if (!pedaco) return tipo === undefined ? [...seguintes(""), `${nomeBloco("A")} `] : seguintes(ultimo.bloco);
    if ("BLOCO".startsWith(pedaco) || pedaco === "BL.") {
      const blocos = unicos(lidos.map((u) => u.bloco).filter(Boolean)).reverse();
      const maior = [...blocos].sort((a, b) => a.localeCompare(b, undefined, { numeric: true })).pop();
      const novo = !maior ? ["A", "1"] : /^\d+$/.test(maior) ? [String(Number(maior) + 1)] : /^[A-Y]$/.test(maior) ? [String.fromCharCode(maior.charCodeAt(0) + 1)] : [];
      return [...blocos, ...novo].map((b) => `${nomeBloco(b)} `);
    }
    const b = RE_BLOCO.exec(pedaco);
    const resto = b ? pedaco.slice(b[0].length) : pedaco;
    const bloco = b?.[1] ?? ultimo?.bloco ?? "";
    if (!resto) return seguintes(bloco);
    const comecam = (r: string) => LADOS.filter((l) => FORMAS[l].some((f) => f.startsWith(junto(r))));
    const m = /^(R\/?C?|CAVE|CAV|CA|CV|C|\d{1,4})\s*([º°ª]?)\s*(.*)$/.exec(resto);
    if (!m) {
      // Só o lado ("esq"): os próximos que têm esse lado.
      const l = comecam(resto);
      return seguintes(bloco).filter((n) => l.includes(ler(n)?.lado ?? ""));
    }
    const [, piso, ordinal, r] = m;
    if (/^\d/.test(piso) && !ordinal && !r && (tipo === "numero" || piso.length > 2)) {
      if (tipo !== "numero") return [];
      const fins = [...usadosDe("numero"), ...proximoLado("numero")];
      const casam = Array.from({ length: 99 }, (_, i) => i + 1).flatMap((a) => fins.map((f) => `${a}${f}`)).filter((n) => n.startsWith(piso));
      // "30" é o começo de 301, não de 3001.
      return casam.filter((n) => n.length === casam[0].length).map((n) => escrever(bloco, Number(n.slice(0, -2)), "numero", n.slice(-2)));
    }
    if (piso.length > 2 && /^\d/.test(piso)) return [];
    const andar = piso.startsWith("R") ? 0 : piso.startsWith("C") ? -1 : Number(piso);
    const usados = usadosDe("lado");
    const lados = (r ? comecam(r) : [...usados, ...LADOS.filter((l) => !usados.includes(l))]).map((l) => escrever(bloco, andar, "lado", l));
    const letras = (r ? (/^[A-Z]$/.test(r) ? [r] : []) : unicos([...usadosDe("letra"), ...proximoLado("letra")])).map((l) => escrever(bloco, andar, "letra", l));
    const soAndar = r ? [] : [escrever(bloco, andar, "", "")];
    if (tipo === "letra") return letras.length ? letras : lados;
    if (tipo === "lado") return r ? [...lados, ...letras] : lados;
    if (tipo === "") return [...soAndar, ...lados, ...letras];
    return ordinal ? [...lados, ...soAndar] : r ? [...lados, ...letras] : [...lados.slice(0, 3), ...letras, ...soAndar];
  };

  const usados = new Set([...nomes.map((n) => n.toUpperCase()), pedaco]);
  return unicos(escolher()).filter((n) => !usados.has(n.toUpperCase())).slice(0, MAX);
}

/** Troca o nome que está a ser escrito pela sugestão e já deixa pronto para o próximo. */
export function aplicarSugestao(texto: string, sugestao: string): string {
  const corte = Math.max(texto.lastIndexOf("\n"), texto.lastIndexOf(","), texto.lastIndexOf(";")) + 1;
  const antes = texto.slice(0, corte);
  return antes + (/[,;]$/.test(antes) ? " " : "") + sugestao + (sugestao.endsWith(" ") ? "" : "\n");
}

// ----- Correção dos nomes escritos à mão -----

const PALAVRAS = ["ESQUERDO", "DIREITO", "FRENTE", "ESQUERDA", "DIREITA"];
const ABREVIADAS: Record<string, string> = {
  ESQ: "ESQ", EQS: "ESQ", SEQ: "ESQ", ESC: "ESQ", DTO: "DTO", DOT: "DTO", TDO: "DTO", DTP: "DTO", DRT: "DTO",
  FRT: "FRT", FTR: "FRT", DIR: "DIR",
};

/** Letras trocadas, a mais, a menos ou fora de ordem entre duas palavras. */
function distancia(a: string, b: string): number {
  const d = Array.from({ length: a.length + 1 }, (_, i) => Array.from({ length: b.length + 1 }, (_, j) => (i ? (j ? 0 : i) : j)));
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
      if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
    }
  }
  return d[a.length][b.length];
}

/** Palavra certa (ou null), em maiúsculas só se foi escrita assim. */
function palavraCerta(escrita: string, certas: string[]): string | null {
  const u = escrita.toUpperCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
  if (u.length < 4) return null;
  let melhor = certas.find((c) => c.startsWith(u)) ?? null;
  if (!melhor) {
    let menor = u.length < 6 ? 1 : 2;
    for (const c of certas) {
      const n = distancia(u, c);
      if (n < menor || (n === menor && !melhor)) [menor, melhor] = [n, c];
    }
  }
  if (!melhor) return null;
  return escrita === escrita.toUpperCase() ? melhor : melhor[0] + melhor.slice(1).toLowerCase();
}

const ladoCerto = (p: string) => ABREVIADAS[p.toUpperCase()] ?? palavraCerta(p, PALAVRAS);

/**
 * Acerta um nome de apartamento: "2 esqerdo" → "2º Esquerdo", "bolco a rc dto" → "Bloco A R/C DTO".
 * Só mexe no que reconhece (bloco, andar, lado, letra); o resto ("LOJA 2") fica como foi escrito.
 */
export function corrigirNome(nome: string): string {
  let r = nome.trim().replace(/\s+/g, " ").replace(/^(bloco)(?=[a-z](?![a-z]))/i, "$1 ");
  let bloco = "";
  const b = /^([A-Za-zÀ-ÿ]+)\.?\s*([A-Za-z0-9]{1,3})(?![A-Za-z0-9À-ÿ])(\s*[-–:]?\s*)/.exec(r);
  const certa = b && (/^BL$/i.test(b[1]) ? "BL" : palavraCerta(b[1], ["BLOCO"]));
  if (b && certa) {
    r = r.slice(b[0].length);
    bloco = `${certa} ${b[2].toUpperCase()}${r ? b[3] || " " : ""}`;
  }
  const m = /^(R\s?\/?\s?C(?![A-ZÀ-ÿ])|CAVE(?![A-ZÀ-ÿ])|CV(?![A-ZÀ-ÿ])|\d{1,2}(?!\d))(\s*\.?[º°ª]|O(?=[\s.-]*[A-Z]{3}))?([\s.-]*)(.*)$/i.exec(r);
  if (!m) return bloco + r;
  const [, piso, ordinal, meio, resto] = m;
  const numero = /^\d/.test(piso);
  const andar = numero ? piso : /^R/i.test(piso) ? "R/C" : piso.toUpperCase();
  const primeira = /^[A-Za-zÀ-ÿ]+/.exec(resto)?.[0] ?? "";
  if (/^andar$/i.test(primeira) || ladoCerto(primeira)) {
    const lado = resto.replace(/[A-Za-zÀ-ÿ]+/g, (p) => ladoCerto(p) ?? p).replace(/\.$/, "");
    return `${bloco}${andar}${numero ? "º" : ""} ${lado}`;
  }
  return bloco + andar + (ordinal && numero ? "º" : "") + (resto ? meio : "") + (/^[a-z]$/i.test(resto) ? resto.toUpperCase() : resto);
}
