import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { useState } from "react";
import { ConfiguracoesModal } from "../components/SettingsModal";
import type { BootstrapApp, ConfigSincronizada } from "../types";

function criarBootstrapTeste(comPlanilha: boolean): BootstrapApp {
  const agora = "2026-12-16T10:00:00.000Z";
  const cfg: ConfigSincronizada = {
    schema: 1,
    theme: { value: "claro", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    font: { value: "medio", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    language: { value: "pt-BR", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    folderLanguage: { value: "pt-PT", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    logo: { value: null, updatedAt: agora, updatedBy: "pc-1", version: 1 },
    logoCorner: { value: "superior_direito", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    jpegXl: { value: true, updatedAt: agora, updatedBy: "pc-1", version: 1 },
    mobileData: { value: true, updatedAt: agora, updatedBy: "pc-1", version: 1 },
    scheduleTechnician: { value: "Giosepe", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    technicians: {
      value: [
        { id: "t1", name: "Giosepe" },
        { id: "t2", name: "Aladino" },
      ],
      updatedAt: agora,
      updatedBy: "pc-1",
      version: 1,
    },
    spreadsheets: {
      value: comPlanilha
        ? [
            {
              spreadsheetId: "sheet-1234567890",
              name: "RECTIFICAÇÃO DE MEDIDAS 2027",
              owner: "conta_google",
              active: true,
              addedAt: agora,
            },
          ]
        : [],
      updatedAt: agora,
      updatedBy: "pc-1",
      version: 1,
    },
    rootName: { value: "OBRA NO BOLSO", updatedAt: agora, updatedBy: "pc-1", version: 1 },
    applianceCategories: { value: [], updatedAt: agora, updatedBy: "pc-1", version: 1 },
  };
  return {
    version: "0.10.0",
    beta: true,
    os: "windows",
    arch: "x86_64",
    isPortable: false,
    dataDir: "C:\\Dados",
    googleConnectedEmail: "giosepe.luiz8@gmail.com",
    googleConfigured: true,
    googleRootFolderId: "pasta-1",
    config: cfg,
    jobs: [],
    trashCount: 0,
    categoryUsage: {},
  };
}

describe("ConfiguracoesModal — Planilha vinculada e Técnico da agenda", () => {
  it("oculta o campo ID/URL quando há planilha, permite atualizar/excluir e usa dropdown+engrenagem de técnicos", async () => {
    const user = userEvent.setup();
    const syncSpy = vi.fn(async (config: ConfigSincronizada) => ({
      config,
      jobs: [],
      title: "RECTIFICAÇÃO DE MEDIDAS 2027",
      sheetsRead: 2,
      jobsFound: 3,
      jobsImported: 1,
    }));

    function Wrapper() {
      const [boot, setBoot] = useState(() => criarBootstrapTeste(true));
      return (
        <ConfiguracoesModal
          aberto={true}
          abaInicial="opcoes"
          bootstrap={boot}
          idioma="pt-BR"
          logotipoEmpresaUrl={null}
          lerBase={async () => ({ total: 0, updatedAt: null })}
          atualizarBase={async () => ({ total: 0, updatedAt: null })}
          usoDisco={async () => ({ media: 0, total: 0, freeDisk: 0, totalDisk: 0 })}
          onRemoverLogotipoEmpresa={() => {}}
          onFechar={() => {}}
          onSalvarConfig={async (cfg) => setBoot((prev) => ({ ...prev, config: cfg }))}
          onAdicionarPlanilha={async () => {}}
          onRemoverPlanilha={async (id) =>
            setBoot((prev) => ({
              ...prev,
              config: {
                ...prev.config,
                spreadsheets: {
                  ...prev.config.spreadsheets,
                  value: prev.config.spreadsheets.value.filter((p) => p.spreadsheetId !== id),
                },
              },
            }))
          }
          onSelecionarLogotipoEmpresa={async () => {}}
          onAbrirGerenciarCategorias={() => {}}
          onExportarDados={async () => {}}
          onImportarDados={async () => {}}
          onApagarDadosLocais={async () => {}}
          onAbrirLink={() => {}}
          onSincronizarPlanilhas={() => syncSpy(boot.config)}
        />
      );
    }

    render(<Wrapper />);

    // Dropdown de técnico ligado à lista de técnicos + botão de engrenagem ao lado.
    const selectTec = screen.getByLabelText(/técnico da agenda/i) as HTMLSelectElement;
    expect(selectTec.tagName).toBe("SELECT");
    expect(selectTec.value).toBe("Giosepe");
    expect(screen.getByRole("button", { name: /gerenciar técnicos/i })).toBeInTheDocument();

    // Abre o modal de gerenciar técnicos pela engrenagem.
    await user.click(screen.getByRole("button", { name: /gerenciar técnicos/i }));
    expect(screen.getByPlaceholderText(/nome do técnico/i)).toBeInTheDocument();
    await user.click(screen.getAllByRole("button", { name: /fechar/i }).pop()!);

    // Quando existe planilha vinculada: campo ID/URL NÃO aparece, apenas nome + atualizar + lixeira.
    expect(screen.queryByPlaceholderText(/id ou url da planilha/i)).not.toBeInTheDocument();
    expect(screen.getByText("RECTIFICAÇÃO DE MEDIDAS 2027")).toBeInTheDocument();
    const btnAtualizar = screen.getByRole("button", { name: /ler agenda da planilha/i });
    await user.click(btnAtualizar);
    await waitFor(() => expect(syncSpy).toHaveBeenCalledTimes(1));

    // Ao excluir pela lixeira, o campo ID/URL volta a aparecer.
    const btnExcluir = screen.getByRole("button", { name: /excluir/i });
    await user.click(btnExcluir);
    await waitFor(() => expect(screen.getByPlaceholderText(/id ou url da planilha/i)).toBeInTheDocument());
  });
  it("conta Google: mostra nome, e-mail e inicial, avisa quando é preciso reconectar e o botão refaz o login", async () => {
    const user = userEvent.setup();
    const conectar = vi.fn(async () => {});
    const boot = { ...criarBootstrapTeste(false), googleName: "Giosepe Luiz", googlePhoto: null, googleNeedsReconnect: true };
    render(
      <ConfiguracoesModal
        aberto={true}
        abaInicial="opcoes"
        bootstrap={boot}
        idioma="pt-BR"
        logotipoEmpresaUrl={null}
        lerBase={async () => ({ total: 0, updatedAt: null })}
        atualizarBase={async () => ({ total: 0, updatedAt: null })}
        usoDisco={async () => ({ media: 0, total: 0, freeDisk: 0, totalDisk: 0 })}
        onRemoverLogotipoEmpresa={() => {}}
        onFechar={() => {}}
        onSalvarConfig={async () => {}}
        onAdicionarPlanilha={async () => {}}
        onRemoverPlanilha={async () => {}}
        onSelecionarLogotipoEmpresa={async () => {}}
        onAbrirGerenciarCategorias={() => {}}
        onExportarDados={async () => {}}
        onImportarDados={async () => {}}
        onApagarDadosLocais={async () => {}}
        onAbrirLink={() => {}}
        onConectarGoogle={conectar}
        onSincronizarDrive={async () => {}}
      />
    );
    expect(screen.getByText("Giosepe Luiz")).toBeInTheDocument();
    expect(screen.getByText("giosepe.luiz8@gmail.com")).toBeInTheDocument();
    expect(screen.getByText("G")).toBeInTheDocument();
    expect(screen.getByText(/O Google pediu para entrar de novo/)).toBeInTheDocument();
    // Com o acesso caído, "Sincronizar agora" some até reconectar.
    expect(screen.queryByRole("button", { name: /sincronizar agora/i })).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Reconectar à conta Google" }));
    expect(conectar).toHaveBeenCalledTimes(1);
  });
});
