// Seleção como no Windows: Ctrl marca/desmarca o clicado, Shift marca o intervalo desde a última âncora.

export interface ResultadoSelecao {
  selecionadas: string[];
  ancora: string | null;
}

/**
 * Calcula a nova seleção depois de um clique.
 * - `ordemIds`: os itens na ordem em que aparecem na tela (para o intervalo do Shift).
 * - Shift: marca de `ancora` até `id`; com Ctrl junto, soma ao que já estava marcado.
 * - Ctrl, ou clique simples com a seleção ligada: inverte só o clicado e ele vira a nova âncora.
 */
export function selecionarComTeclas(
  ordemIds: string[],
  atuais: string[],
  ancora: string | null,
  id: string,
  teclas: { ctrl: boolean; shift: boolean },
): ResultadoSelecao {
  const posAncora = ancora ? ordemIds.indexOf(ancora) : -1;
  const posId = ordemIds.indexOf(id);
  if (teclas.shift && posAncora >= 0 && posId >= 0) {
    const [ini, fim] = posAncora <= posId ? [posAncora, posId] : [posId, posAncora];
    const intervalo = ordemIds.slice(ini, fim + 1);
    const base = teclas.ctrl ? atuais : [];
    return { selecionadas: [...new Set([...base, ...intervalo])], ancora };
  }
  const selecionadas = atuais.includes(id) ? atuais.filter((x) => x !== id) : [...atuais, id];
  return { selecionadas, ancora: id };
}
