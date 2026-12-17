import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { Galeria } from "../components/Gallery";
import { EquipamentosPainel } from "../components/AppliancesPanel";
import { NotasPainel } from "../components/NotesPanel";
import { limparCacheMidia } from "../photoCache";
import type { CategoriaEquipamento, Obra } from "../types";

const agora = "2026-12-17T10:00:00.000Z";
const campo = (v: string) => ({ value: v, createdAt: agora, updatedAt: agora, updatedBy: "pc-1", version: 1, history: [] });

function obraExemplo(): Obra {
  return {
    schema: 1,
    id: "obra-cache-1",
    type: "job",
    status: "in_progress",
    origin: "pc",
    createdAt: agora,
    updatedAt: agora,
    updatedBy: "pc-1",
    version: 1,
    details: {
      name: campo("FO 1736 - FRAGMENTO RUSTICO"),
      fo: campo("1736"),
      quote: campo("26C/1"),
      client: campo("FRAGMENTO RUSTICO"),
      owner: campo(""),
      phone: campo(""),
      contact: campo(""),
      material: campo("Dekton"),
      thickness: campo("2"),
      edges: campo(""),
      installation: campo(""),
      details: campo(""),
      visitDate: campo("2026-12-17"),
      technician: campo("Giosepe"),
      address: campo(""),
    },
    location: {},
    photos: [
      { id: "f-obra", context: "job", file: "f1.jxl", fileId: "drv-f1", sha256: "a", md5: "b", bytes: 1000, format: "jxl", capturedAt: agora, updatedAt: agora, device: "pc", uploadStatus: "confirmado" },
      { id: "f-acesso", context: "access", file: "f2.jxl", fileId: null, sha256: "c", md5: "d", bytes: 1000, format: "jxl", capturedAt: agora, updatedAt: agora, device: "pc", uploadStatus: "preparado" },
      { id: "f-eq", context: "appliance", file: "f3.jxl", fileId: "drv-f3", sha256: "e", md5: "f", bytes: 1000, format: "jxl", capturedAt: agora, updatedAt: agora, device: "pc", uploadStatus: "confirmado" },
    ],
    accessVideos: [
      { id: "v-1", file: "acesso.mp4", fileId: "drv-v1", sha256: "v", md5: "m", bytes: 50000, durationMs: 4000, compressed: true, audioMuted: true, createdAt: agora, updatedAt: agora, device: "android", uploadStatus: "confirmado" },
    ],
    appliances: [
      { id: "eq-ll", category: "lava-loica", label: "Lava-loiça", brand: "Franke", model: "Maris", reference: "", installation: "INFERIOR", origin: "client", cutoutSize: "50x40", notes: "", photos: ["f-eq"], createdAt: agora, updatedAt: agora, updatedBy: "pc", version: 1, history: [] },
    ],
    notes: [
      { id: "n1", type: "note", origin: "job", text: "Primeira nota", order: 0, createdAt: agora, updatedAt: agora, updatedBy: "pc", version: 1, history: [] },
      { id: "n2", type: "note", origin: "job", text: "Segunda nota", order: 1, createdAt: "2026-12-17T11:00:00.000Z", updatedAt: "2026-12-17T11:00:00.000Z", updatedBy: "pc", version: 1, history: [] },
    ],
    accessNoteIds: [],
    review: {},
    building: null,
    attachments: [],
    completion: { pendingItemsAtCompletion: [] },
  };
}

const cats: CategoriaEquipamento[] = [
  { id: "lava-loica", label: "Lava-loiça", group: "Cozinha", factoryDefault: true, order: 1, createdAt: agora, updatedAt: agora, updatedBy: "pc", version: 1 },
];

describe("Galeria v0.14: cache, filtros, vídeos e menu de contexto", () => {
  it("mantém apenas as imagens abertas unitariamente em cache sem estocar todas as miniaturas", async () => {
    limparCacheMidia();
    const user = userEvent.setup();
    const obra = obraExemplo();
    const lerFoto = vi.fn(async (_o: string, f: string, mini: boolean) =>
      `data:image/jpeg;base64,${mini ? "t-" : "full-"}${f}`
    );
    render(
      <Galeria
        obra={obra}
        fotos={obra.photos}
        videos={obra.accessVideos}
        categorias={cats}
        mostrarFiltros
        idioma="pt-BR"
        onLerFotoUrl={lerFoto}
        onExportarFotos={async () => {}}
        onMoverFotoLixeira={async () => {}}
      />
    );
    await waitFor(() => expect(lerFoto).toHaveBeenCalledTimes(3));
    expect(lerFoto).toHaveBeenNthCalledWith(1, "obra-cache-1", expect.any(String), true);
    const botoesFoto = screen.getAllByRole("button", { name: /FO 1736 - FRAGMENTO RUSTICO/i });
    expect(botoesFoto.length).toBeGreaterThanOrEqual(3);

    // Abre a primeira foto unitariamente em tamanho cheio (chama lerFoto(..., false)).
    await user.click(botoesFoto[0]);
    await waitFor(() => expect(lerFoto).toHaveBeenCalledTimes(4));
    expect(lerFoto.mock.calls[3]?.[2]).toBe(false);

    // Fecha e reabre a mesma foto: vem do cache sem nova chamada ao backend.
    await user.keyboard("{Escape}");
    await user.click(botoesFoto[0]);
    expect(lerFoto).toHaveBeenCalledTimes(4);
  });

  it("filtra por Obra, Acesso, Vídeos e equipamento adicionado e exibe menu de contexto", async () => {
    limparCacheMidia();
    const user = userEvent.setup();
    const obra = obraExemplo();
    const copiarAddr = vi.fn();
    render(
      <Galeria
        obra={obra}
        fotos={obra.photos}
        videos={obra.accessVideos}
        categorias={cats}
        mostrarFiltros
        idioma="pt-BR"
        onLerFotoUrl={async () => "data:image/png;base64,AA=="}
        onLerVideoUrl={async () => "data:video/mp4;base64,AA=="}
        onExportarFotos={async () => {}}
        onMoverFotoLixeira={async () => {}}
        onCopiarEnderecoDrive={copiarAddr}
        onCopiarArquivo={async () => {}}
        onCompartilharArquivo={async () => {}}
        onImprimirFoto={async () => {}}
      />
    );

    const select = screen.getByLabelText("Todas");
    expect(select).toHaveValue("todas");
    await user.selectOptions(select, "eq:lava-loica");
    expect(screen.queryByText("acesso.mp4")).not.toBeInTheDocument();

    await user.selectOptions(select, "todas");
    expect(screen.getByText("acesso.mp4")).toBeInTheDocument();

    const thumbBtn = screen.getAllByRole("button", { name: /FO 1736 - FRAGMENTO RUSTICO/i })[0];
    fireEvent.contextMenu(thumbBtn);
    await user.click(screen.getByRole("menuitem", { name: "Copiar endereço" }));
    expect(copiarAddr).toHaveBeenCalled();
  });

  it("permite editar o campo Equipamento, expandir Adicionar informações e reordenar notas", async () => {
    const user = userEvent.setup();
    const obra = obraExemplo();
    const reordenar = vi.fn(async () => {});
    render(
      <EquipamentosPainel
        obra={obra}
        idioma="pt-BR"
        categorias={cats}
        usoCategorias={{ "lava-loica": 1 }}
        nova="lava-loica"
        onNova={() => {}}
        onSalvarEquipamento={async () => {}}
        onLerMiniaturaAnexo={async () => ""}
        catalogo={{ listar: async () => [], lerFoto: async () => null, escolherFotos: async () => [], anexarPdf: async () => 0 }}
        onExcluirEquipamento={async () => {}}
        onAbrirGerenciarCategorias={() => {}}
      />
    );

    const campoEq = screen.getByLabelText("Equipamento");
    expect(campoEq).not.toBeDisabled();
    await user.type(campoEq, "Cuba Inox");
    expect(campoEq).toHaveValue("Cuba Inox");

    const toggle = screen.getByRole("button", { name: "Adicionar informações" });
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    await user.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    expect(screen.getByLabelText("Marca")).toBeInTheDocument();

    render(
      <NotasPainel
        topo={null}
        obra={obra}
        idioma="pt-BR"
        onLerFotoUrl={async () => ""}
        onExportarFotos={async () => {}}
        onMoverFotoLixeira={async () => {}}
        onAdicionarNota={async () => {}}
        onEditarNota={async () => {}}
        onExcluirNota={async () => {}}
        onReordenarNotas={reordenar}
        onLerGravacao={async () => ""}
        onDesenhar={() => {}}
        onGravar={() => {}}
        onFoto={() => {}}
      />
    );
    const items = screen.getAllByText(/^(Primeira|Segunda) nota$/i).map((el) => el.closest("li")!);
    fireEvent.dragStart(items[1], { dataTransfer: { effectAllowed: "move" } });
    fireEvent.dragOver(items[0]);
    fireEvent.drop(items[0]);
    expect(reordenar).toHaveBeenCalledWith(["n2", "n1"]);
  });
});
