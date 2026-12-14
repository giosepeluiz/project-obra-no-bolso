// Pintura do desenho. A borracha só apaga o que foi desenhado, nunca a foto de fundo nem a grade.

export const FERRAMENTAS = ["lapis", "caneta", "giz", "pincel", "canetao", "borracha", "texto"] as const;
export type Ferramenta = (typeof FERRAMENTAS)[number];

export const CORES: [string, string][] = [
  ["preto", "#15191E"], ["marinho", "#1F3A5F"], ["azul", "#1D6FD1"], ["verde", "#1E7F4F"], ["vermelho", "#B42318"],
  ["laranja", "#D9680A"], ["amarelo", "#E3B23C"], ["roxo", "#6B3FA0"], ["castanho", "#7A4A21"], ["cinza", "#6B7280"],
];
export const ESPESSURAS = [2, 4, 6, 10, 16];
/** Letra manuscrita que já vem com o Windows. */
export const LETRA = '"Segoe Print", "Comic Sans MS", cursive';
export const tamanhoTexto = (largura: number) => 16 + largura * 2;

export interface Ponto {
  x: number;
  y: number;
}

export type Item =
  | { tipo: Exclude<Ferramenta, "texto">; cor: string; largura: number; pontos: Ponto[] }
  | { tipo: "texto"; cor: string; largura: number; pontos: [Ponto]; texto: string };

const ESTILO: Record<Exclude<Ferramenta, "texto">, { escala: number; opacidade: number; ponta: CanvasLineCap; tracejado?: number[] }> = {
  lapis: { escala: 0.7, opacidade: 0.75, ponta: "round" },
  caneta: { escala: 1, opacidade: 1, ponta: "round" },
  giz: { escala: 2.2, opacidade: 0.8, ponta: "round", tracejado: [0.5, 2.5] },
  pincel: { escala: 3, opacidade: 0.5, ponta: "round" },
  canetao: { escala: 4, opacidade: 0.85, ponta: "square" },
  borracha: { escala: 5, opacidade: 1, ponta: "round" },
};

export function pintarItem(ctx: CanvasRenderingContext2D, item: Item) {
  ctx.save();
  if (item.tipo === "texto") {
    ctx.fillStyle = item.cor;
    ctx.font = `${tamanhoTexto(item.largura)}px ${LETRA}`;
    ctx.textBaseline = "middle";
    // Texto junto à margem recua para caber; se for maior que o desenho, é comprimido.
    const livre = ctx.canvas.width - 8;
    const x = Math.max(4, Math.min(item.pontos[0].x, ctx.canvas.width - 4 - ctx.measureText(item.texto).width));
    ctx.fillText(item.texto, x, item.pontos[0].y, livre);
  } else {
    const e = ESTILO[item.tipo];
    if (item.tipo === "borracha") ctx.globalCompositeOperation = "destination-out";
    ctx.globalAlpha = e.opacidade;
    ctx.strokeStyle = item.cor;
    ctx.lineWidth = item.largura * e.escala;
    ctx.lineCap = e.ponta;
    ctx.lineJoin = "round";
    // O giz é um traço granulado: três passagens tracejadas, ligeiramente desencontradas.
    const passagens = e.tracejado ? [-0.3, 0, 0.3] : [0];
    passagens.forEach((desvio, n) => {
      const d = desvio * item.largura * e.escala;
      if (e.tracejado) {
        ctx.lineWidth = item.largura * e.escala * 0.45;
        ctx.setLineDash(e.tracejado.map((v) => v * item.largura));
        ctx.lineDashOffset = n * item.largura;
      }
      ctx.beginPath();
      ctx.moveTo(item.pontos[0].x + d, item.pontos[0].y + d);
      // Um toque sem arrastar também deixa um ponto.
      for (const p of item.pontos.length > 1 ? item.pontos.slice(1) : item.pontos) ctx.lineTo(p.x + d, p.y + d);
      ctx.stroke();
    });
  }
  ctx.restore();
}
