#!/usr/bin/env python3
"""Valida paridade de chaves e placeholders nos 4 idiomas e gera JSONs (Desktop) + strings.xml (Android)."""

import json
import os
import re
import sys
import xml.sax.saxutils as xml_utils

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
IDIOMAS = {
    "pt-BR": "values-pt-rBR",
    "pt-PT": "values-pt-rPT",
    "en-GB": "values-en-rGB",
    "es-ES": "values-es-rES",
}


def extrair_placeholders(texto: str) -> set[str]:
    return set(re.findall(r"\{([a-zA-Z0-9_]+)(?:,[^}]*)?\}", texto))


def main() -> int:
    dados = {}
    for lang in IDIOMAS:
        caminho = os.path.join(ROOT, f"{lang}.json")
        with open(caminho, "r", encoding="utf-8") as f:
            dados[lang] = json.load(f)

    chaves_base = set(dados["pt-BR"].keys())
    for lang, mapa in dados.items():
        chaves = set(mapa.keys())
        faltando = sorted(chaves_base - chaves)
        sobrando = sorted(chaves - chaves_base)
        if faltando or sobrando:
            print(f"ERRO i18n em {lang}: faltando={faltando}, sobrando={sobrando}", file=sys.stderr)
            return 1
        for k in chaves_base:
            if not isinstance(mapa[k], str) or not mapa[k].strip():
                print(f"ERRO i18n em {lang}[{k}]: valor vazio", file=sys.stderr)
                return 1
            ph_base = extrair_placeholders(dados["pt-BR"][k])
            ph_lang = extrair_placeholders(mapa[k])
            if ph_base != ph_lang:
                print(
                    f"ERRO i18n placeholders em {lang}[{k}]: esperado={ph_base}, obtido={ph_lang}",
                    file=sys.stderr,
                )
                return 1

    # Confere revisão de vocabulário pt-PT (T-171)
    pt_pt_texto = " ".join(dados["pt-PT"].values()).lower()
    for termo in ("telemóvel", "ecrã", "ficheiro", "registe", "equipa"):
        if termo not in pt_pt_texto:
            print(f"ERRO i18n pt-PT: termo obrigatório ausente: {termo}", file=sys.stderr)
            return 1

    dist_desktop = os.path.join(ROOT, "dist", "desktop")
    dist_android = os.path.join(ROOT, "dist", "android")
    os.makedirs(dist_desktop, exist_ok=True)

    for lang, android_dir in IDIOMAS.items():
        with open(os.path.join(dist_desktop, f"{lang}.json"), "w", encoding="utf-8") as f:
            json.dump(dados[lang], f, ensure_ascii=False, indent=2)

        pasta_res = os.path.join(dist_android, android_dir)
        os.makedirs(pasta_res, exist_ok=True)
        linhas = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
        for k in sorted(chaves_base):
            chave_xml = k.replace(".", "_").replace("-", "_")
            val_esc = xml_utils.escape(dados[lang][k], {"'": "\\'"})
            linhas.append(f'    <string name="{chave_xml}" formatted="false">{val_esc}</string>')
        linhas.append("</resources>\n")
        with open(os.path.join(pasta_res, "strings.xml"), "w", encoding="utf-8") as f:
            f.write("\n".join(linhas))

    # Gera também values/ padrão apontando para pt-BR
    pasta_default = os.path.join(dist_android, "values")
    os.makedirs(pasta_default, exist_ok=True)
    with open(os.path.join(dist_android, "values-pt-rBR", "strings.xml"), "r", encoding="utf-8") as src:
        with open(os.path.join(pasta_default, "strings.xml"), "w", encoding="utf-8") as dst:
            dst.write(src.read())

    print(f"i18n OK: {len(chaves_base)} chaves validadas nos 4 idiomas.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
