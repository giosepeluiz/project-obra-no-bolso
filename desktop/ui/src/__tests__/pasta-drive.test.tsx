// Botão da pasta da obra no Drive (coluna LINK da planilha): só para link https do Google Drive.
import { describe, expect, it } from "vitest";
import { linkPastaDrive } from "../components/JobDetail";

describe("linkPastaDrive", () => {
  it("aceita pasta do Google Drive em https", () => {
    expect(linkPastaDrive("https://drive.google.com/drive/folders/1AbC?usp=sharing")).toBe(true);
    expect(linkPastaDrive("https://docs.google.com/document/d/abc")).toBe(true);
  });

  it("esconde o botão para link estranho ou vazio (de propósito)", () => {
    for (const ruim of [
      undefined,
      null,
      "",
      "http://drive.google.com/drive/folders/x",
      "https://drive.google.com.exemplo.net/x",
      "https://exemplo.net/drive.google.com",
      "javascript:alert(1)",
      "file:///C:/Windows",
      "drive.google.com/drive/folders/x",
    ]) {
      expect(linkPastaDrive(ruim), String(ruim)).toBe(false);
    }
  });
});
