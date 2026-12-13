import "@testing-library/jest-dom/vitest";

// Evita ruído de método não implementado em JSDOM ao renderizar canvas de desenho
Object.defineProperty(HTMLCanvasElement.prototype, "getContext", {
  value: () => ({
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
