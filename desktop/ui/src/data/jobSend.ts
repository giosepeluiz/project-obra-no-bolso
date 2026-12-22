// Enviar a obra inteira pelo WhatsApp, em quatro passos (o mesmo do Android em core/EnvioObra.kt).
import type { Obra } from "../types";
import { nomeAutomatico } from "../jobName";
import { semFormato } from "./richText";

export const PASSOS = ["desenho", "equipamentos", "fotos", "acesso"] as const;
export type Passo = (typeof PASSOS)[number];
/** Muitos arquivos de uma vez travam o WhatsApp: cada passo vai em partes deste tamanho. */
export const POR_PARTE = 30;

export interface PassoEnvio { id: Passo; arquivos: number; partes: number; texto: string; existe: boolean }

const vivos = <T extends { deletedAt?: string | null }>(l: T[]) => l.filter((x) => !x.deletedAt);
const medida = (m: string) => (/\d\s*$/.test(m) ? `${m.trim()} cm` : m.trim());

/** Quantos arquivos de cada passo; a separação é a mesma de "Baixar tudo em pastas". */
function contar(o: Obra): Record<Passo, number> {
  const n = { desenho: 0, equipamentos: 0, fotos: 0, acesso: 0 };
  const equipamentos = vivos(o.appliances);
  const deEquipamento = new Set(equipamentos.flatMap((e) => e.photos ?? []));
  for (const f of vivos(o.photos)) {
    if (f.context === "appliance" || deEquipamento.has(f.id)) n.equipamentos++;
    else if (f.context === "access") n.acesso++;
    else if (f.context === "technical_drawing" || f.context === "draft") n.desenho++;
    else n.fotos++;
  }
  for (const a of vivos(o.attachments)) if (a.kind !== "project" && a.applianceId) n.equipamentos++; else n.fotos++;
  n.acesso += vivos(o.accessVideos).length;
  for (const nota of vivos(o.notes)) n.fotos += (nota.drawing ? 1 : 0) + (nota.media ? 1 : 0);
  return n;
}

/**
 * `efetiva`: a obra com o que herda do prédio, para as mensagens; `obra` e `apartamentos`: de quem são os arquivos.
 * `rotulos`: textos já no idioma da pessoa.
 */
export function passosDoEnvio(obra: Obra, efetiva: Obra, apartamentos: Obra[], rotuloCodigo: string, rotulos: { item: string; corte: string; titulos: Record<Passo, string> }): PassoEnvio[] {
  const d = efetiva.details;
  const nome = nomeAutomatico(d.fo.value, d.client.value, d.owner.value, rotuloCodigo) || d.name.value.toUpperCase();
  const cabecalho = obra.buildingId ? `${nome} – ${obra.details.name.value.toUpperCase()}` : nome;
  const linhasEquip = (o: Obra) => vivos(o.appliances).map((e, i) => {
    const produto = [e.label, e.brand, e.model].map((x) => x.trim()).filter(Boolean).join(" ");
    return `${rotulos.item} ${i + 1}: ${produto}${e.cutoutSize?.trim() ? ` (${rotulos.corte} ${medida(e.cutoutSize)})` : ""}`;
  });
  const equip = [
    ...linhasEquip(efetiva),
    ...apartamentos.flatMap((a) => { const l = linhasEquip(a); return l.length ? ["", a.details.name.value.toUpperCase(), ...l] : []; }),
  ];
  const loc = efetiva.location.captured?.link || efetiva.location.expected?.link || "";
  const acesso = [
    d.address.value.trim(), loc,
    ...vivos(obra.notes).filter((n) => n.origin === "access" && !n.drawing && !n.media).map((n) => semFormato(n.text).trim()),
  ].filter(Boolean);
  const com = (titulo: string, linhas: string[]) => (linhas.length ? `${titulo}:\n${linhas.join("\n").trim()}` : titulo);
  const T = (p: Passo) => rotulos.titulos[p].toUpperCase();
  const textos: Record<Passo, string> = { desenho: cabecalho, equipamentos: com(T("equipamentos"), equip), fotos: T("fotos"), acesso: com(T("acesso"), acesso) };
  const total = [obra, ...apartamentos].map(contar);
  return PASSOS.map((id) => {
    const arquivos = total.reduce((s, n) => s + n[id], 0);
    return { id, arquivos, partes: Math.max(1, Math.ceil(arquivos / POR_PARTE)), texto: textos[id], existe: arquivos > 0 || (id === "equipamentos" && equip.length > 0) || (id === "acesso" && acesso.length > 0) };
  });
}
