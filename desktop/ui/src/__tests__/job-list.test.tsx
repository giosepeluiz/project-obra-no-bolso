import { describe, expect, it } from "vitest";
import { estadoDriveObra } from "../components/ui";
import { extrairDataVisitaIso, organizarObras } from "../data/jobList";
import type { Obra } from "../types";

function obraStub(id: string, nome: string, dataVisita: string, opts?: Partial<Obra>): Obra {
  const agora = "2026-12-16T08:00:00.000Z";
  const campo = (v: string) => ({
    value: v,
    createdAt: agora,
    updatedAt: agora,
    updatedBy: "pc-1",
    version: 1,
    history: [],
  });
  return {
    schema: 1,
    id,
    type: "job",
    status: "prepared",
    origin: opts?.spreadsheetOnly ? "planilha" : "pc",
    createdAt: agora,
    updatedAt: opts?.updatedAt ?? agora,
    updatedBy: "pc-1",
    version: 1,
    spreadsheetOnly: opts?.spreadsheetOnly ?? false,
    details: {
      name: campo(nome),
      fo: campo("100"),
      quote: campo(""),
      client: campo(nome),
      owner: campo(""),
      phone: campo(""),
      contact: campo(""),
      material: campo(""),
      thickness: campo(""),
      edges: campo(""),
      installation: campo(""),
      details: campo(""),
      visitDate: campo(dataVisita),
      technician: campo("Giosepe"),
      address: campo("Rua A"),
    },
    location: {},
    photos: [],
    accessVideos: [],
    appliances: [],
    notes: [],
    accessNoteIds: [],
    review: {},
    attachments: [],
    completion: { pendingItemsAtCompletion: [] },
    ...opts,
  };
}

const rotulos = {
  hoje: "Hoje",
  semData: "Sem data",
  anteriores: "Datas anteriores",
  planilha: "Apenas da planilha",
  preparada: "Preparada",
  emObra: "Em obra",
  concluida: "Concluída",
};

describe("listaObras — agrupamento, ordenação, filtro e selo planilha", () => {
  it("agrupa por padrão colocando Hoje em 1º, datas futuras crescentes, anteriores e sem data", () => {
    const obras = [
      obraStub("4", "Obra Sem Data", ""),
      obraStub("3", "Obra Futura Dia 20", "20-12-2026 - DOMINGO"),
      obraStub("2", "Obra Passada Dia 10", "2026-12-10"),
      obraStub("1", "Obra Hoje", "16-12-2026 - 4ª FEIRA", { spreadsheetOnly: true }),
      obraStub("5", "Obra Futura Dia 18", "18/12/2026"),
    ];

    expect(extrairDataVisitaIso("18-12-2026 - 6ª FEIRA")).toBe("2026-12-18");

    const grupos = organizarObras(obras, {
      busca: "",
      filtro: "todas",
      agrupamento: "data",
      ordem: "data_asc",
      hojeIso: "2026-12-16",
      idioma: "pt-BR",
      rotulos,
    });

    expect(grupos.map((g) => g.chave)).toEqual([
      "2026-12-16",
      "2026-12-18",
      "2026-12-20",
      "2026-12-10",
      "sem_data",
    ]);
    expect(grupos[0].titulo).toContain("Hoje");
    expect(estadoDriveObra(obras[3], true)).toBe("planilha");
  });

  it("filtra apenas da planilha e ordena por nome Z–A", () => {
    const obras = [
      obraStub("1", "Ana Silva", "2026-12-16", { spreadsheetOnly: true }),
      obraStub("2", "Bruno Costa", "2026-12-17", { spreadsheetOnly: true }),
      obraStub("3", "Carlos Lima", "2026-12-16", { spreadsheetOnly: false }),
    ];

    const grupos = organizarObras(obras, {
      busca: "",
      filtro: "planilha",
      agrupamento: "nenhum",
      ordem: "nome_desc",
      hojeIso: "2026-12-16",
      idioma: "pt-BR",
      rotulos,
    });

    expect(grupos).toHaveLength(1);
    expect(grupos[0].itens.map((o) => o.details.name.value)).toEqual(["Bruno Costa", "Ana Silva"]);
  });
});
