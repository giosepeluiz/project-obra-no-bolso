import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { selecionarComTeclas } from "../data/selection";
import { ArquivoView } from "../components/ArchiveView";
import { Galeria } from "../components/Gallery";
import { limparCacheMidia } from "../photoCache";
import { tempoSegurar } from "../components/ui";

// Ir para a Lixeira pede para segurar o botão; nos testes o tempo é curto.
tempoSegurar.ms = 20;
async function segurar(botao: HTMLElement) {
  fireEvent.pointerDown(botao, { button: 0 });
  await act(() => new Promise((r) => setTimeout(r, 40)));
  fireEvent.pointerUp(botao);
}
import type { Obra } from "../types";

const agora = "2026-12-17T10:00:00.000Z";
const campo = (v: string) => ({ value: v, createdAt: agora, updatedAt: agora, updatedBy: "pc-1", version: 1, history: [] });

function obra(id: string, nome: string, data: string, fotos = 0): Obra {
  return {
    schema: 1, id, type: "job", status: "in_progress", origin: "pc", createdAt: agora, updatedAt: agora, updatedBy: "pc-1", version: 1,
    details: {
      name: campo(nome), fo: campo(""), quote: campo(""), client: campo(""), owner: campo(""), phone: campo(""), contact: campo(""),
      material: campo(""), thickness: campo(""), edges: campo(""), installation: campo(""), details: campo(""), visitDate: campo(data),
      technician: campo(""), address: campo(""),
    },
    location: {},
    photos: Array.from({ length: fotos }, (_, i) => ({
      id: `f${i}`, context: "job", file: `f${i}.jxl`, fileId: null, sha256: "a", md5: "b", bytes: 10, format: "jxl", capturedAt: agora, updatedAt: agora, device: "pc", uploadStatus: "preparado",
    })),
    accessVideos: [], appliances: [], notes: [], accessNoteIds: [], review: {}, building: null, attachments: [],
    completion: { pendingItemsAtCompletion: [] },
    archivedAt: agora,
  } as unknown as Obra;
}

describe("seleção como no Windows", () => {
  const ids = ["a", "b", "c", "d", "e"];
  it("Ctrl inverte o clicado; Shift marca o intervalo desde a âncora, nos dois sentidos", () => {
    let r = selecionarComTeclas(ids, [], null, "b", { ctrl: true, shift: false });
    expect(r).toEqual({ selecionadas: ["b"], ancora: "b" });
    r = selecionarComTeclas(ids, r.selecionadas, r.ancora, "d", { ctrl: false, shift: true });
    expect(r.selecionadas).toEqual(["b", "c", "d"]);
    // Shift de novo, para trás: o intervalo recomeça da mesma âncora.
    r = selecionarComTeclas(ids, r.selecionadas, r.ancora, "a", { ctrl: false, shift: true });
    expect(r.selecionadas).toEqual(["a", "b"]);
    // Ctrl + Shift soma ao que já estava.
    r = selecionarComTeclas(ids, ["e"], "b", "c", { ctrl: true, shift: true });
    expect(r.selecionadas.sort()).toEqual(["b", "c", "e"]);
    // Ctrl no já marcado desmarca.
    r = selecionarComTeclas(ids, ["a", "b"], "a", "b", { ctrl: true, shift: false });
    expect(r.selecionadas).toEqual(["a"]);
  });
  it("sem âncora (ou com ela fora da tela) o Shift parte do primeiro; id desconhecido não quebra", () => {
    expect(selecionarComTeclas(ids, [], "zzz", "c", { ctrl: false, shift: true })).toEqual({ selecionadas: ["a", "b", "c"], ancora: "a" });
    expect(selecionarComTeclas(ids, [], null, "b", { ctrl: false, shift: true }).selecionadas).toEqual(["a", "b"]);
    expect(selecionarComTeclas([], [], null, "x", { ctrl: false, shift: true }).selecionadas).toEqual(["x"]);
  });
});

describe("Arquivo do PC", () => {
  const obras = [obra("o1", "FO 1 – ANA", "2026-12-10"), obra("o2", "FO 2 – BRUNO", "2026-12-11"), obra("o3", "FO 3 – CARLA", "2026-12-12")];

  it("cada obra tem Desarquivar e o ícone da Lixeira, com confirmação", async () => {
    const user = userEvent.setup();
    const desarquivar = vi.fn(async () => {});
    const lixeira = vi.fn(async () => {});
    render(<ArquivoView obras={obras} idioma="pt-BR" diasNaLista={2} onDesarquivar={desarquivar} onLixeira={lixeira} />);
    const lixeiras = screen.getAllByRole("button", { name: "Mover obra para a Lixeira" });
    expect(lixeiras).toHaveLength(3);
    expect(lixeiras[0].textContent).toBe(""); // só o ícone
    await user.click(within(screen.getByText("FO 2 – BRUNO").closest("li")!).getByRole("button", { name: "Mover obra para a Lixeira" }));
    // Cancelar não faz nada.
    await user.click(screen.getByRole("button", { name: "Cancelar" }));
    expect(lixeira).not.toHaveBeenCalled();
    await user.click(within(screen.getByText("FO 2 – BRUNO").closest("li")!).getByRole("button", { name: "Mover obra para a Lixeira" }));
    await segurar(within(screen.getByRole("dialog")).getByRole("button", { name: /Confirmar/ }));
    await waitFor(() => expect(lixeira).toHaveBeenCalledWith(["o2"]));
    await user.click(within(screen.getByText("FO 1 – ANA").closest("li")!).getByRole("button", { name: "Desarquivar" }));
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: /Confirmar|Desarquivar/ }));
    await waitFor(() => expect(desarquivar).toHaveBeenCalledWith(["o1"]));
  });

  it("tem filtrar, agrupar, ordenar e selecionar; Ctrl e Shift marcam e as ações valem para as marcadas", async () => {
    const user = userEvent.setup();
    const desarquivar = vi.fn(async () => {});
    const lixeira = vi.fn(async () => {});
    render(<ArquivoView obras={obras} idioma="pt-BR" diasNaLista={2} onDesarquivar={desarquivar} onLixeira={lixeira} />);
    for (const nome of ["Filtrar obras", "Agrupar por", "Ordenar por", "Selecionar"]) {
      expect(screen.getByRole("button", { name: nome })).toBeInTheDocument();
    }
    // Sem agrupar e ordenando por nome decrescente, a ordem na tela muda.
    await user.click(screen.getByRole("button", { name: "Agrupar por" }));
    await user.click(screen.getByRole("menuitemradio", { name: "Sem agrupamento" }));
    await user.click(screen.getByRole("button", { name: "Ordenar por" }));
    await user.click(screen.getByRole("menuitemradio", { name: /Nome \(Z/ }));
    const nomes = () => screen.getAllByText(/^FO \d – /).map((e) => e.textContent);
    expect(nomes()).toEqual(["FO 3 – CARLA", "FO 2 – BRUNO", "FO 1 – ANA"]);

    const item = (n: string) => screen.getByText(n).closest("li")!;
    fireEvent.click(item("FO 3 – CARLA"), { ctrlKey: true });
    fireEvent.click(item("FO 1 – ANA"), { shiftKey: true });
    expect(screen.getAllByRole("listitem").filter((li) => li.getAttribute("aria-selected") === "true")).toHaveLength(3);
    fireEvent.click(item("FO 2 – BRUNO"), { ctrlKey: true });
    await user.click(screen.getByRole("button", { name: "Lixeira (2)" }));
    await segurar(within(screen.getByRole("dialog")).getByRole("button", { name: /Confirmar/ }));
    await waitFor(() => expect(lixeira).toHaveBeenCalledWith(expect.arrayContaining(["o1", "o3"])));
    expect((lixeira.mock.calls[0] as unknown as [string[]])[0]).toHaveLength(2);
  });
});

describe("Galeria do PC com Ctrl e Shift", () => {
  it("Ctrl marca sem abrir o visor e Shift marca o intervalo", async () => {
    limparCacheMidia();
    const o = obra("g1", "FO 9 – GALERIA", "2026-12-12", 5);
    render(<Galeria obra={o} fotos={o.photos} idioma="pt-BR" onLerFotoUrl={async () => ""} onExportarFotos={async () => {}} onMoverFotoLixeira={async () => {}} />);
    const fotos = screen.getAllByRole("button", { name: /FO 9 – GALERIA/ });
    fireEvent.click(fotos[1], { ctrlKey: true });
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(screen.getByText("1 selecionada(s)")).toBeInTheDocument();
    fireEvent.click(fotos[3], { shiftKey: true });
    expect(screen.getByText("3 selecionada(s)")).toBeInTheDocument();
    fireEvent.click(fotos[2], { ctrlKey: true });
    expect(screen.getByText("2 selecionada(s)")).toBeInTheDocument();
  });

  it("Shift parte de qualquer foto, não só da primeira: caixinha, visor e clique com Shift", () => {
    limparCacheMidia();
    const o = obra("g2", "FO 8 – MEIO", "2026-12-12", 7);
    render(<Galeria obra={o} fotos={o.photos} idioma="pt-BR" onLerFotoUrl={async () => ""} onExportarFotos={async () => {}} onMoverFotoLixeira={async () => {}} />);
    const fotos = () => screen.getAllByRole("button", { name: /FO 8 – MEIO/ });
    const caixas = () => screen.getAllByRole("checkbox");
    // Caixinha da 3ª e Shift na caixinha da 6ª: 3ª a 6ª.
    fireEvent.click(caixas()[2]);
    fireEvent.click(caixas()[5], { shiftKey: true });
    expect(screen.getByText("4 selecionada(s)")).toBeInTheDocument();
    fireEvent.keyDown(window, { key: "Escape" });
    // Caixinha da 5ª e Shift + clique na foto 2: 2ª a 5ª.
    fireEvent.click(caixas()[4]);
    fireEvent.click(fotos()[1], { shiftKey: true });
    expect(screen.getByText("4 selecionada(s)")).toBeInTheDocument();
    expect(caixas().map((c) => (c as HTMLInputElement).checked)).toEqual([false, true, true, true, true, false, false]);
  });
});
