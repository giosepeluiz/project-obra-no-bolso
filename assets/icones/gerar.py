"""Gera os ícones dos dois apps a partir de `icones.json` (fonte única). Uso: python assets/icones/gerar.py

Cada ícone é uma lista de caminhos SVG numa grade de 24x24: traço de 1.6 com pontas redondas;
o caminho que começa por "#" é área cheia (even-odd).
"""
import json
import re
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[2]
KOTLIN = RAIZ / "android/app/src/main/java/de/arqueirover/obranobolso/ui/common/Icones.kt"
TSX = RAIZ / "desktop/ui/src/icons.tsx"
AVISO = "Gerado por assets/icones/gerar.py a partir de icones.json: não editar à mão."


def pascal(chave: str) -> str:
    return "".join(p[:1].upper() + p[1:] for p in chave.split("_"))


def enxugar(caminho: str) -> str:
    """Tira os zeros que sobram: "1.500" vira "1.5"."""
    return re.sub(r"(\.\d*?)0+(?=\D|$)", lambda m: m.group(1).rstrip("."), caminho)


def textos(tracos) -> str:
    return ", ".join(f'"{enxugar(t)}"' for t in ([tracos] if isinstance(tracos, str) else tracos))


def main() -> None:
    dados = json.loads((Path(__file__).parent / "icones.json").read_text(encoding="utf-8"))
    icones, mapas = dados["icones"], dados["mapas"]

    kt = [f"// {AVISO}", "package de.arqueirover.obranobolso.ui.common", "",
          "import androidx.compose.ui.graphics.Color", "import androidx.compose.ui.graphics.PathFillType",
          "import androidx.compose.ui.graphics.SolidColor", "import androidx.compose.ui.graphics.StrokeCap",
          "import androidx.compose.ui.graphics.StrokeJoin", "import androidx.compose.ui.graphics.vector.ImageVector",
          "import androidx.compose.ui.graphics.vector.addPathNodes", "import androidx.compose.ui.unit.dp", "",
          "/** Ícones próprios do app; cada um só é montado quando aparece pela primeira vez. */", "object Icones {"]
    kt += [f"    val {pascal(k)} by icone({textos(v)})" for k, v in icones.items()]
    for nome, (doc, mapa) in mapas.items():
        kt += ["", f"    /** {doc} */", f"    fun de{pascal(nome)}(id: String): ImageVector? = when (id) {{"]
        kt += [f'        "{i}" -> {pascal(k)}' for i, k in mapa.items()] + ["        else -> null", "    }"]
    kt += ["}", "", "private fun icone(vararg tracos: String): Lazy<ImageVector> = lazy {",
           "    val b = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)",
           "    val cor = SolidColor(Color.Black)", "    for (t in tracos) {", "        if (t.startsWith(\"#\")) {",
           "            b.addPath(addPathNodes(t.drop(1)), PathFillType.EvenOdd, fill = cor)", "        } else {", "            b.addPath(",
           "                addPathNodes(t), stroke = cor, strokeLineWidth = 1.6f,",
           "                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,", "            )", "        }", "    }",
           "    b.build()", "}", ""]
    KOTLIN.write_text("\n".join(kt), encoding="utf-8", newline="\n")

    ts = [f"// {AVISO}", 'import type { ReactElement, SVGProps } from "react";', "",
          "export type Icone = (props: SVGProps<SVGSVGElement>) => ReactElement;", "",
          "function icone(...tracos: string[]): Icone {", "  return function IconeObra({ children, ...props }) {", "    return (", "      <svg",
          "        xmlns=\"http://www.w3.org/2000/svg\" width={24} height={24} viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\"",
          "        strokeWidth={1.75} strokeLinecap=\"round\" strokeLinejoin=\"round\"",
          "        aria-hidden={children || props[\"aria-label\"] ? undefined : \"true\"} {...props}", "      >", "        {children}",
          "        {tracos.map((t) =>", "          t.startsWith(\"#\") ? (",
          "            <path key={t} d={t.slice(1)} fill=\"currentColor\" stroke=\"none\" fillRule=\"evenodd\" />", "          ) : (",
          "            <path key={t} d={t} />", "          ),", "        )}", "      </svg>", "    );", "  };", "}", ""]
    ts += [f"export const Ico{pascal(k)} = icone({textos(v)});" for k, v in icones.items()]
    for nome, (doc, mapa) in mapas.items():
        ts += ["", f"/** {doc} */", f"export const ICONES_{nome.upper()}: Record<string, Icone> = {{"]
        ts += [f'  "{i}": Ico{pascal(k)},' for i, k in mapa.items()] + ["};"]
    TSX.write_text("\n".join(ts) + "\n", encoding="utf-8", newline="\n")
    print(len(icones), "ícones")


if __name__ == "__main__":
    main()
