import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, it, vi } from "vitest";
import { EscolherPlanilha } from "../components/SheetPicker";
import { traduzir } from "../i18n";

const t = (k: string, v?: Record<string, string | number>) => traduzir("pt-BR", k, v);
const muitas = ["Medições 2027", "Compras", "Férias", "Clientes", "Preços", "Obras"].map((name, i) => ({ id: `p${i}`, name }));

it("explica a permissão só de leitura antes de pedir, e depois lista e filtra as planilhas", async () => {
  const user = userEvent.setup();
  const permitir = vi.fn(async () => ({ all: true, files: muitas }));
  const onEscolher = vi.fn();
  render(<EscolherPlanilha t={t} buscar={async () => ({ all: false, files: [] })} permitir={permitir} onJanelaGoogle={() => {}} onEscolher={onEscolher} onFechar={() => {}} />);
  expect(await screen.findByText(t("planilha.permitir_garantia"))).toBeInTheDocument();
  expect(permitir).not.toHaveBeenCalled();
  await user.click(screen.getByRole("button", { name: t("planilha.permitir_botao") }));
  await user.type(await screen.findByRole("searchbox"), "medicoes");
  expect(screen.queryByText("Compras")).toBeNull();
  await user.click(screen.getByText("Medições 2027"));
  expect(onEscolher).toHaveBeenCalledWith(muitas[0]);
});

it("com a permissão incompleta avisa e mantém a janela do Google como saída", async () => {
  const user = userEvent.setup();
  const janela = vi.fn();
  render(<EscolherPlanilha t={t} buscar={async () => ({ all: false, files: [] })} permitir={() => Promise.reject("Validação: planilhas_incompleta")} onJanelaGoogle={janela} onEscolher={() => {}} onFechar={() => {}} />);
  await user.click(await screen.findByRole("button", { name: t("planilha.permitir_botao") }));
  expect(await screen.findByRole("alert")).toHaveTextContent(t("planilha.permitir_incompleta"));
  await user.click(screen.getByRole("button", { name: t("planilha.procurar_outra") }));
  expect(janela).toHaveBeenCalled();
});
