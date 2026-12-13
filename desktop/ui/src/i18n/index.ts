import ptBR from "@i18n/pt-BR.json";
import ptPT from "@i18n/pt-PT.json";
import enGB from "@i18n/en-GB.json";
import esES from "@i18n/es-ES.json";
import type { IdiomaApp } from "../tipos";

type Dicionario = Record<string, string>;

const DICIONARIOS: Record<IdiomaApp, Dicionario> = {
  "pt-BR": ptBR,
  "pt-PT": ptPT,
  "en-GB": enGB,
  "es-ES": esES,
};

export function resolverIdioma(valor: string): IdiomaApp {
  if (valor === "pt-PT" || valor === "en-GB" || valor === "es-ES" || valor === "pt-BR") {
    return valor;
  }
  return "pt-BR";
}

export function traduzir(
  idioma: IdiomaApp,
  chave: string,
  vars?: Record<string, string | number>
): string {
  const dict = DICIONARIOS[idioma] ?? DICIONARIOS["pt-BR"];
  let texto = dict[chave] ?? DICIONARIOS["pt-BR"][chave] ?? chave;

  if (vars) {
    // Suporte simples a formato ICU plural usado em armazenamento.enviando_n
    texto = texto.replace(
      /\{([a-zA-Z0-9_]+),\s*plural,\s*one\s*\{([^}]*)\}\s*other\s*\{([^}]*)\}\}/g,
      (_m, varNome, um, outros) => {
        const val = Number(vars[varNome] ?? 0);
        const escolhido = val === 1 ? um : outros;
        return escolhido.replace(/#/g, String(val));
      }
    );
    for (const [k, v] of Object.entries(vars)) {
      texto = texto.replaceAll(`{${k}}`, String(v));
    }
  }
  return texto;
}

export function formatarDataHora(iso: string | undefined | null, idioma: IdiomaApp): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return new Intl.DateTimeFormat(idioma, {
    dateStyle: "short",
    timeStyle: "short",
  }).format(d);
}
