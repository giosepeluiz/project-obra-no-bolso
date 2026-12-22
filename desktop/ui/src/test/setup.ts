import "@testing-library/jest-dom/vitest";

// Evita ruído de método não implementado em JSDOM ao renderizar canvas de desenho
Object.defineProperty(HTMLCanvasElement.prototype, "getContext", {
  value: () => ({
    ...Object.fromEntries(
      ["scale", "save", "restore", "rect", "clip", "fill", "clearRect", "setTransform", "arc", "closePath", "ellipse", "fillText", "translate", "rotate", "quadraticCurveTo", "setLineDash"].map((n) => [n, () => {}]),
    ),
    measureText: (s: string) => ({ width: s.length * 8 }),
    fillStyle: "#FFFFFF",
    strokeStyle: "#15191E",
    lineWidth: 1,
    lineCap: "round",
    lineJoin: "round",
    fillRect: () => {},
    beginPath: () => {},
    moveTo: () => {},
    lineTo: () => {},
    stroke: () => {},
    drawImage: () => {},
  }),
});

// O JSDOM não tem estes: chegam para exercitar o editor de desenho e a seleção por retângulo.
class Vazio {
  moveTo() {}
  lineTo() {}
  arc() {}
  closePath() {}
}
Object.assign(globalThis, {
  Path2D: Vazio,
  PointerEvent:
    globalThis.PointerEvent ??
    class extends MouseEvent {
      pointerId: number;
      pointerType: string;
      constructor(tipo: string, init: PointerEventInit = {}) {
        super(tipo, init);
        this.pointerId = init.pointerId ?? 1;
        this.pointerType = init.pointerType ?? "mouse";
      }
    },
});

// Um PNG de 1×1: o bastante para testar o que se guarda dentro dele.
Object.defineProperty(HTMLCanvasElement.prototype, "toDataURL", {
  value: () => "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
});
