// Itens do checklist de conferência: lista de fábrica + o que a pessoa personalizou.
import type { ItemConferenciaConfig, Obra } from "./types";

type Tr = (k: string, v?: Record<string, string | number>) => string;

/** Espelha `itens_conferencia_padrao` do núcleo (rótulo vazio = texto traduzido). */
export function itensConferenciaPadrao(): ItemConferenciaConfig[] {
  const base: [string, string][] = [
    ["medidas", "countertop"], ["modulos_moveis", "countertop"], ["centro_equipamentos", "countertop"],
    ["rodatampos_forras", "finishes"], ["rasgos_rebaixo", "finishes"], ["acessorios_bancada", "finishes"],
    ["tomadas", "finishes"], ["equipamentos", "finishes"], ["fotos_obra", "finishes"],
    ["acesso_obra", "logistics"], ["elevadores_escadas", "logistics"], ["estacionamento", "logistics"],
  ];
  return base.map(([id, group], i) => ({ id, group, label: "", builtIn: true, order: i + 1, deletedAt: null }));
}

/** Rótulo dinâmico de centro conforme os equipamentos ativos da obra. */
export function rotuloCentroConferencia(obra: Obra, t: Tr): string {
  const ativos = new Set(obra.appliances.filter((e) => !e.deletedAt).map((e) => e.category));
  const encontrados: string[] = [];
  if (ativos.has("lava-loica")) encontrados.push(t("conferencia.centro_lava_loica"));
  if (ativos.has("tanque")) encontrados.push(t("conferencia.centro_tanque"));
  if (ativos.has("lavatorio-wc")) encontrados.push(t("conferencia.centro_lavatorio"));
  if (ativos.has("placa") || ativos.has("placa-extra")) encontrados.push(t("conferencia.centro_placa"));
  if (encontrados.length === 0) return t("conferencia.centro_padrao");
  const texto =
    encontrados.length === 1
      ? encontrados[0]
      : `${encontrados.slice(0, -1).join(", ")}${t("conferencia.centro_conector")}${encontrados[encontrados.length - 1]}`;
  return t("conferencia.centro_prefixo", { itens: texto });
}

export interface ItemConferenciaTela {
  id: string;
  grupo: string;
  rotulo: string;
}

export interface GrupoConferencia {
  chave: string;
  titulo: string;
  itens: ItemConferenciaTela[];
}

const GRUPOS_FABRICA: Record<string, string> = {
  countertop: "conferencia.grupo_bancada",
  finishes: "conferencia.grupo_acabamentos",
  logistics: "conferencia.grupo_logistica",
};

export function tituloGrupoConferencia(grupo: string, t: Tr): string {
  const chave = GRUPOS_FABRICA[grupo];
  return chave ? t(chave) : grupo.trim() || t("conferencia.grupo_outros");
}

/** Texto do item: o que a pessoa escreveu ou, se vazio, o texto traduzido do app. */
export function rotuloItemConferencia(item: ItemConferenciaConfig, obra: Obra, t: Tr): string {
  if (item.label.trim()) return item.label.trim();
  return item.id === "centro_equipamentos" ? rotuloCentroConferencia(obra, t) : t(`conferencia.${item.id}`);
}

/** Itens visíveis (não ocultos), na ordem escolhida. Sem personalização vale a lista de fábrica. */
export function itensConferenciaVisiveis(obra: Obra, config: ItemConferenciaConfig[] | null | undefined, t: Tr): ItemConferenciaTela[] {
  const lista = config && config.length > 0 ? config : itensConferenciaPadrao();
  return [...lista]
    .map((it, i) => ({ it, i }))
    .sort((a, b) => (a.it.order ?? 0) - (b.it.order ?? 0) || a.i - b.i)
    .filter(({ it }) => !it.deletedAt)
    .map(({ it }) => ({ id: it.id, grupo: it.group, rotulo: rotuloItemConferencia(it, obra, t) }));
}

/** Agrupa na ordem em que cada grupo aparece pela primeira vez. */
export function gruposDaConferencia(obra: Obra, config: ItemConferenciaConfig[] | null | undefined, t: Tr): GrupoConferencia[] {
  const grupos: GrupoConferencia[] = [];
  for (const item of itensConferenciaVisiveis(obra, config, t)) {
    let g = grupos.find((x) => x.chave === item.grupo);
    if (!g) {
      g = { chave: item.grupo, titulo: tituloGrupoConferencia(item.grupo, t), itens: [] };
      grupos.push(g);
    }
    g.itens.push(item);
  }
  return grupos;
}
