import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { Galeria } from "../components/Gallery";
import { Anexos } from "../components/Attachments";
import { CamadaProcessando, processando } from "../components/Processing";
import { limparCacheMidia } from "../photoCache";
import type { Anexo, Obra } from "../types";

const agora = "2026-12-22T10:00:00.000Z";
const campo = (v: string) => ({ value: v, createdAt: agora, updatedAt: agora, updatedBy: "pc-1", version: 1, history: [] });
const pdf = (id: string, nome: string, applianceId: string | null = null): Anexo => ({
  id, file: `${id}.pdf`, originalName: nome, fileId: null, sha256: "x", bytes: 2048, createdAt: agora, updatedAt: agora, applianceId,
});

function obra(fotos: number, anexos: Anexo[]): Obra {
  return {
    schema: 1, id: "o1", type: "job", status: "in_progress", origin: "pc", createdAt: agora, updatedAt: agora, updatedBy: "pc-1", version: 1,
    details: {
      name: campo("FO 7 – PDF"), fo: campo(""), quote: campo(""), client: campo(""), owner: campo(""), phone: campo(""), contact: campo(""),
      material: campo(""), thickness: campo(""), edges: campo(""), installation: campo(""), details: campo(""), visitDate: campo("2026-12-22"),
      technician: campo(""), address: campo(""),
    },
    location: {},
    photos: Array.from({ length: fotos }, (_, i) => ({
      id: `f${i}`, context: "job", file: `f${i}.jxl`, fileId: null, sha256: "a", md5: "b", bytes: 10, format: "jxl", capturedAt: agora, updatedAt: agora, device: "pc", uploadStatus: "preparado",
    })),
    accessVideos: [], appliances: [], notes: [], accessNoteIds: [], review: {}, building: null, attachments: anexos,
    completion: { pendingItemsAtCompletion: [] },
  } as unknown as Obra;
}

describe("PDF na galeria do PC", () => {
  it("aparece com o selo PDF, entra no visor e nas setas do teclado e tem menu próprio", async () => {
    limparCacheMidia();
    const anexos = [pdf("p1", "Projeto cozinha.pdf")];
    const o = obra(2, anexos);
    const abrir = vi.fn(async () => {});
    const exportar = vi.fn(async () => {});
    const lerPagina = vi.fn(async () => "data:image/png;base64,AAAA");
    render(
      <Galeria obra={o} fotos={o.photos} pdfs={anexos} idioma="pt-BR" onLerFotoUrl={async () => ""} onExportarFotos={exportar}
        onMoverFotoLixeira={async () => {}} onAbrirAnexo={abrir} onLerPaginaAnexo={lerPagina} onGirarFotos={async () => {}} />,
    );
    // Selo que diferencia o PDF das fotos.
    expect(screen.getByText("PDF")).toBeInTheDocument();
    const itens = screen.getAllByRole("button", { name: /FO 7 – PDF|Projeto cozinha/ });
    expect(itens).toHaveLength(3);
    // Abre a 2ª foto e anda com a seta até o PDF.
    fireEvent.click(itens[1]);
    fireEvent.keyDown(window, { key: "ArrowRight" });
    const visor = await screen.findByRole("dialog", { name: "Projeto cozinha.pdf" });
    await waitFor(() => expect(lerPagina).toHaveBeenCalledWith("o1", "p1", 1400));
    await user(within(visor).getByRole("button", { name: "Abrir PDF" }));
    expect(abrir).toHaveBeenCalledWith("p1");
    // No visor do PDF não há "Excluir" (o PDF não vai para a Lixeira pela galeria).
    expect(within(visor).queryByRole("button", { name: "Excluir" })).not.toBeInTheDocument();
    fireEvent.keyDown(window, { key: "ArrowLeft" });
    expect(await screen.findByRole("dialog", { name: /FO 7 – PDF/ })).toBeInTheDocument();
    fireEvent.keyDown(window, { key: "Escape" });

    // Botão direito no PDF: Abrir, Baixar e nada de girar.
    fireEvent.contextMenu(screen.getByRole("button", { name: "Projeto cozinha.pdf" }).closest("li")!);
    const menu = await screen.findByRole("menu");
    expect(within(menu).getByRole("menuitem", { name: /Abrir PDF/ })).toBeInTheDocument();
    expect(within(menu).queryByRole("menuitem", { name: /Girar/ })).not.toBeInTheDocument();
    fireEvent.click(within(menu).getByRole("menuitem", { name: /^Baixar$/ }));
    await waitFor(() => expect(exportar).toHaveBeenCalledWith(["pdf:p1"], false));
  });

  it("Shift marca fotos e PDF juntos; com só PDF marcado não aparece a Lixeira", () => {
    limparCacheMidia();
    const anexos = [pdf("p1", "A.pdf"), pdf("p2", "B.pdf")];
    const o = obra(2, anexos);
    render(<Galeria obra={o} fotos={o.photos} pdfs={anexos} idioma="pt-BR" onLerFotoUrl={async () => ""} onExportarFotos={async () => {}} onMoverFotoLixeira={async () => {}} />);
    const caixas = () => screen.getAllByRole("checkbox");
    fireEvent.click(caixas()[1]);
    fireEvent.click(caixas()[3], { shiftKey: true });
    expect(screen.getByText("3 selecionada(s)")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Excluir selecionadas" })).toBeInTheDocument();
    fireEvent.keyDown(window, { key: "Escape" });
    fireEvent.click(caixas()[2]);
    expect(screen.queryByRole("button", { name: "Excluir selecionadas" })).not.toBeInTheDocument();
  });

  it("cartão de PDF fora da galeria abre no clique e tem menu", async () => {
    const abrir = vi.fn();
    const baixar = vi.fn();
    render(<Anexos obraId="o1" anexos={[pdf("p9", "Planta.pdf")]} idioma="pt-BR" ler={async () => ""} onAbrir={abrir} onBaixar={baixar} />);
    fireEvent.click(screen.getByRole("button", { name: "Planta.pdf" }));
    expect(abrir).toHaveBeenCalledWith("p9");
    fireEvent.contextMenu(screen.getByRole("button", { name: "Planta.pdf" }).closest("li")!);
    fireEvent.click(within(await screen.findByRole("menu")).getByRole("menuitem", { name: /^Baixar$/ }));
    expect(baixar).toHaveBeenCalledWith("p9");
  });
});

describe("Tela de processando no download", () => {
  it("desfoca enquanto a tarefa roda e sai antes do aviso, mesmo com erro", async () => {
    render(<CamadaProcessando />);
    let terminar!: () => void;
    const tarefa = processando("Preparando o download…", () => new Promise<void>((r) => { terminar = r; }));
    expect(await screen.findByTestId("camada-processando")).toHaveTextContent("Preparando o download…");
    await act(async () => { terminar(); await tarefa; });
    expect(screen.queryByTestId("camada-processando")).not.toBeInTheDocument();
    // Erro de propósito: a camada também sai.
    await act(async () => { await processando("x", async () => { throw new Error("falhou"); }).catch(() => {}); });
    expect(screen.queryByTestId("camada-processando")).not.toBeInTheDocument();
  });
});

async function user(el: HTMLElement) {
  fireEvent.click(el);
}
