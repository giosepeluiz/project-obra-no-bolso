// Pintura da nota desenhada (o mesmo do Android em ui/screens/DrawingPaint.kt).
// A borracha só apaga o que foi desenhado, nunca a foto de fundo nem as linhas da folha.
import { gotas, sorteio, tracar, type Folha, type Item, type PontoTraco } from "../data/drawing";

/** Letra manuscrita que já vem com o Windows. */
export const LETRA = '"Segoe Print", "Comic Sans MS", cursive';
export const tamanhoTexto = (e: number) => 12 + e * 2;

/** Tudo num caminho só: preenchido de uma vez, um traço transparente não escurece onde se dobra. */
function contorno(pts: PontoTraco[], fator = 1): Path2D {
  const c = new Path2D();
  const bola = (p: PontoTraco) => {
    c.moveTo(p.x + (p.l * fator) / 2, p.y);
    c.arc(p.x, p.y, Math.max(0.15, (p.l * fator) / 2), 0, Math.PI * 2);
    c.closePath();
  };
  bola(pts[0]);
  for (let i = 1; i < pts.length; i++) {
    const a = pts[i - 1];
    const b = pts[i];
    const d = Math.hypot(b.x - a.x, b.y - a.y);
    if (d < 0.01) continue;
    const nx = -(b.y - a.y) / d / 2;
    const ny = (b.x - a.x) / d / 2;
    const la = a.l * fator;
    const lb = b.l * fator;
    // Mesmo sentido das bolas, senão os dois anulavam-se onde se cruzam.
    c.moveTo(a.x - nx * la, a.y - ny * la);
    c.lineTo(b.x - nx * lb, b.y - ny * lb);
    c.lineTo(b.x + nx * lb, b.y + ny * lb);
    c.lineTo(a.x + nx * la, a.y + ny * la);
    c.closePath();
    bola(b);
  }
  return c;
}

const graos = new Map<string, HTMLCanvasElement>();
/** Grão do lápis (fino) e do giz (com falhas), na cor pedida. */
function grao(cor: string, giz: boolean): HTMLCanvasElement {
  const chave = `${cor}${giz}`;
  const feito = graos.get(chave);
  if (feito) return feito;
  const lado = 96;
  const tela = document.createElement("canvas");
  tela.width = tela.height = lado;
  const ctx = tela.getContext("2d")!;
  const img = ctx.createImageData(lado, lado);
  const r = sorteio(giz ? 7919 : 104729);
  const [vr, vg, vb] = [1, 3, 5].map((i) => parseInt(cor.slice(i, i + 2), 16));
  for (let i = 0; i < lado * lado; i++) {
    const s = r();
    const a = giz ? (s < 0.38 ? 0.08 : 0.55 + 0.45 * r()) : s < 0.16 ? 0.25 : 0.6 + 0.4 * r();
    img.data.set([vr, vg, vb, Math.round(a * 255)], i * 4);
  }
  ctx.putImageData(img, 0, 0);
  if (graos.size > 60) graos.clear();
  graos.set(chave, tela);
  return tela;
}

/** `largura` é a da folha, para o texto não passar da margem. */
export function pintarItem(ctx: CanvasRenderingContext2D, item: Item, largura: number) {
  ctx.save();
  ctx.fillStyle = ctx.strokeStyle = item.c;
  ctx.lineCap = ctx.lineJoin = "round";
  const { p, e } = item;
  switch (item.f) {
    case "texto": {
      ctx.font = `${tamanhoTexto(e)}px ${LETRA}`;
      ctx.textBaseline = "middle";
      const t = item.t ?? "";
      ctx.fillText(t, Math.max(4, Math.min(p[0], largura - 4 - ctx.measureText(t).width)), p[1], largura - 8);
      break;
    }
    case "linha": case "seta": case "retangulo": case "elipse": {
      const [x0, y0] = p;
      const [x1, y1] = p.length >= 6 ? [p[p.length - 3], p[p.length - 2]] : [x0, y0];
      ctx.lineWidth = e;
      ctx.beginPath();
      if (item.f === "retangulo") ctx.rect(Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0));
      else if (item.f === "elipse") ctx.ellipse((x0 + x1) / 2, (y0 + y1) / 2, Math.abs(x1 - x0) / 2, Math.abs(y1 - y0) / 2, 0, 0, Math.PI * 2);
      else {
        ctx.moveTo(x0, y0);
        ctx.lineTo(x1, y1);
        if (item.f === "seta") {
          const a = Math.atan2(y1 - y0, x1 - x0);
          const n = Math.min(8 + e * 2.5, Math.hypot(x1 - x0, y1 - y0));
          for (const lado of [-0.45, 0.45]) {
            ctx.moveTo(x1, y1);
            ctx.lineTo(x1 - Math.cos(a + lado) * n, y1 - Math.sin(a + lado) * n);
          }
        }
      }
      ctx.stroke();
      break;
    }
    case "spray": {
      const c = new Path2D();
      for (const [x, y, r] of gotas(item)) {
        c.moveTo(x + r, y);
        c.arc(x, y, r, 0, Math.PI * 2);
      }
      ctx.globalAlpha = 0.75;
      ctx.fill(c);
      break;
    }
    default: {
      const pts = tracar(item);
      if (item.f === "borracha") ctx.globalCompositeOperation = "destination-out";
      if (item.f === "aquarela") {
        // Três camadas, da mais larga à mais estreita: a tinta junta-se no meio.
        ctx.globalAlpha = 0.15;
        for (const fator of [1, 0.8, 0.55]) ctx.fill(contorno(pts, fator));
        break;
      }
      if (item.f === "lapis" || item.f === "giz") {
        const giz = item.f === "giz";
        const padrao = ctx.createPattern(grao(item.c, giz), "repeat");
        padrao?.setTransform(new DOMMatrix().scale(giz ? 0.9 : 0.5));
        if (padrao) ctx.fillStyle = padrao;
        ctx.globalAlpha = giz ? 0.95 : 0.9;
      }
      if (item.f === "marca_texto") ctx.globalAlpha = 0.38;
      ctx.fill(contorno(pts));
    }
  }
  ctx.restore();
}

export function pintarFolha(ctx: CanvasRenderingContext2D, folha: Folha, w: number, h: number) {
  ctx.save();
  ctx.fillStyle = "#FFFFFF";
  ctx.fillRect(0, 0, w, h);
  ctx.beginPath();
  ctx.rect(0, 0, w, h);
  ctx.clip();
  ctx.strokeStyle = "rgba(31, 58, 95, 0.16)";
  ctx.lineWidth = 0.8;
  ctx.beginPath();
  const linha = (x0: number, y0: number, x1: number, y1: number) => {
    ctx.moveTo(x0, y0);
    ctx.lineTo(x1, y1);
  };
  if (folha === "quadriculada") {
    for (let x = 20; x < w; x += 20) linha(x, 0, x, h);
    for (let y = 20; y < h; y += 20) linha(0, y, w, y);
  } else if (folha === "pautada") {
    for (let y = 72; y < h; y += 28) linha(0, y, w, y);
  } else if (folha === "isometrica") {
    const t = Math.tan(Math.PI / 6);
    for (let x = 20; x < w; x += 20) linha(x, 0, x, h);
    const passo = 40 * t;
    for (let y = -w * t; y < h + w * t; y += passo) {
      linha(0, y, w, y + w * t);
      linha(0, y, w, y - w * t);
    }
  }
  ctx.stroke();
  if (folha === "pautada") {
    ctx.strokeStyle = "rgba(181, 89, 76, 0.35)";
    ctx.beginPath();
    linha(44, 0, 44, h);
    ctx.stroke();
  }
  if (folha === "pontilhada") {
    ctx.fillStyle = "rgba(31, 58, 95, 0.32)";
    ctx.beginPath();
    for (let y = 20; y < h; y += 20) for (let x = 20; x < w; x += 20) ctx.rect(x - 0.8, y - 0.8, 1.6, 1.6);
    ctx.fill();
  }
  ctx.restore();
}

/** A foto inteira, no meio da folha. */
export function pintarFundo(ctx: CanvasRenderingContext2D, img: HTMLImageElement, w: number, h: number) {
  const z = Math.min(w / img.naturalWidth, h / img.naturalHeight);
  ctx.drawImage(img, (w - img.naturalWidth * z) / 2, (h - img.naturalHeight * z) / 2, img.naturalWidth * z, img.naturalHeight * z);
}
