// Gerado por assets/icones/gerar.py a partir de icones.json: não editar à mão.
import type { ReactElement, SVGProps } from "react";

export type Icone = (props: SVGProps<SVGSVGElement>) => ReactElement;

function icone(...tracos: string[]): Icone {
  return function IconeObra({ children, ...props }) {
    return (
      <svg
        xmlns="http://www.w3.org/2000/svg" width={24} height={24} viewBox="0 0 24 24" fill="none" stroke="currentColor"
        strokeWidth={1.75} strokeLinecap="round" strokeLinejoin="round"
        aria-hidden={children || props["aria-label"] ? undefined : "true"} {...props}
      >
        {children}
        {tracos.map((t) =>
          t.startsWith("#") ? (
            <path key={t} d={t.slice(1)} fill="currentColor" stroke="none" fillRule="evenodd" />
          ) : (
            <path key={t} d={t} />
          ),
        )}
      </svg>
    );
  };
}

export const IcoRt = icone("#M6 3.5h12a4 4 0 0 1 4 4v9a4 4 0 0 1 -4 4h-12a4 4 0 0 1 -4 -4v-9a4 4 0 0 1 4 -4ZM4.9 16.8V7.2H8.9a3 3 0 0 1 1.5 5.6L12.1 16.8H9.8L8.3 13.2H7V16.8ZM7 9.1V11.4H8.7a1.15 1.15 0 0 0 0-2.3ZM12.3 7.2H19.3V9.1H16.85V16.8H14.75V9.1H12.3Z");
export const IcoP = icone("#M7 3h10a4 4 0 0 1 4 4v10a4 4 0 0 1 -4 4h-10a4 4 0 0 1 -4 -4v-10a4 4 0 0 1 4 -4ZM8.6 17.5V6.5H12.8a3.6 3.6 0 0 1 0 7.2H10.9V17.5ZM10.9 8.6V11.6H12.6a1.5 1.5 0 0 0 0-3Z");
export const IcoRasgos = icone("M4.5 5.5h4a2.5 2.5 0 0 1 2.5 2.5v8a2.5 2.5 0 0 1 -2.5 2.5h-4a2.5 2.5 0 0 1 -2.5 -2.5v-8a2.5 2.5 0 0 1 2.5 -2.5Z", "M5.2 12a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0Z", "M14 7.5l8-1M14 10.5l8-.4M14 13.5l8 .4M14 16.5l8 1");
export const IcoRebaixo = icone("M2 8.5h5v3.5h10V8.5h5V18H2Z", "M12 2.5v6M9.8 6.5 12 8.7l2.2-2.2");
export const IcoDoseador = icone("M2.5 13h19", "M12 13V6", "M7 8V6.5A1.5 1.5 0 0 1 8.5 5H15", "M10 5V3h4v2", "M8.5 13v6.5a1.5 1.5 0 0 0 1.5 1.5h4a1.5 1.5 0 0 0 1.5-1.5V13");
export const IcoTriturador = icone("M3 3.5v2A2.5 2.5 0 0 0 5.5 8H9M21 3.5v2A2.5 2.5 0 0 1 18.5 8H15", "M9 8v2.5M15 8v2.5", "M8.5 10.5h7a2 2 0 0 1 2 2v6.5a2 2 0 0 1 -2 2h-7a2 2 0 0 1 -2 -2v-6.5a2 2 0 0 1 2 -2Z", "M9 15.7l2-1.9 2 1.9 2-1.9", "M9 18.3h6");
export const IcoFiltro = icone("M7.2 2.5h9.6a1.2 1.2 0 0 1 1.2 1.2v1.6a1.2 1.2 0 0 1 -1.2 1.2h-9.6a1.2 1.2 0 0 1 -1.2 -1.2v-1.6a1.2 1.2 0 0 1 1.2 -1.2Z", "M7.5 6.5V18a3 3 0 0 0 3 3h3a3 3 0 0 0 3-3V6.5", "M2.5 4.5H6M18 4.5h3.5", "M12 10c1.6 1.9 2.3 3 2.3 4.1a2.3 2.3 0 0 1-4.6 0C9.7 13 10.4 11.9 12 10Z");
export const IcoTomadab = icone("M2 17.5h4.5M17.5 17.5H22", "M8.5 2.5h7a2 2 0 0 1 2 2v14.5a2 2 0 0 1 -2 2h-7a2 2 0 0 1 -2 -2v-14.5a2 2 0 0 1 2 -2Z", "M9.6 7.3a2.4 2.4 0 1 0 4.8 0a2.4 2.4 0 1 0 -4.8 0Z", "M9.6 14.3a2.4 2.4 0 1 0 4.8 0a2.4 2.4 0 1 0 -4.8 0Z", "#M10.549999999999999 7.3a0.55 0.55 0 1 0 1.1 0a0.55 0.55 0 1 0 -1.1 0ZM12.35 7.3a0.55 0.55 0 1 0 1.1 0a0.55 0.55 0 1 0 -1.1 0ZM10.549999999999999 14.3a0.55 0.55 0 1 0 1.1 0a0.55 0.55 0 1 0 -1.1 0ZM12.35 14.3a0.55 0.55 0 1 0 1.1 0a0.55 0.55 0 1 0 -1.1 0Z");
export const IcoPessoas = icone("M5.7 7.5a3.3 3.3 0 1 0 6.6 0a3.3 3.3 0 1 0 -6.6 0Z", "M2.5 20v-1.5A4.5 4.5 0 0 1 7 14h4a4.5 4.5 0 0 1 4.5 4.5V20", "M18.8 8v6M15.8 11h6");
export const IcoCarrinho = icone("M2 17h20", "M4.8 19.7a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0Z", "M15.8 19.7a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0Z", "M20.5 17V4.5H22", "M5 17 8 4.5h2.7L7.7 17M10 17l3-12.5h2.7L12.7 17");
export const IcoGrua = icone("M7 21V3", "M3 21h8", "M2.5 7h19", "M7 3 19 7M7 3 3.5 7", "M17.5 7v5", "M17.5 12a2 2 0 1 1-2 2");
export const IcoElevador = icone("M6 2.5h12a2 2 0 0 1 2 2v15a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-15a2 2 0 0 1 2 -2Z", "M12 6v12", "M8 10.5V14M6.7 11.5 8 10.2l1.3 1.3M16 10v3.5M14.7 12.5 16 13.8l1.3-1.3");
export const IcoEscadas = icone("M2.5 20.5h4.5v-4.5h4.5v-4.5H16V7h5.5", "M4 10.5l6-6M6 4.2h4.3v4.3");
export const IcoMedidas = icone("M2.5 8.5h19v8h-19Z", "M6 8.5v3M9 8.5v4.5M12 8.5v3M15 8.5v4.5M18 8.5v3");
export const IcoMoveis = icone("M2 6.5h20", "M4.5 6.5h15a1 1 0 0 1 1 1v10.5a1 1 0 0 1 -1 1h-15a1 1 0 0 1 -1 -1v-10.5a1 1 0 0 1 1 -1Z", "M12 6.5V19M5.5 21v-2M18.5 21v-2", "M10 11v3M14 11v3");
export const IcoCentro = icone("M2 9.5h20v10H2Z", "M7.7 12h8.6a1.2 1.2 0 0 1 1.2 1.2v2.6a1.2 1.2 0 0 1 -1.2 1.2h-8.6a1.2 1.2 0 0 1 -1.2 -1.2v-2.6a1.2 1.2 0 0 1 1.2 -1.2Z", "M12 2v2.5M12 6.5v2M12 10.5v1M12 13.5v2M12 17.5v1M12 21v1", "M6 5h2.8M7.6 3.8 8.9 5 7.6 6.2M18 5h-2.8M16.4 3.8 15.1 5l1.3 1.2");
export const IcoAcess = icone("M2 13.5h20", "M6.5 13.5V7M3 8.8V7.8A1.3 1.3 0 0 1 4.3 6.5H8.5M5 6.5V4.5h3", "M4.3 13.5v5a1.5 1.5 0 0 0 1.5 1.5h1.4a1.5 1.5 0 0 0 1.5-1.5v-5", "M14.7 3h3.5999999999999996a1.5 1.5 0 0 1 1.5 1.5v14a1.5 1.5 0 0 1 -1.5 1.5h-3.5999999999999996a1.5 1.5 0 0 1 -1.5 -1.5v-14a1.5 1.5 0 0 1 1.5 -1.5Z", "#M14.7 8.3a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0ZM16.7 8.3a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0Z");
export const IcoTomadas = icone("M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-12a3 3 0 0 1 3 -3Z", "M6.5 12a5.5 5.5 0 1 0 11 0a5.5 5.5 0 1 0 -11 0Z", "#M8.9 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0ZM13.1 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z");
export const IcoPlaca = icone("M5 4h14a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-14a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5Z", "M5.8 9a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0Z", "M14.4 9a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0Z", "M6.4 15.5a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0Z", "M13.8 15a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0Z");
export const IcoPorta = icone("M5 21V4.5A1.5 1.5 0 0 1 6.5 3h11A1.5 1.5 0 0 1 19 4.5V21", "M2.5 21h19", "#M14.200000000000001 12.5a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z");
export const IcoCamera = icone("M3 8.5A1.5 1.5 0 0 1 4.5 7h3L9 4.5h6L16.5 7h3A1.5 1.5 0 0 1 21 8.5V18a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18Z", "M8.4 13a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1 0 -7.2 0Z");
export const IcoElevesc = icone("M4 3h6a1.5 1.5 0 0 1 1.5 1.5v15a1.5 1.5 0 0 1 -1.5 1.5h-6a1.5 1.5 0 0 1 -1.5 -1.5v-15a1.5 1.5 0 0 1 1.5 -1.5Z", "M7 8v8M5.3 9.7 7 8l1.7 1.7M5.3 14.3 7 16l1.7-1.7", "M13.5 20.5h2.5V16h3v-4.5h2.5");
export const IcoLavaloica = icone("M2 11.5h20", "M4.5 11.5V16a3.5 3.5 0 0 0 3.5 3.5h8a3.5 3.5 0 0 0 3.5-3.5v-4.5", "M10 11.5V6a2.75 2.75 0 0 1 5.5 0v1.8", "M10.5 19.5v2h3v-2");
export const IcoDomino = icone("M9 2.5h6a2.5 2.5 0 0 1 2.5 2.5v14a2.5 2.5 0 0 1 -2.5 2.5h-6a2.5 2.5 0 0 1 -2.5 -2.5v-14a2.5 2.5 0 0 1 2.5 -2.5Z", "M9.3 8a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0 -5.4 0Z", "M9.9 16a2.1 2.1 0 1 0 4.2 0a2.1 2.1 0 1 0 -4.2 0Z");
export const IcoExaustor = icone("M2 15.5h4M18 15.5h4", "M7.5 13h9a1.5 1.5 0 0 1 1.5 1.5v5.5a1.5 1.5 0 0 1 -1.5 1.5h-9a1.5 1.5 0 0 1 -1.5 -1.5v-5.5a1.5 1.5 0 0 1 1.5 -1.5Z", "M9 16v2.7M12 16v2.7M15 16v2.7", "M8 2.5v7.3M6.3 8.2 8 9.9l1.7-1.7M16 2.5v7.3M14.3 8.2 16 9.9l1.7-1.7");
export const IcoTorneira = icone("M4 21h7", "M5.5 21V9a5.5 5.5 0 0 1 11 0v2.5", "M9.5 21V9a1.5 1.5 0 0 1 3 0v2.5", "M12.5 11.5h4", "M14.5 15c1.2 1.4 1.7 2.2 1.7 3a1.7 1.7 0 0 1-3.4 0c0-.8.5-1.6 1.7-3Z");
export const IcoEscorredor = icone("M2.5 17.5h19", "M4.5 17.5v3h15v-3", "M7 17.5a11 11 0 0 1 0-10.5M11 17.5a11 11 0 0 1 0-10.5M15 17.5a11 11 0 0 1 0-10.5", "M19 17.5v-7");
export const IcoMaquina = icone("M5.5 2.5h13a2 2 0 0 1 2 2v15a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2v-15a2 2 0 0 1 2 -2Z", "M3.5 7h17", "#M6 4.8a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0ZM8.6 4.8a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0Z", "M14 4.8h3.5", "M6.5 17.8h11", "M8.3 17.8a6.5 6.5 0 0 1 0-7M12 17.8a6.5 6.5 0 0 1 0-7M15.7 17.8a6.5 6.5 0 0 1 0-7");
export const IcoForno = icone("M6 2h12a1.5 1.5 0 0 1 1.5 1.5v17a1.5 1.5 0 0 1 -1.5 1.5h-12a1.5 1.5 0 0 1 -1.5 -1.5v-17a1.5 1.5 0 0 1 1.5 -1.5Z", "M4.5 9h15", "M7.5 5.5h5", "#M15.1 5.5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0Z", "M7.5 11.7h9", "M8.5 14h7a1 1 0 0 1 1 1v3a1 1 0 0 1 -1 1h-7a1 1 0 0 1 -1 -1v-3a1 1 0 0 1 1 -1Z");
export const IcoTubo = icone("M2.5 5.5h9.5A4.5 4.5 0 0 1 16.5 10v5", "M2.5 11h6.5a2 2 0 0 1 2 2v2", "M9.5 15h8.5v3H9.5Z", "M2.5 4v8.5", "M11.5 18v3.5M16 18v3.5");
export const IcoJanela = icone("M5.5 2.5h13a1 1 0 0 1 1 1v12.5a1 1 0 0 1 -1 1h-13a1 1 0 0 1 -1 -1v-12.5a1 1 0 0 1 1 -1Z", "M12 2.5V17M4.5 9.5h15", "M2.5 17h19v3.5h-19Z");
export const IcoLavatorio = icone("M3 10.5h18c0 4-2.7 6-6 6H9c-3.3 0-6-2-6-6Z", "M10 16.5 9.3 21.5h5.4L14 16.5", "M12 10.5V5h3.5v1.8", "M10.3 5h3.4");
export const IcoTanque = icone("M3 8h18l-1.5 11.5a1.7 1.7 0 0 1-1.7 1.5H6.2a1.7 1.7 0 0 1-1.7-1.5Z", "M13 11.5h4.5M12.8 14.2h4.5M12.6 17h4.3", "M7 8V4.5h3.5V6");
export const IcoDuche = icone("M3 18h18v3H3Z", "M6 18V6a3 3 0 0 1 6 0", "M8.8 8.5a3.2 3.2 0 0 1 6.4 0Z", "M10 11v1M12 11v1M14 11v1M10 14v1M12 14v1M14 14v1");
export const IcoLareira = icone("M2.5 3.5h19v3.5h-19Z", "M4.5 7v14h3.5v-7.5a4 4 0 0 1 8 0V21h3.5V7", "M12 14.2c1.7 1.9 2.2 3 2.2 4.3a2.2 2.2 0 0 1-4.4 0c0-1.3.5-2.4 2.2-4.3Z");
export const IcoFechar = icone("M6 6l12 12M18 6 6 18");
export const IcoMais = icone("M12 4.5v15M4.5 12h15");
export const IcoMenos = icone("M4.5 12h15");
export const IcoCerto = icone("M4.5 12.7 9.7 18 19.5 6.5");
export const IcoCertoDuplo = icone("M2 12.7 6.7 17.5 15.5 7M11 16.3l1.2 1.2L22 7");
export const IcoCertoCirc = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "M7.8 12.4 10.8 15.4 16.3 9");
export const IcoCirculo = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z");
export const IcoCaixa = icone("M7 3.5h10a3.5 3.5 0 0 1 3.5 3.5v10a3.5 3.5 0 0 1 -3.5 3.5h-10a3.5 3.5 0 0 1 -3.5 -3.5v-10a3.5 3.5 0 0 1 3.5 -3.5Z");
export const IcoCaixaCerta = icone("M7 3.5h10a3.5 3.5 0 0 1 3.5 3.5v10a3.5 3.5 0 0 1 -3.5 3.5h-10a3.5 3.5 0 0 1 -3.5 -3.5v-10a3.5 3.5 0 0 1 3.5 -3.5Z", "M7.8 12.4 10.8 15.4 16.3 9");
export const IcoCima = icone("M12 20V4.5M5.5 11 12 4.5l6.5 6.5");
export const IcoBaixo = icone("M12 4v15.5M5.5 13l6.5 6.5 6.5-6.5");
export const IcoEsq = icone("M20 12H4.5M11 5.5 4.5 12l6.5 6.5");
export const IcoDir = icone("M4 12h15.5M13 5.5l6.5 6.5-6.5 6.5");
export const IcoNo = icone("M18.5 18.5 6 6M6 14V6h8");
export const IcoNe = icone("M5.5 18.5 18 6M10 6h8v8");
export const IcoSo = icone("M18.5 5.5 6 18M6 10v8h8");
export const IcoSe = icone("M5.5 5.5 18 18M18 10v8h-8");
export const IcoVBaixo = icone("M5.5 9l6.5 6.5L18.5 9");
export const IcoVCima = icone("M5.5 15 12 8.5l6.5 6.5");
export const IcoVEsq = icone("M15 5.5 8.5 12l6.5 6.5");
export const IcoVDir = icone("M9 5.5l6.5 6.5L9 18.5");
export const IcoVEsq2 = icone("M12 5.5 5.5 12l6.5 6.5M18.5 5.5 12 12l6.5 6.5");
export const IcoCaret = icone("#M6.3 9.5h11.4a.8.8 0 0 1 .6 1.35l-5.7 5.7a.85.85 0 0 1-1.2 0l-5.7-5.7A.8.8 0 0 1 6.3 9.5Z");
export const IcoPontos = icone("#M10.3 5a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0ZM10.3 12a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0ZM10.3 19a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0Z");
export const IcoArrastar = icone("#M7.5 5.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0ZM13.5 5.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0ZM7.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0ZM13.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0ZM7.5 18.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0ZM13.5 18.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0Z");
export const IcoOrdenar = icone("M7 4.5v15M3.5 16 7 19.5l3.5-3.5", "M17 19.5v-15M13.5 8 17 4.5 20.5 8");
export const IcoCarregando = icone("M12 3a9 9 0 1 0 9 9");
export const IcoLixo = icone("M3.5 7h17M9 7V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V7", "M5.5 7l1 12.5A1.7 1.7 0 0 0 8.2 21h7.6a1.7 1.7 0 0 0 1.7-1.5l1-12.5", "M10 11l.4 6M14 11l-.4 6");
export const IcoLixoX = icone("M3.5 7h17M9 7V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V7", "M5.5 7l1 12.5A1.7 1.7 0 0 0 8.2 21h7.6a1.7 1.7 0 0 0 1.7-1.5l1-12.5", "M9.7 11.7l4.6 4.6M14.3 11.7l-4.6 4.6");
export const IcoLixoVolta = icone("M3.5 7h17M9 7V4.5A1.5 1.5 0 0 1 10.5 3h3A1.5 1.5 0 0 1 15 4.5V7", "M5.5 7l1 12.5A1.7 1.7 0 0 0 8.2 21h7.6a1.7 1.7 0 0 0 1.7-1.5l1-12.5", "M12 17.5V11M9.5 13.3 12 10.8l2.5 2.5");
export const IcoLixoVarrer = icone("M2.5 7h12M6 7V4.5h5V7", "M3.7 7l.8 12A1.5 1.5 0 0 0 6 20.5h5a1.5 1.5 0 0 0 1.5-1.5l.8-12", "M17 9h5M17 13h4M16.5 17h3");
export const IcoLapis = icone("M4 20l1-4.5L16 4.5a2.1 2.1 0 0 1 3 0l.5.5a2.1 2.1 0 0 1 0 3L8.5 19Z", "M14 6.5l3.5 3.5");
export const IcoDesenho = icone("M8 15.5l.8-3.5L17 3.8a1.9 1.9 0 0 1 2.7 0l.5.5a1.9 1.9 0 0 1 0 2.7L12 15Z", "M3 20.5c2-3 4-3 5.5-1.3s3.5 1.7 5.5 0 4.5-1.7 7 1.3");
export const IcoCaneta = icone("M12 21.5 8 14V3.5h8V14Z", "M8 7.5h8M8 14h8", "#M10.7 18.5h2.6L12 21.5Z");
export const IcoPena = icone("M4 20l2-8.5L13.5 7l3.5 3.5L12.5 18Z", "M12.5 6 15 3.5 20.5 9 18 11.5M4 20l5.5-5.5", "#M9.399999999999999 13.3a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0Z");
export const IcoPincel = icone("M20.5 3.5 11 11.5l2.5 2.5 7-10.5Z", "M10.5 12c-3 0-4.5 2-4.5 4.5 0 1.7-1.2 2.7-3 3 3.5 1.7 10 1.2 10.5-4.5");
export const IcoMarcador = icone("M8 13.5 16 3.5l5 4L13 17.5H9.5Z", "M8 13.5l5 4M9.5 17.5 7.5 20H3l4.5-5", "M12.5 20.5h9");
export const IcoSpray = icone("M7.8 9h5.4a1.8 1.8 0 0 1 1.8 1.8v8.9a1.8 1.8 0 0 1 -1.8 1.8h-5.4a1.8 1.8 0 0 1 -1.8 -1.8v-8.9a1.8 1.8 0 0 1 1.8 -1.8Z", "M8 9V6.5h5V9", "M6 13.5h9", "#M16.1 5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM19.1 3.5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM19.1 6.5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM16.6 8a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0Z");
export const IcoBorracha = icone("M8.5 20 3.7 15.2a1.5 1.5 0 0 1 0-2.1L13 3.7a1.5 1.5 0 0 1 2.1 0L20.3 8.9a1.5 1.5 0 0 1 0 2.1L11.3 20Z", "M8.3 8.5l7.2 7.2M7.5 20H21");
export const IcoEsquadro = icone("M3.5 20.5V4l16.5 16.5Z", "M7.5 16.5v-4.7l4.7 4.7Z", "M13.5 5.5 17 2.5l4 4.5-3.5 3Z");
export const IcoTexto = icone("M4.5 7.5v-3h15v3M12 4.5v15M9 19.5h6");
export const IcoFonte = icone("M2.5 7V4.5h12V7M8.5 4.5v15M6.5 19.5h4", "M14 13v-2h7.5v2M17.7 11v8.5M16.3 19.5h2.9");
export const IcoNegrito = icone("M7 4.5h6a3.7 3.7 0 0 1 0 7.4H7ZM7 11.9h7a3.8 3.8 0 0 1 0 7.6H7Z");
export const IcoPaleta = icone("M12 3a9 9 0 0 0 0 18c1.5 0 2-1 1.7-2.2-.4-1.7.5-2.8 2.3-2.8h2a3 3 0 0 0 3-3C21 7 17 3 12 3Z", "#M6.3 11.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0ZM8.8 7.3a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0ZM13.5 7.3a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0Z");
export const IcoDesfazer = icone("M4 9h10.5a5.5 5.5 0 0 1 0 11H10", "M8.5 4.5 4 9l4.5 4.5");
export const IcoHistorico = icone("M3.5 12a8.5 8.5 0 1 0 2.7-6.2L3.5 8.3M3.5 3.7v4.6h4.6", "M12 7.5V12l3.2 2");
export const IcoNota = icone("M4 5.5A1.5 1.5 0 0 1 5.5 4h13A1.5 1.5 0 0 1 20 5.5V14l-6 6H5.5A1.5 1.5 0 0 1 4 18.5Z", "M20 14h-4.5a1.5 1.5 0 0 0-1.5 1.5V20", "M8 8.5h8M8 12h4.5");
export const IcoNotaMais = icone("M20 11V5.5A1.5 1.5 0 0 0 18.5 4h-13A1.5 1.5 0 0 0 4 5.5v13A1.5 1.5 0 0 0 5.5 20H11", "M8 8.5h8M8 12h4.5", "M17.5 14v7M14 17.5h7");
export const IcoNotas = icone("M6 3h12.5A1.5 1.5 0 0 1 20 4.5v15a1.5 1.5 0 0 1-1.5 1.5H6", "M6 3v18M3.5 7.5h4M3.5 12h4M3.5 16.5h4", "M11 8.5h5.5M11 12h5.5M11 15.5h3.5");
export const IcoNotaLapis = icone("M20 10V5.5A1.5 1.5 0 0 0 18.5 4h-13A1.5 1.5 0 0 0 4 5.5v13A1.5 1.5 0 0 0 5.5 20H9", "M8 8.5h8M8 12h4", "M12 20.5l.6-2.9 5.7-5.7a1.5 1.5 0 0 1 2.2 2.2l-5.7 5.7Z");
export const IcoDocumento = icone("M5 4.5A1.5 1.5 0 0 1 6.5 3H14l5 5v11.5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 19.5Z", "M14 3v5h5", "M8.5 12.5h7M8.5 16h7");
export const IcoDocumentoBaixa = icone("M5 4.5A1.5 1.5 0 0 1 6.5 3H14l5 5v11.5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 19.5Z", "M14 3v5h5", "M12 11.5v6M9.5 15.3l2.5 2.5 2.5-2.5");
export const IcoPdf = icone("M5 4.5A1.5 1.5 0 0 1 6.5 3H14l5 5v11.5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 19.5Z", "M14 3v5h5", "#M3.5 11.5h12a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5h-12a1.5 1.5 0 0 1 -1.5 -1.5v-3.5a1.5 1.5 0 0 1 1.5 -1.5ZM4.3 16.6v-3.7h1.5a1.2 1.2 0 0 1 0 2.4h-.5v1.3ZM5.3 13.7v.8h.4a.4.4 0 0 0 0-.8ZM7.9 16.6v-3.7h1.3a1.85 1.85 0 0 1 0 3.7ZM8.9 13.8v1.9h.3a.95.95 0 0 0 0-1.9ZM12.2 16.6v-3.7h2.6v.9h-1.6v.6h1.4v.9h-1.4v1.3Z");
export const IcoPlanta = icone("M3 5.5 9 3.5l6 2 6-2V18.5l-6 2-6-2-6 2Z", "M6 8.5v7h7.5M6 11.5h4v4", "M17.5 8v7");
export const IcoTabela = icone("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2Z", "M3 9.5h18M3 14.7h18M9 9.5V20M15 9.5V20");
export const IcoPrancheta = icone("M8 4.5H6A1.5 1.5 0 0 0 4.5 6v13.5A1.5 1.5 0 0 0 6 21h12a1.5 1.5 0 0 0 1.5-1.5V6A1.5 1.5 0 0 0 18 4.5h-2", "M9.2 2.5h5.6a1.2 1.2 0 0 1 1.2 1.2v1.6a1.2 1.2 0 0 1 -1.2 1.2h-5.6a1.2 1.2 0 0 1 -1.2 -1.2v-1.6a1.2 1.2 0 0 1 1.2 -1.2Z", "M8.3 13.8l2.6 2.6 5-5.4");
export const IcoListaCerta = icone("M3 6.3l1.7 1.7L7.8 4.5M3 13.3 4.7 15l3.1-3.5", "M11.5 6.5H21M11.5 13.5H21M11.5 19.5H21", "#M4 19.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0Z");
export const IcoBancada = icone("M2 14.5h20V18H2Z", "M4.5 18v3M19.5 18v3", "M7.3 7.3l3.2 3.2 6.3-7");
export const IcoDigitalizar = icone("M3 8V5.5A2.5 2.5 0 0 1 5.5 3H8M16 3h2.5A2.5 2.5 0 0 1 21 5.5V8M21 16v2.5a2.5 2.5 0 0 1-2.5 2.5H16M8 21H5.5A2.5 2.5 0 0 1 3 18.5V16", "M7.5 7.5h9v9h-9Z", "M1.5 12h21");
export const IcoLerTexto = icone("M3 8V5.5A2.5 2.5 0 0 1 5.5 3H8M16 3h2.5A2.5 2.5 0 0 1 21 5.5V8M21 16v2.5a2.5 2.5 0 0 1-2.5 2.5H16M8 21H5.5A2.5 2.5 0 0 1 3 18.5V16", "M8 9.3V8h8v1.3M12 8v8.5M10.5 16.5h3");
export const IcoClipe = icone("M20 11.5l-8.3 8.3a5 5 0 0 1-7.1-7.1l8.5-8.5a3.35 3.35 0 0 1 4.7 4.7l-8.3 8.3a1.65 1.65 0 0 1-2.4-2.3L14.5 7.5");
export const IcoPredio = icone("M4 21V4.5A1.5 1.5 0 0 1 5.5 3h8A1.5 1.5 0 0 1 15 4.5V21M15 9.5h3.5A1.5 1.5 0 0 1 20 11v10M2 21h20", "M7.5 7h1M10.7 7h1M7.5 10.5h1M10.7 10.5h1M7.5 14h1M10.7 14h1M17.5 13.5v.01M17.5 17v.01", "#M8 17.5h3V21H8Z");
export const IcoEmpresa = icone("M3 21V8.5l6 3.5V8.5l6 3.5V8.5l6 3.5v9Z", "M7 16.5h1.5M11.3 16.5h1.5M15.7 16.5h1.5", "M4.5 8.5v-5h3v7");
export const IcoCasa = icone("M3 11.5 12 3.5l9 8", "M5.5 9.5V21h13V9.5", "#M10 14.5h4V21h-4Z");
export const IcoCasaPredio = icone("M2 14 7.5 9l5.5 5v7H2Z", "M10.5 8V4.5A1.5 1.5 0 0 1 12 3h8a1.5 1.5 0 0 1 1.5 1.5V21H13", "M15 7h.01M18 7h.01M15 10.5h.01M18 10.5h.01M18 14h.01M18 17.5h.01", "#M6 16.5h3V21H6Z");
export const IcoAlfinete = icone("M12 21.5c-4.5-4.7-7-8.2-7-11.5a7 7 0 0 1 14 0c0 3.3-2.5 6.8-7 11.5Z", "#M9.7 10a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0Z");
export const IcoMira = icone("M5.5 12a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0Z", "M12 2v3.5M12 18.5V22M2 12h3.5M18.5 12H22", "#M9.7 12a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0Z");
export const IcoBancadaEquip = icone("M2 10.5h20V14H2Z", "M4 14v7h16v-7M12 14v7", "M4.5 10.5V8.5h6.5v2", "M15 10.5V6a2 2 0 0 1 4 0v1", "#M8.9 17.5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM13.299999999999999 17.5a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0Z");
export const IcoGaleria = icone("M8 3h11.5a2 2 0 0 1 2 2v9.5a2 2 0 0 1 -2 2h-11.5a2 2 0 0 1 -2 -2v-9.5a2 2 0 0 1 2 -2Z", "M17.5 19.5a1.5 1.5 0 0 1-1.5 1.5H4a1.5 1.5 0 0 1-1.5-1.5v-10A1.5 1.5 0 0 1 4 8", "M6.5 14.5l4-4.5 3.3 3.5 2.2-2.2 5 4.5", "#M15.7 6.8a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0Z");
export const IcoImagem = icone("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2Z", "M3.5 17.5l5-5.8 4.2 4.5 2.8-2.8 5 4.6", "#M14.8 8.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0Z");
export const IcoImagemMais = icone("M21 12.5V6a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h7.5", "M3.5 17.5l5-5.8 4.8 5.2", "#M14.2 8.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0Z", "M18.5 15v7M15 18.5h7");
export const IcoVideo = icone("M4.5 6h9a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-9a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2Z", "M15.5 10.5l6-3v9l-6-3", "#M5 9.3a1 1 0 1 0 2 0a1 1 0 1 0 -2 0Z");
export const IcoVideos = icone("M8 3h11.5a2 2 0 0 1 2 2v9.5a2 2 0 0 1 -2 2h-11.5a2 2 0 0 1 -2 -2v-9.5a2 2 0 0 1 2 -2Z", "M17.5 19.5a1.5 1.5 0 0 1-1.5 1.5H4a1.5 1.5 0 0 1-1.5-1.5v-10A1.5 1.5 0 0 1 4 8", "#M12 6.5v6.5l5-3.25Z");
export const IcoTocar = icone("#M7 4.3v15.4a.8.8 0 0 0 1.2.7l12.3-7.7a.8.8 0 0 0 0-1.4L8.2 3.6A.8.8 0 0 0 7 4.3Z");
export const IcoParar = icone("#M7.5 5h9a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-9a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 1 2.5 -2.5Z");
export const IcoGravar = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "#M7 12a5 5 0 1 0 10 0a5 5 0 1 0 -10 0Z");
export const IcoMic = icone("M12 2.5h0a3.5 3.5 0 0 1 3.5 3.5v5a3.5 3.5 0 0 1 -3.5 3.5h-0a3.5 3.5 0 0 1 -3.5 -3.5v-5a3.5 3.5 0 0 1 3.5 -3.5Z", "M5 11.5a7 7 0 0 0 14 0M12 18.5v3M8.5 21.5h7");
export const IcoSom = icone("M3 9.5h3.5L12 5v14l-5.5-4.5H3Z", "M15.5 9a4.2 4.2 0 0 1 0 6M18.3 6.2a8.2 8.2 0 0 1 0 11.6");
export const IcoMudo = icone("M3 9.5h3.5L12 5v14l-5.5-4.5H3Z", "M16 9.5l5 5M21 9.5l-5 5");
export const IcoCameraVira = icone("M3 8.5A1.5 1.5 0 0 1 4.5 7h3L9 4.5h6L16.5 7h3A1.5 1.5 0 0 1 21 8.5V18a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18Z", "M8.3 12.5a3.8 3.8 0 0 1 7-1.3M15.7 9v2.3h-2.3M15.7 13.5a3.8 3.8 0 0 1-7 1.3M8.3 17v-2.3h2.3");
export const IcoRaio = icone("M13.5 2.5 6 13.5h5l-1 8 7.5-11h-5Z");
export const IcoRaioNao = icone("M10.5 7 13.5 2.5l-1 8h5L15 14M13 17l-3 4.5 1-8H6l2.5-3.7", "M4 4l16 16");
export const IcoRaioAuto = icone("M10.5 2.5 4 12.5h4.5l-1 8L14 10.5H9.5Z", "M14.5 21l3-8.5 3 8.5M15.6 18h3.8");
export const IcoLanterna = icone("M7 2.5h10v4l-2.5 3.5v10a1.5 1.5 0 0 1-1.5 1.5h-2a1.5 1.5 0 0 1-1.5-1.5V10L7 6.5Z", "M7 6.5h10", "#M10.8 13.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0Z");
export const IcoExposicao = icone("M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-12a3 3 0 0 1 3 -3Z", "M4 20 20 4", "M7 8.5h4.5M9.25 6.25v4.5M13 16h4.5");
export const IcoRecortar = icone("M6.5 2v14A1.5 1.5 0 0 0 8 17.5h14M2 6.5h14A1.5 1.5 0 0 1 17.5 8v14");
export const IcoGrade = icone("M5.5 3h13a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-13a2.5 2.5 0 0 1 2.5 -2.5Z", "M9 3v18M15 3v18M3 9h18M3 15h18");
export const IcoGradeNao = icone("M8 3h10.5A2.5 2.5 0 0 1 21 5.5V16M18.5 21h-13A2.5 2.5 0 0 1 3 18.5v-13", "M9 9v12M15 3v7M15 15v6M3 9h6M14 9h7M3 15h12", "M3 3l18 18");
export const IcoBaixar = icone("M12 3.5v11.5M7 10.5l5 5 5-5", "M3.5 16v3A1.5 1.5 0 0 0 5 20.5h14a1.5 1.5 0 0 0 1.5-1.5v-3");
export const IcoSubir = icone("M12 15.5V4M7 8.5l5-5 5 5", "M3.5 16v3A1.5 1.5 0 0 0 5 20.5h14a1.5 1.5 0 0 0 1.5-1.5v-3");
export const IcoPartilhar = icone("M3.2 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0Z", "M14.7 5.5a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0Z", "M14.7 18.5a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0 -5.6 0Z", "M8.5 10.7l6.5-3.7M8.5 13.3 15 17");
export const IcoMandar = icone("M3.5 4.5 21 12 3.5 19.5 6 12Z", "M6 12h7");
export const IcoFora = icone("M13.5 4H20v6.5M20 4l-9 9", "M17.5 14v4.5a1.5 1.5 0 0 1-1.5 1.5H5.5A1.5 1.5 0 0 1 4 18.5V8a1.5 1.5 0 0 1 1.5-1.5H10");
export const IcoElo = icone("M10 14a4 4 0 0 0 6 .4l3-3a4.1 4.1 0 0 0-5.8-5.8l-1.7 1.7", "M14 10a4 4 0 0 0-6-.4l-3 3a4.1 4.1 0 0 0 5.8 5.8l1.7-1.7");
export const IcoCopiar = icone("M10.5 8.5h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2Z", "M5.5 15.5H5A1.5 1.5 0 0 1 3.5 14V5A1.5 1.5 0 0 1 5 3.5h9A1.5 1.5 0 0 1 15.5 5v.5");
export const IcoImprimir = icone("M7 8.5V3h10v5.5", "M7 17H4.5A1.5 1.5 0 0 1 3 15.5V10a1.5 1.5 0 0 1 1.5-1.5h15A1.5 1.5 0 0 1 21 10v5.5a1.5 1.5 0 0 1-1.5 1.5H17", "M7 14h10v7H7Z", "#M16.400000000000002 11.3a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0Z");
export const IcoGuardar = icone("M4 5.5A1.5 1.5 0 0 1 5.5 4H16l4 4v10.5a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18.5Z", "M8 4v4.5h6.5V4M7.5 20v-6.5h9V20");
export const IcoArquivo = icone("M3 4h18v4.5H3Z", "M4.5 8.5V19A1.5 1.5 0 0 0 6 20.5h12a1.5 1.5 0 0 0 1.5-1.5V8.5", "M9.5 12.5h5");
export const IcoArquivoVolta = icone("M3 4h18v4.5H3Z", "M4.5 8.5V19A1.5 1.5 0 0 0 6 20.5h12a1.5 1.5 0 0 0 1.5-1.5V8.5", "M12 17.5V12M9.5 14.3 12 11.8l2.5 2.5");
export const IcoPasta = icone("M2.5 6.5A1.5 1.5 0 0 1 4 5h5l2 2.5h9A1.5 1.5 0 0 1 21.5 9v9a1.5 1.5 0 0 1-1.5 1.5H4A1.5 1.5 0 0 1 2.5 18Z");
export const IcoPastaBaixa = icone("M2.5 6.5A1.5 1.5 0 0 1 4 5h5l2 2.5h9A1.5 1.5 0 0 1 21.5 9v9a1.5 1.5 0 0 1-1.5 1.5H4A1.5 1.5 0 0 1 2.5 18Z", "M12 10.5v5.5M9.5 13.7 12 16.2l2.5-2.5");
export const IcoPastaSai = icone("M2.5 6.5A1.5 1.5 0 0 1 4 5h5l2 2.5h9A1.5 1.5 0 0 1 21.5 9v9a1.5 1.5 0 0 1-1.5 1.5H4A1.5 1.5 0 0 1 2.5 18Z", "M8 13.5h7M12.5 11l2.7 2.5-2.7 2.5");
export const IcoBase = icone("M3 6a9 3.2 0 1 0 18 0a9 3.2 0 1 0-18 0Z", "M3 6v12c0 1.75 4 3.2 9 3.2s9-1.45 9-3.2V6", "M3 12c0 1.75 4 3.2 9 3.2s9-1.45 9-3.2");
export const IcoDisco = icone("M4.5 12.5h15a2 2 0 0 1 2 2v3.5a2 2 0 0 1 -2 2h-15a2 2 0 0 1 -2 -2v-3.5a2 2 0 0 1 2 -2Z", "M3 13 6 5.3A1.5 1.5 0 0 1 7.4 4.3h9.2A1.5 1.5 0 0 1 18 5.3l3 7.7", "#M16.4 16.2a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z", "M6.5 16.3h5");
export const IcoNuvem = icone("M7 18.5a4.5 4.5 0 0 1-.6-8.95 6 6 0 0 1 11.5 1.15A3.95 3.95 0 0 1 17.5 18.5Z");
export const IcoNuvemCerta = icone("M7 18.5a4.5 4.5 0 0 1-.6-8.95 6 6 0 0 1 11.5 1.15A3.95 3.95 0 0 1 17.5 18.5Z", "M9 13.7l2.3 2.3 4-4.5");
export const IcoNuvemSobe = icone("M7 18.5a4.5 4.5 0 0 1-.6-8.95 6 6 0 0 1 11.5 1.15A3.95 3.95 0 0 1 17.5 18.5Z", "M12 16.5V11M9.7 13 12 10.7l2.3 2.3");
export const IcoNuvemNao = icone("M9.5 6.7a6 6 0 0 1 8.4 4 3.95 3.95 0 0 1 2.3 6.5M16.5 18.5H7a4.5 4.5 0 0 1-.6-8.95l.6-1.3", "M3.5 3.5l17 17");
export const IcoSincronizar = icone("M4 11a8 8 0 0 1 14-4.3L20.5 9M20.5 4v5h-5", "M20 13a8 8 0 0 1-14 4.3L3.5 15M3.5 20v-5h5");
export const IcoGirarDir = icone("M20.5 12a8.5 8.5 0 1 1-2.5-6l2.5 2.5M20.5 3.5v5h-5");
export const IcoGirarEsq = icone("M3.5 12a8.5 8.5 0 1 0 2.5-6L3.5 8.5M3.5 3.5v5h5");
export const IcoAjustes = icone("M10.3 3h3.4l.5 2.6 1.9 1.1 2.5-.9 1.7 2.9-2 1.75v2.1l2 1.75-1.7 2.9-2.5-.9-1.9 1.1-.5 2.6h-3.4l-.5-2.6-1.9-1.1-2.5.9-1.7-2.9 2-1.75v-2.1l-2-1.75 1.7-2.9 2.5.9 1.9-1.1Z", "M9.1 11.5a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0Z");
export const IcoControles = icone("M3 7h8M17 7h4M3 17h3M12 17h9", "M11.4 7a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0Z", "M6.4 17a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0Z");
export const IcoBusca = icone("M3.5 10.5a7 7 0 1 0 14 0a7 7 0 1 0 -14 0Z", "M15.7 15.7 21 21");
export const IcoFiltrar = icone("M3 4.5h18l-7 8.5v6.5l-4 1.5v-8Z");
export const IcoLista = icone("M8.5 6H21M8.5 12H21M8.5 18H21", "#M2.9000000000000004 6a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0ZM2.9000000000000004 12a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0ZM2.9000000000000004 18a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0Z");
export const IcoCartoes = icone("M4.7 3h4.1a1.7 1.7 0 0 1 1.7 1.7v4.1a1.7 1.7 0 0 1 -1.7 1.7h-4.1a1.7 1.7 0 0 1 -1.7 -1.7v-4.1a1.7 1.7 0 0 1 1.7 -1.7Z", "M15.2 3h4.1a1.7 1.7 0 0 1 1.7 1.7v4.1a1.7 1.7 0 0 1 -1.7 1.7h-4.1a1.7 1.7 0 0 1 -1.7 -1.7v-4.1a1.7 1.7 0 0 1 1.7 -1.7Z", "M4.7 13.5h4.1a1.7 1.7 0 0 1 1.7 1.7v4.1a1.7 1.7 0 0 1 -1.7 1.7h-4.1a1.7 1.7 0 0 1 -1.7 -1.7v-4.1a1.7 1.7 0 0 1 1.7 -1.7Z", "M15.2 13.5h4.1a1.7 1.7 0 0 1 1.7 1.7v4.1a1.7 1.7 0 0 1 -1.7 1.7h-4.1a1.7 1.7 0 0 1 -1.7 -1.7v-4.1a1.7 1.7 0 0 1 1.7 -1.7Z");
export const IcoFileiras = icone("M4.7 4h14.6a1.7 1.7 0 0 1 1.7 1.7v3.1a1.7 1.7 0 0 1 -1.7 1.7h-14.6a1.7 1.7 0 0 1 -1.7 -1.7v-3.1a1.7 1.7 0 0 1 1.7 -1.7Z", "M4.7 13.5h14.6a1.7 1.7 0 0 1 1.7 1.7v3.1a1.7 1.7 0 0 1 -1.7 1.7h-14.6a1.7 1.7 0 0 1 -1.7 -1.7v-3.1a1.7 1.7 0 0 1 1.7 -1.7Z");
export const IcoGaveta = icone("M5.5 3h13a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-13a2.5 2.5 0 0 1 2.5 -2.5Z", "M3 14.5h18", "#M6.4 17.8a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0ZM10.9 17.8a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0ZM15.4 17.8a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z");
export const IcoCamadas = icone("M12 3 21.5 8 12 13 2.5 8Z", "M3 12.3l9 4.7 9-4.7M3 16.5l9 4.7 9-4.7");
export const IcoSol = icone("M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0Z", "M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M18.7 5.3l-1.4 1.4M6.7 17.3l-1.4 1.4");
export const IcoLua = icone("M20.5 14.3A8.8 8.8 0 0 1 9.7 3.5a8.8 8.8 0 1 0 10.8 10.8Z");
export const IcoTemaAuto = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "#M12 3a9 9 0 0 1 0 18Z");
export const IcoGlobo = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "M3 12h18", "M12 3c2.7 2.6 4 5.6 4 9s-1.3 6.4-4 9c-2.7-2.6-4-5.6-4-9s1.3-6.4 4-9Z");
export const IcoCalendario = icone("M5.5 5h13a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2Z", "M3.5 10h17M8 2.5V7M16 2.5V7", "#M6.9 14a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0ZM10.9 14a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0ZM14.9 14a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0ZM6.9 17.5a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z");
export const IcoCelular = icone("M9 2h6a2.5 2.5 0 0 1 2.5 2.5v15a2.5 2.5 0 0 1 -2.5 2.5h-6a2.5 2.5 0 0 1 -2.5 -2.5v-15a2.5 2.5 0 0 1 2.5 -2.5Z", "M10.5 18.8h3");
export const IcoCelularBaixa = icone("M9 2h6a2.5 2.5 0 0 1 2.5 2.5v15a2.5 2.5 0 0 1 -2.5 2.5h-6a2.5 2.5 0 0 1 -2.5 -2.5v-15a2.5 2.5 0 0 1 2.5 -2.5Z", "M12 6.5v7M9.3 11l2.7 2.7 2.7-2.7M10.5 18.8h3");
export const IcoMonitor = icone("M4.5 4h15a2 2 0 0 1 2 2v8.5a2 2 0 0 1 -2 2h-15a2 2 0 0 1 -2 -2v-8.5a2 2 0 0 1 2 -2Z", "M12 16.5v4M8 20.5h8");
export const IcoEscudo = icone("M12 2.5 20 5.5v6c0 5-3.3 8.3-8 10-4.7-1.7-8-5-8-10v-6Z", "#M10.3 10a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0Z", "M12 11.5v4");
export const IcoInfo = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "M12 11v6", "#M10.8 7.6a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0Z");
export const IcoErro = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "M12 6.8v6.2", "#M10.8 16.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0Z");
export const IcoAviso = icone("M10.6 4 2.7 18a1.6 1.6 0 0 0 1.4 2.4h15.8a1.6 1.6 0 0 0 1.4-2.4L13.4 4a1.6 1.6 0 0 0-2.8 0Z", "M12 9v5", "#M10.9 17.1a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0Z");
export const IcoProibido = icone("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z", "M5.8 5.8l12.4 12.4");
export const IcoOlho = icone("M2 12c2.5-4.3 5.8-6.5 10-6.5s7.5 2.2 10 6.5c-2.5 4.3-5.8 6.5-10 6.5S4.5 16.3 2 12Z", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z");
export const IcoOlhoNao = icone("M9.5 5.8A9.8 9.8 0 0 1 12 5.5c4.2 0 7.5 2.2 10 6.5a16 16 0 0 1-2.7 3.5M15.7 17.7A9.5 9.5 0 0 1 12 18.5c-4.2 0-7.5-2.2-10-6.5a15.5 15.5 0 0 1 4.3-4.7", "M4 4l16 16", "M9.9 9.9a3 3 0 0 0 4.2 4.2");
export const IcoCodigo = icone("M9.5 3.5 7.5 20.5M16.5 3.5l-2 17M4.5 8.5h16M3.5 15.5h16");
export const IcoTudo = icone("M3 7V5a2 2 0 0 1 2-2h2M17 3h2a2 2 0 0 1 2 2v2M21 17v2a2 2 0 0 1-2 2h-2M7 21H5a2 2 0 0 1-2-2v-2M11 3h2M11 21h2M3 11v2M21 11v2", "M7.8 12.4 10.8 15.4 16.3 9");
export const IcoPessoaAcess = icone("M2.6999999999999993 12a9.3 9.3 0 1 0 18.6 0a9.3 9.3 0 1 0 -18.6 0Z", "#M10.6 7a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0Z", "M7.5 10.3c3 .8 6 .8 9 0M12 11v3.3M9.7 18l2.3-3.7 2.3 3.7");
export const IcoCertoCheio = icone("#M2.4000000000000004 12a9.6 9.6 0 1 0 19.2 0a9.6 9.6 0 1 0 -19.2 0ZM10.8 16.9 6.5 12.6 8 11.1 10.8 13.9 16 8.2 17.5 9.7Z");
export const IcoCaixaCheia = icone("#M6.7 2.7h10.600000000000001a4 4 0 0 1 4 4v10.600000000000001a4 4 0 0 1 -4 4h-10.600000000000001a4 4 0 0 1 -4 -4v-10.600000000000001a4 4 0 0 1 4 -4ZM10.8 16.9 6.5 12.6 8 11.1 10.8 13.9 16 8.2 17.5 9.7Z");
export const IcoRefazer = icone("M20 9H9.5a5.5 5.5 0 0 0 0 11H14", "M15.5 4.5 20 9l-4.5 4.5");
export const IcoTinteiro = icone("M12 21.5 7 13l2-7h6l2 7Z", "M12 21.5V13", "M9 6V2.5h6V6", "#M10.6 12a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0Z");
export const IcoAquarela = icone("M12 3c4 5 6.5 8 6.5 11.5a6.5 6.5 0 0 1-13 0C5.5 11 8 8 12 3Z", "M8.5 14.5a3.5 3.5 0 0 0 3.5 3.5");
export const IcoMarcaTexto = icone("M9 12.5 15 4l5 3.5-6 8.5H10Z", "M9 12.5l5 3.5M10 16l-1.5 2H5l3-3.5", "#M3 20h18v2H3Z");
export const IcoGiz = icone("M4.5 16.5 14.5 4.5a1.5 1.5 0 0 1 2.1-.2l2.8 2.3a1.5 1.5 0 0 1 .2 2.1L9.5 20.5Z", "M12 7.5l5 4.2", "#M3.7 20.5a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0ZM13.2 20.5a0.8 0.8 0 1 0 1.6 0a0.8 0.8 0 1 0 -1.6 0ZM16.8 19a0.7 0.7 0 1 0 1.4 0a0.7 0.7 0 1 0 -1.4 0Z");
export const IcoLinha = icone("M5 19 19 5", "#M3.3 19a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0ZM17.3 5a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0Z");
export const IcoSeta = icone("M4.5 19.5 19 5", "M10.5 4.5H19.5V13.5");
export const IcoRetangulo = icone("M4 6h16v12H4Z");
export const IcoElipse = icone("M3 12a9 6.5 0 1 0 18 0a9 6.5 0 1 0-18 0Z");
export const IcoFormas = icone("M3.5 13h8v7.5h-8Z", "M11.5 7.5a4.5 4.5 0 1 0 9 0a4.5 4.5 0 1 0 -9 0Z", "M17 21l3.5-6h-7Z");
export const IcoFolhaBranca = icone("M5.5 3h13a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1-2.5 2.5h-13a2.5 2.5 0 0 1-2.5-2.5v-13a2.5 2.5 0 0 1 2.5-2.5Z");
export const IcoFolhaPautada = icone("M5.5 3h13a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1-2.5 2.5h-13a2.5 2.5 0 0 1-2.5-2.5v-13a2.5 2.5 0 0 1 2.5-2.5Z", "M3 8.5h18M3 12.5h18M3 16.5h18");
export const IcoFolhaPontilhada = icone("M5.5 3h13a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1-2.5 2.5h-13a2.5 2.5 0 0 1-2.5-2.5v-13a2.5 2.5 0 0 1 2.5-2.5Z", "#M7.1 8a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM7.1 12a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM7.1 16a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM11.1 8a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM11.1 12a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM11.1 16a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM15.1 8a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM15.1 12a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0ZM15.1 16a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0Z");
export const IcoFolhaIsometrica = icone("M5.5 3h13a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1-2.5 2.5h-13a2.5 2.5 0 0 1-2.5-2.5v-13a2.5 2.5 0 0 1 2.5-2.5Z", "M3 8l18 9.5M21 8 3 17.5M12 3v18");
export const IcoFolha = icone("M6 2.5h8.5L19 7v14.5H6Z", "M14.5 2.5V7H19");
export const IcoItalico = icone("M10 4.5h7M7 19.5h7M13.5 4.5l-3 15");
export const IcoSublinhado = icone("M7 4v7.5a5 5 0 0 0 10 0V4", "M5.5 20.5h13");
export const IcoRiscado = icone("M4 12h16", "M16.5 7.5C16 5.5 14.3 4.5 12 4.5c-2.7 0-4.5 1.3-4.5 3.5 0 1.5.9 2.5 2.5 3.2", "M7.5 16c.5 2.2 2.3 3.5 4.7 3.5 2.8 0 4.6-1.4 4.6-3.7 0-.9-.3-1.6-.8-2.3");
export const IcoListaNumerada = icone("M10 6h11M10 12h11M10 18h11", "M3.5 4.5 5 3.5V8", "M3.2 15.5c.3-.9 2.8-1.1 2.8.4 0 1.2-2.7 2-2.8 3.6h3");
export const IcoTamanhoTexto = icone("M2.5 8V5.5h11V8M8 5.5v13M6 18.5h4", "M14 13.5V12h7.5v1.5M17.8 12v6.5M16.5 18.5h2.6");
export const IcoTitulo = icone("M5 4.5v15M17 4.5v15M5 12h12", "M3 4.5h4M3 19.5h4M15 4.5h4M15 19.5h4");
export const IcoSemFormato = icone("M4.5 7V4.5h13V7M11 4.5 9 19.5M6.5 19.5h5", "M15.5 15l5 5M20.5 15l-5 5");
export const IcoCorTexto = icone("M6 16.5 12 3l6 13.5", "M8.2 11.5h7.6");
export const IcoSubtitulo = icone("M4 5v14M13 5v14M4 12h9", "M17 11.5a2.2 2.2 0 1 1 3.8 1.5L17 19h4.5");
export const IcoBalao = icone("M12 3.5a8.5 8.5 0 0 0-7.3 12.9L3.5 20.5l4.3-1.1A8.5 8.5 0 1 0 12 3.5Z", "M8.5 12.5l2.5 2.5 4.5-5");
export const IcoBarraEsqRecolher = icone("M5.5 4h13a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5Z", "M11.5 4v16M6 8.3h2.7M6 12h2.7M6 15.7h2.7", "M18.3 12h-3.8M16.2 10.2 14.4 12l1.8 1.8");
export const IcoBarraEsqExpandir = icone("M5.5 4h13a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5Z", "M7.5 4v16", "M11.2 12h5.6M14.4 9.5l2.5 2.5-2.5 2.5");
export const IcoBarraDirRecolher = icone("M5.5 4h13a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5Z", "M12.5 4v16M15.3 8.3H18M15.3 12H18M15.3 15.7H18", "M5.7 12h3.8M7.8 10.2 9.6 12l-1.8 1.8");
export const IcoBarraDirExpandir = icone("M5.5 4h13a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5Z", "M16.5 4v16", "M12.8 12H7.2M9.6 9.5 7.1 12l2.5 2.5");

/** Ícone de cada item de fábrica do checklist da obra. */
export const ICONES_ITEM: Record<string, Icone> = {
  "rodatampos": IcoRt,
  "rasgos": IcoRasgos,
  "rebaixo": IcoRebaixo,
  "doseador": IcoDoseador,
  "triturador": IcoTriturador,
  "filtro-agua": IcoFiltro,
  "tomada-bancada": IcoTomadab,
  "estacionamento": IcoP,
  "mais-pessoas": IcoPessoas,
  "carro": IcoCarrinho,
  "grua": IcoGrua,
  "elevador": IcoElevador,
  "dificuldade-escadas": IcoEscadas,
  "escadas": IcoEscadas,
};

/** Ícone de cada item de fábrica da conferência. */
export const ICONES_PASSO: Record<string, Icone> = {
  "medidas": IcoMedidas,
  "modulos_moveis": IcoMoveis,
  "centro_equipamentos": IcoCentro,
  "rodatampos_forras": IcoRt,
  "rasgos_rebaixo": IcoRasgos,
  "acessorios_bancada": IcoAcess,
  "tomadas": IcoTomadas,
  "equipamentos": IcoPlaca,
  "fotos_obra": IcoCamera,
  "acesso_obra": IcoPorta,
  "elevadores_escadas": IcoElevesc,
  "estacionamento": IcoP,
};

/** Ícone de cada tipo de equipamento de fábrica. */
export const ICONES_EQUIPAMENTO: Record<string, Icone> = {
  "lava-loica": IcoLavaloica,
  "placa": IcoPlaca,
  "placa-extra": IcoDomino,
  "exaustor-bancada": IcoExaustor,
  "torneira": IcoTorneira,
  "doseador": IcoDoseador,
  "triturador": IcoTriturador,
  "filtro-agua": IcoFiltro,
  "escorredor": IcoEscorredor,
  "maquina-loica": IcoMaquina,
  "forno-coluna": IcoForno,
  "tomada-bancada": IcoTomadab,
  "tomadas-forra": IcoTomadas,
  "tubo-gas-agua": IcoTubo,
  "janela-parapeito": IcoJanela,
  "lavatorio-wc": IcoLavatorio,
  "tanque": IcoTanque,
  "base-duche": IcoDuche,
  "lareira": IcoLareira,
  "acesso-obra": IcoPorta,
};
