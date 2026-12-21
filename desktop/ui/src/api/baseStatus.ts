/**
 * Estado da base de encastres para a interface: se está atualizando agora e um contador
 * que muda a cada atualização terminada (para quem mostra o total recarregar).
 */
type Estado = { atualizando: boolean; versao: number };
let estado: Estado = { atualizando: false, versao: 0 };
let pendentes = 0;
const ouvintes = new Set<(e: Estado) => void>();

function publicar(novo: Partial<Estado>) {
  estado = { ...estado, ...novo };
  ouvintes.forEach((f) => f(estado));
}

/** Envolve uma atualização da base, marcando o início e o fim. */
export async function acompanharBase<T>(tarefa: () => Promise<T>): Promise<T> {
  pendentes += 1;
  publicar({ atualizando: true });
  try {
    const r = await tarefa();
    publicar({ versao: estado.versao + 1 });
    return r;
  } finally {
    pendentes -= 1;
    if (pendentes === 0) publicar({ atualizando: false });
  }
}

export function estadoBase(): Estado {
  return estado;
}

export function ouvirBase(f: (e: Estado) => void): () => void {
  ouvintes.add(f);
  return () => ouvintes.delete(f);
}
