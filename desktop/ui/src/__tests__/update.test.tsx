import { describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { ConfiguracoesModal } from "../components/SettingsModal";
import type { BootstrapApp, ConfigSincronizada } from "../types";

function campoCfg<T>(value: T) {
  return { value, updatedAt: "2026-12-16T00:00:00Z", updatedBy: "pc-1", version: 1 };
}

const configBase: ConfigSincronizada = {
  schema: 1,
  theme: campoCfg("claro"),
  font: campoCfg("medio"),
  language: campoCfg("pt-BR"),
  logo: campoCfg(null),
  logoCorner: campoCfg("topo_direito"),
  rootName: campoCfg("OBRA NO BOLSO"),
  spreadsheets: campoCfg([]),
  scheduleTechnician: campoCfg(""),
  technicians: campoCfg([]),
  checklistItems: campoCfg([]),
  applianceCategories: campoCfg([]),
  animations: campoCfg(true),
  folderLanguage: campoCfg("pt-BR"),
  jpegXl: campoCfg(true),
  mobileData: campoCfg(true),
};

const bootstrapBase: BootstrapApp = {
  version: "0.10.0",
  beta: true,
  os: "windows",
  arch: "x86_64",
  isPortable: true,
  dataDir: "C:/tmp",
  config: configBase,
  jobs: [],
  trashCount: 0,
  categoryUsage: {},
};

describe("Aba Atualizações no ConfiguracoesModal", () => {
  it("exibe versão instalada, verifica releases e habilita download quando há SHA-256", async () => {
    try {
      globalThis.localStorage?.setItem?.("obra_atualizacao_auto", "true");
    } catch {
      // Node sem --localstorage-file
    }
    const onVerificar = vi.fn().mockResolvedValue({
      currentVersion: "0.10.0",
      available: true,
      noRelease: false,
      newVersion: "0.11.0",
      notes: "Correção de rede móvel",
      assetName: "ObraNoBolso-0.11.0-Windows-Portable.zip",
      assetUrl: "https://github.com/giosepeluiz/project-obra-no-bolso/releases/download/v0.11.0/pkg.zip",
      expectedSha256: "a".repeat(64),
      checkedAt: "2026-12-16T12:00:00Z",
    });
    const onAplicar = vi.fn().mockResolvedValue({
      applied: true,
      filePath: "C:/tmp/updates/pkg.zip",
      computedSha256: "a".repeat(64),
      message: "Pacote verificado.",
    });

    render(
      <ConfiguracoesModal
        aberto
        abaInicial="atualizacoes"
        bootstrap={bootstrapBase}
        idioma="pt-BR"
        logotipoEmpresaUrl={null}
        onRemoverLogotipoEmpresa={vi.fn()}
        onFechar={vi.fn()}
        onSalvarConfig={vi.fn()}
        onAdicionarPlanilha={vi.fn()}
        onRemoverPlanilha={vi.fn()}
        onSelecionarLogotipoEmpresa={vi.fn()}
        onAbrirGerenciarCategorias={vi.fn()}
        onExportarDados={vi.fn()}
        onImportarDados={vi.fn()}
        onApagarDadosLocais={vi.fn()}
        onAbrirLink={vi.fn()}
        usoDisco={vi.fn().mockResolvedValue({ media: 0, total: 0, freeDisk: 1, totalDisk: 1 })}
        lerBase={vi.fn().mockResolvedValue({ total: 0, updatedAt: null })}
        atualizarBase={vi.fn().mockResolvedValue({ total: 0, updatedAt: null })}
        onVerificarAtualizacao={onVerificar}
        onAplicarAtualizacao={onAplicar}
      />
    );

    await waitFor(() => expect(screen.getByText(/0\.11\.0/)).toBeInTheDocument());
    expect(screen.getByText(/Correção de rede móvel/)).toBeInTheDocument();
    expect(screen.getByText("Verificar atualizações")).toBeInTheDocument();

    fireEvent.click(screen.getByText("Baixar e atualizar"));
    await waitFor(() => expect(onAplicar).toHaveBeenCalledTimes(1));
  });
});
