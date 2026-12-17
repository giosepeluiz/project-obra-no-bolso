import { afterEach, describe, expect, it, vi } from "vitest";
import { act, fireEvent, render, screen } from "@testing-library/react";
import { limparToasts, notificarSucesso, ToastContainer } from "../components/Toast";

describe("ToastContainer padrão", () => {
  afterEach(() => {
    limparToasts();
    vi.useRealTimers();
  });

  it("exibe mensagem amigável, contagem regressiva e fecha ao clicar no X ou zerar", () => {
    vi.useFakeTimers();
    render(<ToastContainer fecharLabel="Fechar" />);

    act(() => {
      notificarSucesso("Relatório em PDF salvo com sucesso em D:/Downloads/obra.pdf", 3000);
    });

    expect(screen.getByRole("status")).toHaveTextContent(
      "Relatório em PDF salvo com sucesso em D:/Downloads/obra.pdf",
    );
    expect(screen.getByText("3s")).toBeInTheDocument();
    expect(screen.getByTestId("toast-progresso")).toHaveStyle({ width: "100%" });

    act(() => {
      vi.advanceTimersByTime(1500);
    });
    expect(screen.getByText("2s")).toBeInTheDocument();
    expect(screen.getByTestId("toast-progresso")).toHaveStyle({ width: "50%" });

    fireEvent.click(screen.getByRole("button", { name: "Fechar" }));
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });

  it("desaparece automaticamente quando a contagem chega a zero", () => {
    vi.useFakeTimers();
    render(<ToastContainer fecharLabel="Fechar" />);

    act(() => {
      notificarSucesso("Obra criada com sucesso!", 1000);
    });
    expect(screen.getByRole("status")).toBeInTheDocument();

    act(() => {
      vi.advanceTimersByTime(1100);
    });
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });
});
