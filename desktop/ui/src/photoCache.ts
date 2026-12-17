/** Cache LRU em memória para fotos abertas unitariamente em tamanho cheio e vídeos já carregados no Desktop UI. */
const LIMITE_ITENS = 60;
const cacheMidia = new Map<string, string>();
const emAndamento = new Map<string, Promise<string>>();

export function chaveFotoCache(obraId: string, fotoId: string, miniatura: boolean): string {
  return `${miniatura ? "thumb" : "full"}:${obraId}:${fotoId}`;
}

export function chaveVideoCache(obraId: string, videoId: string): string {
  return `video:${obraId}:${videoId}`;
}

export function obterMidiaCache(chave: string): string | undefined {
  const valor = cacheMidia.get(chave);
  if (valor !== undefined) {
    // Atualiza posição LRU no Map
    cacheMidia.delete(chave);
    cacheMidia.set(chave, valor);
  }
  return valor;
}

export function gravarMidiaCache(chave: string, url: string): void {
  if (!url) return;
  if (cacheMidia.has(chave)) {
    cacheMidia.delete(chave);
  } else if (cacheMidia.size >= LIMITE_ITENS) {
    const maisAntigo = cacheMidia.keys().next().value;
    if (maisAntigo !== undefined) cacheMidia.delete(maisAntigo);
  }
  cacheMidia.set(chave, url);
}

export function carregarComCache(chave: string, carregador: () => Promise<string>): Promise<string> {
  const existente = obterMidiaCache(chave);
  if (existente) return Promise.resolve(existente);
  const pendente = emAndamento.get(chave);
  if (pendente) return pendente;
  const promessa = carregador()
    .then((url) => {
      if (url) gravarMidiaCache(chave, url);
      return url;
    })
    .finally(() => {
      emAndamento.delete(chave);
    });
  emAndamento.set(chave, promessa);
  return promessa;
}

export function invalidarCacheObra(obraId: string): void {
  for (const k of Array.from(cacheMidia.keys())) {
    if (k.includes(`:${obraId}:`)) cacheMidia.delete(k);
  }
}

export function limparCacheMidia(): void {
  cacheMidia.clear();
  emAndamento.clear();
}
