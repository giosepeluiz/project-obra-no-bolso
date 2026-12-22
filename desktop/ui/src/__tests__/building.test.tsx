// Prédio e apartamentos: herança, listas e as telas do PC.
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { useState } from "react";
import userEvent from "@testing-library/user-event";
import type { CampoVersionado, Equipamento, Obra } from "../types";
import {
  apartamentosDe, compararApartamentos, diferencas, donoDoArquivo, equipamentosDoApartamento, gerarNomes, lerOrdem, obraEfetiva, obrasDaGaleria, obrasSoltas, ordenarApartamentos, separarNomes,
} from "../data/building";
import { aplicarSugestao, corrigirNome, sugerirApartamentos } from "../data/apartmentSuggestions";
import { ITENS_FABRICA } from "../checklist";
import { traduzir } from "../i18n";
import { ApartamentosPainel, NovosApartamentosModal } from "../components/ApartmentsPanel";
import { DadosPainel } from "../components/DetailsPanel";
import { EquipamentosPainel } from "../components/AppliancesPanel";
import { Galeria } from "../components/Gallery";
import { ItensObraPainel } from "../components/JobItemsPanel";

const agora = "2026-12-22T10:00:00.000Z";
const c = (value: string): CampoVersionado<string> => ({ value, createdAt: agora, updatedAt: agora, updatedBy: "pc", version: 1, history: [] });
const t = (k: string, v?: Record<string, string | number>) => traduzir("pt-BR", k, v);

function obra(id: string, nome: string, extra: Partial<Obra> = {}): Obra {
  const d = Object.fromEntries(
    ["fo", "quote", "client", "owner", "phone", "contact", "material", "thickness", "edges", "installation", "details", "visitDate", "technician", "address"].map((k) => [k, c("")]),
  );
  return {
    schema: 1, id, type: "job", status: "prepared", createdAt: agora, updatedAt: agora, updatedBy: "pc", version: 1,
    details: { ...d, name: c(nome) }, location: {}, photos: [], accessVideos: [], appliances: [], notes: [], accessNoteIds: [],
    review: {}, building: null, attachments: [], completion: { pendingItemsAtCompletion: [] }, ...extra,
  } as unknown as Obra;
}
const equip = (id: string, category: string, label: string, model: string, extra: Partial<Equipamento> = {}) =>
  ({ id, category, label, brand: "MARCA", model, reference: "", cutoutSize: "", installationType: "", notes: "", photos: [], createdAt: agora, updatedAt: agora, updatedBy: "pc", version: 1, history: [], ...extra }) as unknown as Equipamento;

const resp = (has: boolean) => ({ has, side: null, level: null, notes: "" });
const CUBA = equip("cuba", "lava-loica", "Lava-loiça", "C1");
const PLACA = equip("placa", "placa", "Placa", "P1");
const base = obra("p", "PRÉDIO SOL", { type: "building", appliances: [CUBA, PLACA], items: { answers: { rodatampos: resp(true) } } } as Partial<Obra>);
const predio: Obra = { ...base, details: { ...base.details, material: c("Dekton") }, location: { captured: { lat: 1 } } as unknown as Obra["location"] };
const apto = (nome: string, extra: Partial<Obra> = {}) => obra(nome, nome, { buildingId: "p", ...extra });

describe("regras do prédio", () => {
  it("apartamento sem nada próprio é igual ao prédio, inclusive no que entra depois", () => {
    const a = apto("1A");
    expect(equipamentosDoApartamento(a, predio).map((e) => e.id)).toEqual(["cuba", "placa"]);
    const maior = { ...predio, appliances: [...predio.appliances, equip("t", "torneira", "Torneira", "T1")] };
    expect(equipamentosDoApartamento(a, maior)).toHaveLength(3);
    const ef = obraEfetiva(a, predio);
    expect(ef.details.material.value).toBe("Dekton");
    expect(ef.details.name.value).toBe("1A");
    expect(ef.location).toBe(predio.location);
    expect(a.details.material.value).toBe(""); // a herança não altera o apartamento
  });

  it("diferente, sem ele e só aqui valem apenas no apartamento", () => {
    const a = apto("1A", {
      hiddenAppliances: ["placa"],
      appliances: [equip("x", "lava-loica", "Lava-loiça", "C9", { replacesApplianceId: "cuba" }), equip("y", "torneira", "Torneira", "T9")],
      items: { answers: { rodatampos: resp(false) } },
    } as Partial<Obra>);
    expect(equipamentosDoApartamento(a, predio).map((e) => e.id)).toEqual(["x", "y"]);
    expect(obraEfetiva(a, predio).items?.answers.rodatampos.has).toBe(false);
    const txt = diferencas(a, predio, ITENS_FABRICA, t).join(" | ");
    expect(txt).toContain("Sem Placa");
    expect(txt).toContain("MARCA C9");
    expect(diferencas(apto("2A"), predio, ITENS_FABRICA, t)).toEqual([]);
    // Apagado o próprio, volta o do prédio.
    const semX = { ...a, appliances: a.appliances.map((e) => ({ ...e, deletedAt: agora })) };
    expect(equipamentosDoApartamento(semX, predio).map((e) => e.id)).toEqual(["cuba"]);
  });

  it("listas: apartamento fica dentro do prédio, órfão não some, ordem natural", () => {
    const orfao = obra("o", "3A", { buildingId: "sumiu" });
    const todas = [predio, apto("10A"), apto("2A"), apto("9A", { deletedAt: agora }), orfao];
    expect(obrasSoltas(todas).map((o) => o.id)).toEqual(["p", "o"]);
    expect(apartamentosDe(todas, "p").map((o) => o.id)).toEqual(["2A", "10A"]);
    expect(["2º DTO", "10º ESQ", "R/C DTO", "2º ESQ"].sort(compararApartamentos)).toEqual(["R/C DTO", "2º ESQ", "2º DTO", "10º ESQ"]);
  });

  it("ordem crescente, escrita de qualquer jeito e medida fora de ordem", () => {
    for (const certa of [
      ["CAVE 2", "-1 ESQ", "R/C ESQ", "rc dto", "1 ESQ", "1º FRT-ESQ", "1º Frente", "1º DTO", "Apto 2 Esquerdo", "2.º Dto", "3ESQ", "10 ESQ", "11º DTO"],
      ["1A", "1 B", "2º A", "2B", "10A", "10-B"],
      ["101", "102", "Apto 201", "1001"],
      ["1º ESQ", "BLOCO 2 1A", "BLOCO 10 1A", "BLOCO A 2º DTO", "Bl. A - 10 ESQ", "BLOCO B 1º ESQ", "BLOCO B-2 ESQ"],
      ["1º ESQ", "9º DTO", "LOJA 1", "LOJA 2", "LOJA 10", "PORTARIA"],
    ]) {
      expect([...certa].reverse().sort(compararApartamentos)).toEqual(certa);
      expect([...certa.filter((_, i) => i % 2), ...certa.filter((_, i) => i % 2 === 0)].sort(compararApartamentos)).toEqual(certa);
    }
  });

  it("outras ordens: decrescente, medição e por concluir; valor estranho volta à crescente", () => {
    const foto = (capturedAt: string, deletedAt: string | null = null) => ({ id: capturedAt, capturedAt, deletedAt }) as never;
    const l = [
      apto("1º ESQ", { photos: [foto("2026-12-22T15:00:00Z"), foto("2026-12-20T08:00:00Z", agora)] }),
      apto("1º DTO"),
      apto("2º ESQ", { photos: [foto("2026-12-22T11:00:00Z"), foto("2026-12-22T09:00:00Z")], status: "completed" }),
      apto("2º DTO", { photos: [foto("lixo")] }),
    ];
    const nomes = (o: string) => ordenarApartamentos([l[2], l[0], l[3], l[1]], lerOrdem(o)).map((a) => a.details.name.value);
    expect(nomes("asc")).toEqual(["1º ESQ", "1º DTO", "2º ESQ", "2º DTO"]);
    expect(nomes("desc")).toEqual(["2º DTO", "2º ESQ", "1º DTO", "1º ESQ"]);
    expect(nomes("measured")).toEqual(["2º ESQ", "1º ESQ", "1º DTO", "2º DTO"]);
    expect(nomes("pending")).toEqual(["1º ESQ", "1º DTO", "2º DTO", "2º ESQ"]);
    expect(nomes("<x>")).toEqual(nomes("asc"));
    // A data guardada vale mesmo sem as fotos.
    l[1].measuredAt = "2026-12-22T07:00:00Z";
    expect(nomes("measured")[0]).toBe("1º DTO");
  });

  it("corrige o nome escrito com erro e não mexe no que está certo", () => {
    const casos = [
      ["2º Esqerdo", "2º Esquerdo"],
      ["2 esquedro", "2º Esquerdo"],
      ["2º Isquerdo", "2º Esquerdo"],
      ["2o esquerda", "2º Esquerda"],
      ["2ºESQUERO", "2º ESQUERDO"],
      ["3 dereito", "3º Direito"],
      ["3° Direto", "3º Direito"],
      ["1 frete", "1º Frente"],
      ["1º frente-direto", "1º Frente-Direito"],
      ["2 esq.", "2º ESQ"],
      ["2oesq", "2º ESQ"],
      ["10 eqs", "10º ESQ"],
      ["rc dot", "R/C DTO"],
      ["r/c", "R/C"],
      ["cave esqurdo", "CAVE Esquerdo"],
      ["2a", "2A"],
      ["2° a", "2º A"],
      ["2-b", "2-B"],
      ["bolco a 1 esq", "Bloco A 1º ESQ"],
      ["BLCO 2 - 3 DTO", "BLOCO 2 - 3º DTO"],
      ["blocoa 2 esq", "Bloco A 2º ESQ"],
      ["bl. b 1º dto", "BL B 1º DTO"],
      ["2º andar esqerdo", "2º andar Esquerdo"],
    ];
    for (const [escrito, certo] of casos) {
      expect(corrigirNome(escrito)).toBe(certo);
      expect(corrigirNome(certo)).toBe(certo);
    }
    for (const n of ["2º Esquerdo", "2º ESQ", "R/C DTO", "CAVE", "101", "201", "LOJA 2", "Loja Direta", "2º João", "Portaria", "5º", "5", "Sala do Diretor", "BLOCO A", "1º FRT-ESQ", "Bruno 2", "...", "1001 A"]) expect(corrigirNome(n)).toBe(n);
  });

  it("nomes: separa o que foi escrito e recusa intervalos impossíveis", () => {
    expect(separarNomes(" 1º  ESQ, 1º DTO;\n\n2A ,")).toEqual(["1º ESQ", "1º DTO", "2A"]);
    expect(gerarNomes(0, 1, "esq dto")).toEqual(["R/C ESQ", "R/C DTO", "1º ESQ", "1º DTO"]);
    expect(gerarNomes(1, 2, "")).toEqual(["1º", "2º"]);
    expect(gerarNomes(5, 1, "A")).toEqual([]);
    expect(gerarNomes(1, 9999, "A")).toEqual([]);
    expect(gerarNomes(NaN, 2, "A")).toEqual([]);
  });
});

describe("telas do prédio", () => {
  it("cartões mostram progresso e diferenças e abrem o apartamento", async () => {
    const abrir = vi.fn();
    render(<ApartamentosPainel predio={predio} apartamentos={[apto("1A", { status: "completed" }), apto("2A", { hiddenAppliances: ["placa"] })]} itens={ITENS_FABRICA} idioma="pt-BR" onAbrir={abrir} />);
    expect(screen.getByText("1 de 2 concluídos")).toBeInTheDocument();
    expect(screen.getByText("Igual ao prédio")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: /2A.*Sem Placa/ }));
    expect(abrir).toHaveBeenCalledWith("2A");
  });

  it("adiciona vários de uma vez e, se o servidor recusar, mantém o texto e mostra o erro", async () => {
    const fechar = vi.fn();
    const adicionar = vi.fn().mockRejectedValueOnce("Já existe o apartamento 1º ESQ.").mockResolvedValueOnce(undefined);
    render(<NovosApartamentosModal idioma="pt-BR" existentes={[]} onAdicionar={adicionar} onFechar={fechar} />);
    expect(screen.getByRole("button", { name: /^Adicionar$/ })).toBeDisabled();
    fireEvent.change(screen.getByLabelText("Ao andar"), { target: { value: "2x" } });
    fireEvent.change(screen.getByLabelText(/^Lados/), { target: { value: "ESQ, DTO" } });
    await userEvent.click(screen.getByRole("button", { name: "Preencher" }));
    await userEvent.click(screen.getByRole("button", { name: "Adicionar (4)" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Já existe");
    expect(fechar).not.toHaveBeenCalled();
    expect(screen.getByLabelText("Nomes dos apartamentos")).toHaveValue("1º ESQ\n1º DTO\n2º ESQ\n2º DTO");
    await userEvent.click(screen.getByRole("button", { name: "Adicionar (4)" }));
    await waitFor(() => expect(fechar).toHaveBeenCalled());
  });

  it("equipamento do prédio: marcar como diferente, não tem e voltar ao do prédio", async () => {
    const a = apto("1A", { hiddenAppliances: ["placa"] });
    const marcar = vi.fn(async (_id: string, modo: string) => (modo === "different" ? { ...a, appliances: [equip("x", "lava-loica", "Lava-loiça", "C1", { replacesApplianceId: "cuba" })] } : a));
    const nada = vi.fn(async () => {});
    // Como na tela de verdade: quem abre o formulário é o componente de fora, pela categoria.
    const Tela = () => {
      const [nova, setNova] = useState<string | null>(null);
      return (
      <EquipamentosPainel
        obra={a} predio={predio} onMarcarNoApartamento={marcar} idioma="pt-BR" categorias={[]} usoCategorias={{}} nova={nova} onNova={setNova}
        onSalvarEquipamento={nada} onLerFotoUrl={async () => ""} onAdicionarNota={nada} onEditarNota={nada} onLerMiniaturaAnexo={async () => ""}
        catalogo={{ buscar: async () => [], listar: async () => [] } as never} onExcluirEquipamento={nada} onAbrirGerenciarCategorias={() => {}}
      />
      );
    };
    render(<Tela />);
    expect(screen.queryByRole("button", { name: "Excluir" })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Não tem neste apartamento" }));
    expect(marcar).toHaveBeenLastCalledWith("cuba", "none");
    await userEvent.click(screen.getByRole("button", { name: "Voltar ao do prédio: Placa" }));
    expect(marcar).toHaveBeenLastCalledWith("placa", "same");
    await userEvent.click(screen.getByRole("button", { name: "Diferente neste apartamento" }));
    expect(marcar).toHaveBeenLastCalledWith("cuba", "different");
    expect(await screen.findByRole("dialog")).toBeInTheDocument(); // já abre para editar
  });

  it("dados e checklist mostram o do prédio e marcam o que é diferente", async () => {
    const a0 = apto("1A");
    const a: Obra = { ...a0, details: { ...a0.details, thickness: c("3 cm") } };
    const { unmount } = render(<DadosPainel obra={a} predio={predio} idioma="pt-BR" tecnicos={{ lista: [], onMudar: async () => {} }} onAtualizarDados={async () => {}} />);
    expect(screen.getByText("Dekton")).toBeInTheDocument();
    expect(screen.getAllByText("Igual ao prédio")).toHaveLength(1);
    expect(screen.getByRole("button", { name: "Editar Nome do apartamento" })).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: /Voltar ao do prédio/ }));
    expect(screen.getByRole("dialog")).toBeInTheDocument(); // pede confirmação antes de trocar
    unmount();

    const responder = vi.fn(async () => {});
    const proprias = { rodatampos: resp(false) };
    render(
      <ItensObraPainel obra={obraEfetiva({ ...a, items: { answers: proprias } } as Obra, predio)} proprias={proprias} idioma="pt-BR" itens={ITENS_FABRICA} grupos={["bancada"]}
        onResponder={responder} onGerenciar={() => {}} onAdicionarTomada={() => {}} onAdicionarNota={async () => {}} onEditarNota={async () => {}} onExcluirNota={async () => {}} />,
    );
    expect(screen.getAllByText("Diferente do prédio")).toHaveLength(1);
    await userEvent.click(screen.getByRole("button", { name: /Voltar ao do prédio/ }));
    expect(responder).toHaveBeenCalledWith("rodatampos", expect.objectContaining({ notes: "" }));
    expect(within(document.body).queryByText("undefined")).toBeNull();
  });
});

describe("autocompletar apartamentos", () => {
  // A mesma tabela está no Android (ApartmentSuggestionsTest.kt).
  it.each<[string, string[], string[]]>([
    ["", [], ["1º ESQ", "1A", "101", "BLOCO A "]],
    ["2", [], ["2º ESQ", "2º DTO", "2º FRT", "2A", "2º"]],
    ["2 e", [], ["2º ESQ", "2E"]],
    ["2º", [], ["2º ESQ", "2º DTO", "2º FRT", "2º FRT-ESQ", "2º FRT-DTO"]],
    ["2ºf", [], ["2º FRT", "2º FRT-ESQ", "2º FRT-DTO"]],
    ["3 fd", [], ["3º FRT-DTO"]],
    ["3 frente d", [], ["3º FRT-DTO"]],
    ["rc d", [], ["R/C DTO", "R/C D"]],
    ["b", [], ["BLOCO A ", "BLOCO 1 "]],
    ["bloco 2", [], ["BLOCO 2 1º ESQ", "BLOCO 2 1A", "BLOCO 2 101"]],
    ["", ["1º ESQ"], ["1º DTO", "2º ESQ", "R/C ESQ"]],
    ["", ["1º ESQ", "1º DTO", "2º ESQ"], ["2º DTO", "3º ESQ", "3º DTO", "R/C ESQ", "R/C DTO"]],
    ["1º ESQ\n1º DTO\n2º ESQ, ", [], ["2º DTO", "3º ESQ", "3º DTO", "R/C ESQ", "R/C DTO"]],
    ["", ["2A", "2B", "3A"], ["3B", "4A", "4B", "1A", "1B"]],
    ["5", ["2A", "2B"], ["5A", "5B", "5C"]],
    ["8d", ["2A", "2B"], []],
    ["", ["BLOCO A 1º ESQ", "BLOCO A 1º DTO"], ["BLOCO A 1º FRT", "BLOCO A 2º ESQ", "BLOCO A 2º DTO", "BLOCO A R/C ESQ", "BLOCO A R/C DTO"]],
    ["bl", ["BLOCO A 1A"], ["BLOCO A ", "BLOCO B "]],
    ["bl", ["BLOCO 9 1A", "BLOCO 10 1A"], ["BLOCO 10 ", "BLOCO 9 ", "BLOCO 11 "]],
    ["bloco b", ["BLOCO A 1º ESQ", "BLOCO A 1º DTO"], ["BLOCO B 1º ESQ", "BLOCO B 1º DTO"]],
    ["3 d", ["BLOCO A - 1º ESQ"], ["BLOCO A - 3º DTO", "BLOCO A - 3D"]],
    ["2 d", ["Bloco A 1º Esquerdo"], ["Bloco A 2º Direito", "Bloco A 2D"]],
    ["", ["101", "102", "201"], ["202", "301", "302"]],
    ["30", ["101", "102"], ["301", "302", "303"]],
    ["dto", ["1º ESQ", "1º DTO"], ["2º DTO", "R/C DTO"]],
    ["LOJA", ["1º ESQ"], []],
    ["", ["LOJA"], ["1º ESQ", "1A", "101", "BLOCO A "]],
    ["999999999999999999999", [], []],
    ["(((*[", ["\\\\["], []],
    ["1º esq", ["1º ESQ"], []],
  ])("%j com %j", (texto, existentes, esperado) => {
    expect(sugerirApartamentos(texto, existentes)).toEqual(esperado);
  });

  it("tocar numa sugestão troca só o último nome e segue para o próximo", async () => {
    expect(aplicarSugestao("1A, 2", "2B")).toBe("1A, 2B\n");
    expect(aplicarSugestao("bl", "BLOCO A ")).toBe("BLOCO A ");
    const adicionar = vi.fn(async () => {});
    render(<NovosApartamentosModal idioma="pt-BR" existentes={["1º ESQ", "1º DTO"]} onAdicionar={adicionar} onFechar={() => {}} />);
    await userEvent.click(screen.getByRole("button", { name: "2º ESQ" }));
    await userEvent.click(screen.getByRole("button", { name: "2º DTO" }));
    await userEvent.type(screen.getByLabelText(t("predio.nomes_rotulo")), "3 fd");
    await userEvent.click(screen.getByRole("button", { name: "3º FRT-DTO" }));
    await userEvent.click(screen.getByRole("button", { name: /Adicionar \(3\)/ }));
    expect(adicionar).toHaveBeenCalledWith(["2º ESQ", "2º DTO", "3º FRT-DTO"]);
  });

  it("blocos numerados em ordem", () => {
    expect(["BLOCO 10 1A", "BLOCO 2 1A"].sort(compararApartamentos)[0]).toBe("BLOCO 2 1A");
  });
});

describe("galeria do prédio", () => {
  const foto = (id: string) => ({ id, context: "job", file: `${id}.jpg`, capturedAt: agora, updatedAt: agora, bytes: 1, format: "jpg", device: "", uploadStatus: "preparado" }) as unknown as Obra["photos"][number];
  const p = { ...predio, photos: [foto("fp")] };
  const a = apto("1A", { photos: [foto("fa")] });
  const b = apto("1B", { photos: [foto("fb1"), foto("fb2")] });

  it("todos, só do prédio ou um apartamento; escolha que sumiu volta a todos", () => {
    const ids = (e: string) => obrasDaGaleria(p, [a, b], e).map((o) => o.id);
    expect(ids("todos")).toEqual(["p", "1A", "1B"]);
    expect(ids("predio")).toEqual(["p"]);
    expect(ids("1B")).toEqual(["1B"]);
    expect(ids("apagado")).toEqual(["p", "1A", "1B"]);
    expect(obrasDaGaleria(a, [], "todos").map((o) => o.id)).toEqual(["1A"]);
    expect(donoDoArquivo([p, a, b], "fb2")).toBe("1B");
    expect(donoDoArquivo([p, a, b], "nada")).toBeUndefined();
  });

  it("em Todos, a miniatura diz de que apartamento é a foto", () => {
    render(
      <Galeria obra={p} fotos={[...p.photos, ...a.photos]} etiquetas={{ fa: "1A" }} idioma="pt-BR"
        onLerFotoUrl={async () => ""} onExportarFotos={async () => {}} onMoverFotoLixeira={async () => {}} />,
    );
    expect(screen.getAllByText("1A")).toHaveLength(1);
  });
});
