// Autocompletar de materiais: entende a marca ou a cor, em qualquer ordem.
import catalogo from "./materials.json";

/** Nas pedras naturais a chave é o tipo; o nome usa o singular. */
const SINGULAR: Record<string, string> = {
  Granites: "Granito",
  Marbles: "Mármore",
  Granitos: "Granito",
  "Mármores": "Mármore",
};

const simples = (s: string) => s.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().trim();

const MATERIAIS = Object.entries(catalogo as Record<string, string[]>).flatMap(([chave, cores]) => {
  const marca = SINGULAR[chave] ?? chave;
  return cores.map((cor) => ({ nome: `${marca} ${cor}`, marca: simples(marca), cor: simples(cor) }));
});

/**
 * Ordem: cor ou nome exato, marca que começa pelo texto, cor que começa pelo texto
 * e, por fim, todas as palavras digitadas no início de alguma palavra do nome.
 */
export function sugerirMateriais(consulta: string, limite = 60): string[] {
  const q = simples(consulta);
  if (!q) return [];
  const partes = q.split(/\s+/);
  return MATERIAIS.map((m) => {
    const completo = `${m.marca} ${m.cor}`;
    const palavras = completo.split(/[\s/-]+/);
    const nota =
      m.cor === q || completo === q ? 0
      : m.marca.startsWith(q) ? 1
      : m.cor.startsWith(q) ? 2
      : partes.every((p) => palavras.some((w) => w.startsWith(p))) ? 3
      : -1;
    return { nome: m.nome, nota };
  })
    .filter((m) => m.nota >= 0)
    .sort((a, b) => a.nota - b.nota || a.nome.localeCompare(b.nome))
    .slice(0, limite)
    .map((m) => m.nome);
}
