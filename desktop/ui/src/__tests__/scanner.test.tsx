import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ScannerModal } from "../components/ScannerModal";

const PNG_1X1_DATA_URL =
  "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+X2S0AAAAASUVORK5CYII=";

describe("ScannerModal", () => {
  const OriginalImage = globalThis.Image;

  beforeEach(() => {
    class MockImage {
      width = 100;
      height = 100;
      onload: (() => void) | null = null;
      onerror: (() => void) | null = null;
      set src(_v: string) {
        queueMicrotask(() => this.onload?.());
      }
    }
    vi.stubGlobal("Image", MockImage);

    vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockImplementation(() => {
      const data = new Uint8ClampedArray(100 * 100 * 4).fill(200);
      return {
        fillStyle: "#fff",
        strokeStyle: "#fff",
        lineWidth: 1,
        fillRect: vi.fn(),
        strokeRect: vi.fn(),
        save: vi.fn(),
        restore: vi.fn(),
        translate: vi.fn(),
        rotate: vi.fn(),
        drawImage: vi.fn(),
        beginPath: vi.fn(),
        moveTo: vi.fn(),
        lineTo: vi.fn(),
        stroke: vi.fn(),
        getImageData: vi.fn(() => ({ data, width: 100, height: 100 })),
        putImageData: vi.fn(),
      } as unknown as CanvasRenderingContext2D;
    });

    vi.spyOn(HTMLCanvasElement.prototype, "toDataURL").mockReturnValue(
      "data:image/jpeg;base64,QUJDRA==",
    );
  });

  afterEach(() => {
    vi.stubGlobal("Image", OriginalImage);
    vi.restoreAllMocks();
  });

  it("mantém a página digitalizada mesmo quando o componente pai re-renderiza com novas callbacks e permite salvar", async () => {
    const user = userEvent.setup();
    const salvarSpy = vi.fn(async () => {});
    const fecharSpy = vi.fn();

    const listar1 = vi.fn(async () => [{ id: "wia-1", name: "Scanner Teste" }]);
    const capturar1 = vi.fn(async () => ({
      dataUrl: PNG_1X1_DATA_URL,
      width: 100,
      height: 100,
      dpi: 300,
    }));

    const { rerender } = render(
      <ScannerModal
        aberto={true}
        idioma="pt-BR"
        vagasRestantes={3}
        onFechar={fecharSpy}
        onListarScanners={listar1}
        onCapturarScanner={capturar1}
        onSalvarPaginas={salvarSpy}
      />,
    );

    await waitFor(() => expect(listar1).toHaveBeenCalledTimes(1));

    const btnDigitalizar = screen.getByRole("button", { name: /digitalizar/i });
    await waitFor(() => expect(btnDigitalizar).not.toBeDisabled());
    await user.click(btnDigitalizar);

    await waitFor(() => expect(capturar1).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(screen.getByAltText("Página 1")).toBeInTheDocument());

    // Simula re-renderizações do componente pai (ex.: sincronia automática do Drive no App.tsx)
    // passando novas referências de função para todas as callbacks.
    const listar2 = vi.fn(async () => [{ id: "wia-1", name: "Scanner Teste" }]);
    rerender(
      <ScannerModal
        aberto={true}
        idioma="pt-BR"
        vagasRestantes={3}
        onFechar={fecharSpy}
        onListarScanners={listar2}
        onCapturarScanner={async () => ({
          dataUrl: PNG_1X1_DATA_URL,
          width: 100,
          height: 100,
          dpi: 300,
        })}
        onSalvarPaginas={salvarSpy}
      />,
    );

    // Não deve redetectar nem limpar a página já digitalizada.
    expect(listar2).not.toHaveBeenCalled();
    expect(screen.getByAltText("Página 1")).toBeInTheDocument();

    const btnSalvar = screen.getByRole("button", { name: /salvar/i });
    expect(btnSalvar).not.toBeDisabled();
    await user.click(btnSalvar);

    await waitFor(() => expect(salvarSpy).toHaveBeenCalledTimes(1));
    expect(salvarSpy).toHaveBeenCalledWith(["QUJDRA=="]);
    expect(fecharSpy).toHaveBeenCalledTimes(1);
  });
});
