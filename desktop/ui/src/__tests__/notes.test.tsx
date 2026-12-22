// Nota desenhada, nota escrita, envio pelo WhatsApp e seleção por retângulo.
import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useRef, useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { deBase64, escreverDesenho, gotas, guardarNoPng, lerDesenho, lerDoPng, paraBase64, tracar, type Desenho } from "../data/drawing";
import { alternarLista, escreverRico, estilizar, formatar, lerRico, linhasDe, paraHtml, quebrar, semFormato, substituir } from "../data/richText";
import { DesenhoCanvas } from "../components/DrawingCanvas";
import { EditorNota } from "../components/RichText";
import { useLaco } from "../components/useLasso";
import { CampoEquipamento } from "../components/ApplianceField";
import { intervalo, palavraEm } from "../components/LabelReader";
import { passosDoEnvio } from "../data/jobSend";
import { EnviarObra } from "../components/SendJob";
import type { ItemCatalogo, LeituraFoto, Nota, Obra } from "../types";

const PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
const desenho: Desenho = { v: 1, w: 400, h: 300, folha: "pautada", itens: [{ f: "pincel", c: "#B5594C", e: 6, p: [10, 10, 0.5, 50, 40, 0.8, 90, 20, 0.2] }, { f: "texto", c: "#15191E", e: 4, p: [20, 60, 0.5], t: "Ação ≠ 45°" }] };

beforeEach(() => localStorage.clear());

describe("desenho dentro do PNG", () => {
  it("guarda e lê os traços sem estragar a imagem", () => {
    const png = guardarNoPng(deBase64(PNG), escreverDesenho(desenho));
    expect(lerDoPng(png)).toEqual(desenho);
    // Guardar de novo troca o desenho, não acumula.
    const outro = guardarNoPng(png, escreverDesenho({ ...desenho, itens: [] }));
    expect(lerDoPng(outro)?.itens).toEqual([]);
    expect(outro.length).toBeLessThan(png.length);
    // Tirando o bloco, a imagem é a original.
    expect(paraBase64(guardarNoPng(deBase64(PNG), "{}"))).toContain(PNG.slice(0, 20));
  });
  it("PNG antigo, cortado ou com lixo não derruba o app", () => {
    expect(lerDoPng(deBase64(PNG))).toBeNull();
    const png = guardarNoPng(deBase64(PNG), escreverDesenho(desenho));
    expect(lerDoPng(png.slice(0, 90))).toBeNull();
    expect(lerDesenho("{lixo")).toBeNull();
    expect(lerDesenho('{"v":2,"itens":[]}')).toBeNull();
    const d = lerDesenho('{"v":1,"w":1e99,"h":-5,"folha":"x","base":"<script>","itens":[{"f":"bomba","c":"red","e":9999,"p":[1,2,9,4]},{"p":"x"},null]}');
    expect(d).toEqual({ v: 1, w: 8000, h: 50, folha: "branca", itens: [{ f: "caneta", c: "#15191E", e: 200, p: [1, 2, 1] }] });
  });
  it("a pressão engrossa o traço e o spray sai sempre igual", () => {
    const larg = (p: number) => tracar({ f: "tinteiro", c: "#000000", e: 6, p: [0, 0, p, 40, 0, p, 80, 0, p] })[5].l;
    expect(larg(1)).toBeGreaterThan(larg(0.2) * 1.5);
    const s = { f: "spray" as const, c: "#000000", e: 6, p: [5, 5, 0.5, 60, 5, 0.5] };
    expect(gotas(s)).toEqual(gotas(s));
  });
});

const nota = { id: "n1", type: "drawing", text: "Planta", origin: "job", drawing: { png: "d.png", strokes: "", grid: false }, createdAt: "", updatedAt: "", updatedBy: "", version: 1, history: [] } as unknown as Nota;
const t = (k: string) => k;

describe("editor do desenho", () => {
  it("continua o desenho salvo, desfaz e guarda os traços antigos com os novos", async () => {
    const salvar = vi.fn(async () => {});
    const url = `data:image/png;base64,${paraBase64(guardarNoPng(deBase64(PNG), escreverDesenho(desenho)))}`;
    const { container } = render(<DesenhoCanvas obraId="o1" idioma="pt-BR" fotos={[]} notaInicial={nota} lerDesenho={async () => url} carregarFotoUrl={async () => ""} onSalvarDesenho={salvar} onFechar={() => {}} />);
    const guardar = screen.getByRole("button", { name: "Salvar" });
    await vi.waitFor(() => expect(guardar).toBeEnabled());
    const tela = container.querySelector("canvas")!;
    HTMLElement.prototype.setPointerCapture ??= () => {};
    act(() => {
      fireEvent.pointerDown(tela, { button: 0, clientX: 10, clientY: 10, pointerId: 1 });
      fireEvent.pointerMove(tela, { clientX: 60, clientY: 60, pointerId: 1 });
      fireEvent.pointerUp(tela, { pointerId: 1 });
    });
    const desfazer = screen.getByRole("button", { name: "Desfazer" });
    await vi.waitFor(() => expect(desfazer).toBeEnabled());
    fireEvent.click(desfazer);
    fireEvent.click(screen.getByRole("button", { name: "Refazer" }));
    fireEvent.click(guardar);
    fireEvent.click(screen.getByRole("button", { name: "Confirmar" }));
    const [conf] = screen.getAllByRole("button", { name: /Confirmar|Segure/ }).slice(-1);
    fireEvent.pointerDown(conf);
    await vi.waitFor(() => expect(salvar).toHaveBeenCalled(), { timeout: 4000 });
    const enviado = lerDoPng(deBase64((salvar.mock.calls as unknown as [{ pngBase64: string }][])[0][0].pngBase64))!;
    expect(enviado.itens).toHaveLength(3);
    expect(enviado.itens.slice(0, 2)).toEqual(desenho.itens);
    expect(enviado.folha).toBe("pautada");
  });
  it("sem o arquivo neste PC não abre em branco nem deixa salvar por cima", async () => {
    render(<DesenhoCanvas obraId="o1" idioma="pt-BR" fotos={[]} notaInicial={nota} lerDesenho={async () => Promise.reject(new Error("x"))} carregarFotoUrl={async () => ""} onSalvarDesenho={async () => {}} onFechar={() => {}} />);
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Salvar" })).toBeDisabled();
  });
});

describe("texto formatado", () => {
  it("vai e volta igual, e sem formatação deixa linha em branco depois do título", () => {
    const bruto = "⟦T⟧Medidas\nBancada ⟦n;c:#B5594C|torta⟧ aqui\n\n- um\n1. dois";
    expect(escreverRico(lerRico(bruto))).toBe(bruto);
    expect(semFormato(bruto)).toBe("Medidas\n\nBancada torta aqui\n\n- um\n1. dois");
    expect(semFormato("texto antigo | normal")).toBe("texto antigo | normal");
  });
  it("marca cortada, código inventado e HTML não passam", () => {
    expect(semFormato("a ⟦n|cort")).toBe("a cort");
    expect(escreverRico(lerRico("⟦x;n;c:red;c:#12|oi⟧"))).toBe("⟦n|oi⟧");
    expect(paraHtml('⟦n|<img src=x onerror="1">⟧')).not.toContain("<img");
  });
  it("Enter continua a lista, sai na linha vazia e fecha o título", () => {
    const enter = (s: string) => { const d = lerRico(s); return escreverRico(quebrar(d, d.t.length, d.t.length).doc); };
    expect(enter("- pia")).toBe("- pia\n- ");
    expect(enter("9. pia")).toBe("9. pia\n10. ");
    expect(enter("a) pia")).toBe("a) pia\nb) ");
    expect(enter("- pia\n- ")).toBe("- pia\n");
    expect(enter("⟦T⟧Nota")).toBe("⟦T⟧Nota\n");
  });
  it("formata, tira, lista e apaga sem baralhar linhas", () => {
    let d = lerRico("um\ndois\ntrês");
    d = formatar(d, 0, 6, "n", "");
    expect(escreverRico(d)).toBe("⟦n|um⟧\n⟦n|doi⟧s\ntrês");
    expect(escreverRico(formatar(d, 0, 6, "n", null))).toBe("um\ndois\ntrês");
    expect(escreverRico(alternarLista(lerRico("a\nb"), 0, 3, true).doc)).toBe("1. a\n2. b");
    expect(alternarLista(lerRico("1. a\n2. b"), 0, 9, true).doc.t).toBe("a\nb");
    d = estilizar(lerRico("x\ny\nz"), 2, 2, "S");
    expect(escreverRico(substituir(d, 0, 2, ""))).toBe("⟦S⟧y\nz".replace("⟦S⟧", ""));
    expect(linhasDe(lerRico(""))).toHaveLength(1);
  });
  it("o editor grava o que se digita e pergunta antes de descartar", async () => {
    const user = userEvent.setup();
    const salvar = vi.fn(async () => {});
    const fechar = vi.fn();
    render(<EditorNota chave="x" rotulo="Nota" rotuloSalvar="Guardar" t={t} onSalvar={salvar} onFechar={fechar} />);
    const campo = screen.getByRole("textbox");
    await user.click(campo);
    await user.type(campo, "Pedra frágil");
    await user.click(screen.getByRole("button", { name: "comum.fechar" }));
    expect(fechar).not.toHaveBeenCalled();
    await user.click(screen.getByRole("button", { name: "comum.continuar_editando" }));
    await user.click(screen.getByRole("button", { name: "Guardar" }));
    expect(salvar).toHaveBeenCalledWith("Pedra frágil", "note");
    expect(fechar).toHaveBeenCalled();
    expect(localStorage.length).toBe(0);
  });
});

describe("seleção por retângulo", () => {
  function Lista() {
    const raiz = useRef<HTMLDivElement>(null);
    const [m, setM] = useState<string[]>(["c"]);
    const laco = useLaco(raiz, m, setM);
    return <div ref={raiz} data-testid="raiz">{["a", "b", "c"].map((id) => <span key={id} data-laco={id}><button type="button">{id}</button></span>)}{laco}<output>{m.join()}</output></div>;
  }
  it("marca o que toca, soma com Ctrl e não começa em cima de um item", () => {
    vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockImplementation(function (this: HTMLElement) {
      const i = ["a", "b", "c"].indexOf(this.dataset.laco ?? "");
      return (i < 0 ? { left: 0, top: 0, right: 500, bottom: 500, width: 500, height: 500 } : { left: 10 + i * 100, top: 10, right: 90 + i * 100, bottom: 60, width: 80, height: 50 }) as DOMRect;
    });
    render(<Lista />);
    const raiz = screen.getByTestId("raiz");
    const arrastar = (alvo: Element, ctrlKey: boolean, ate: number) => {
      fireEvent.pointerDown(alvo, { button: 0, clientX: 5, clientY: 100, ctrlKey });
      fireEvent.pointerMove(window, { clientX: ate, clientY: 20 });
      fireEvent.pointerUp(window);
    };
    arrastar(raiz, true, 50);
    expect(screen.getByRole("status")).toHaveTextContent("c,a");
    arrastar(raiz, false, 150);
    expect(screen.getByRole("status")).toHaveTextContent("a,b");
    arrastar(screen.getByRole("button", { name: "c" }), false, 50);
    expect(screen.getByRole("status")).toHaveTextContent("a,b");
    expect(screen.queryByTestId("laco")).toBeNull();
    vi.restoreAllMocks();
  });
});

const palavra = (text: string, x: number, line = 0) => ({ text, line, x, y: 0.1 + line * 0.2, w: 0.1, h: 0.1 });

describe("etiqueta do equipamento", () => {
  const item = { brand: "Teka", model: "IZC 64", reference: "", category: "hobs" } as unknown as ItemCatalogo;
  const montar = (leitura: LeituraFoto) => {
    const f = { onNomeLido: vi.fn(), onReconhecido: vi.fn(), onFotos: vi.fn() };
    render(<CampoEquipamento idioma="pt-BR" nome="" onProcurar={() => {}} {...f} api={{ listar: async () => [], lerFoto: async () => leitura, escolherFotos: async () => [], anexarPdf: async () => 0 }} />);
    return f;
  };
  it("está na lista: preenche sem perguntar e guarda a foto", async () => {
    const f = montar({ path: "C:/e.jpg", image: "", words: [palavra("IZC", 0.1)], match: item });
    await userEvent.click(screen.getByRole("button", { name: "Enviar uma foto da etiqueta" }));
    expect(f.onReconhecido).toHaveBeenCalledWith(item);
    expect(f.onFotos).toHaveBeenCalledWith(["C:/e.jpg"]);
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(screen.getByRole("status")).toHaveTextContent("Teka IZC 64");
  });
  it("não está: escolhe-se o texto em cima da foto", async () => {
    const f = montar({ path: "C:/e.jpg", image: "data:,", words: [palavra("Modelo", 0.1), palavra("ABC", 0.3), palavra("123", 0.5)], match: null });
    await userEvent.click(screen.getByRole("button", { name: "Enviar uma foto da etiqueta" }));
    await userEvent.click(await screen.findByRole("button", { name: "123" }));
    await userEvent.click(screen.getByRole("button", { name: "ABC" }));
    await userEvent.click(screen.getByRole("button", { name: /Usar/ }));
    expect(f.onNomeLido).toHaveBeenCalledWith("ABC 123");
    expect(f.onReconhecido).not.toHaveBeenCalled();
  });
  it("arrastar pega as palavras do meio, na ordem de leitura", () => {
    expect(intervalo([5], 3, 1)).toEqual([1, 2, 3, 5]);
    const p = [palavra("a", 0.1), palavra("b", 0.5), palavra("c", 0.1, 1)];
    expect(palavraEm(p, 0.52, 0.15)).toBe(1);
    expect(palavraEm(p, 0.12, 0.36)).toBe(2);
    expect(palavraEm([], 0, 0)).toBe(-1);
  });
});

describe("enviar a obra pelo WhatsApp", () => {
  const v = (value: string) => ({ value });
  const obra = {
    id: "o", type: "single", items: {}, location: { expected: { link: "https://maps.google.com/?q=1,2" } },
    details: { name: v("Moradia"), fo: v("1005"), client: v("Ana"), owner: v("Rui"), address: v("Rua A, 1") },
    photos: [{ id: "1", context: "technical_drawing" }, { id: "2", context: "job" }, { id: "3", context: "job", deletedAt: "x" }],
    attachments: [{ id: "p", applianceId: "e1" }], accessVideos: [],
    appliances: [{ id: "e1", label: "", brand: "Teka", model: "IZC 64", cutoutSize: "56 x 49", photos: [] }, { id: "e2", label: "Pia", brand: "", model: "", cutoutSize: "", photos: [] }],
    notes: [],
  } as unknown as Obra;
  const rotulos = { item: "Item", corte: "corte", titulos: { desenho: "Desenho técnico", equipamentos: "Equipamentos", fotos: "Fotos da obra", acesso: "Acesso à obra" } };
  it("escreve cada mensagem como combinado", () => {
    const [d, e, f, a] = passosDoEnvio(obra, obra, [], "FO", rotulos);
    expect(d).toMatchObject({ arquivos: 1, texto: "FO 1005 – ANA / RUI" });
    expect(e).toMatchObject({ arquivos: 1, texto: "EQUIPAMENTOS:\nItem 1: Teka IZC 64 (corte 56 x 49 cm)\nItem 2: Pia" });
    expect(f).toMatchObject({ arquivos: 1, texto: "FOTOS DA OBRA" });
    expect(a).toMatchObject({ arquivos: 0, existe: true, texto: "ACESSO À OBRA:\nRua A, 1\nhttps://maps.google.com/?q=1,2" });
  });
  it("o que não existe fica apagado; abrir o WhatsApp conta como feito, falhar não", async () => {
    const vazia = { ...obra, location: {}, details: { ...obra.details, address: v("") }, appliances: [], attachments: [] } as unknown as Obra;
    const enviar = vi.fn().mockRejectedValueOnce("falhou").mockResolvedValue({ files: 1, missing: 0 });
    render(<EnviarObra obra={vazia} efetiva={vazia} apartamentos={[]} t={t} onEnviar={enviar} onFechar={() => {}} />);
    expect(screen.getAllByText("envio.nao_tem")).toHaveLength(2);
    const botao = () => screen.getByRole("button", { name: "envio.enviar: envio.desenho" });
    await userEvent.click(botao());
    expect(await screen.findByRole("alert")).toHaveTextContent("falhou");
    expect(screen.getByRole("img", { name: "0 / 2" })).toBeInTheDocument();
    await userEvent.click(botao());
    expect(await screen.findByRole("img", { name: "1 / 2" })).toBeInTheDocument();
    expect(enviar).toHaveBeenLastCalledWith("desenho", 0, "FO 1005 – ANA / RUI");
  });
});
