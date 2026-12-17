// Passos do instalador. Nada de "onclick" no HTML: a política de segurança da janela bloqueia-os.
const $ = (id) => document.getElementById(id);
const PASSOS = ["boasVindas", "licenca", "opcoes", "instalando", "concluido", "erro"];

let passo = "boasVindas";
let idioma = "pt-BR";
let slide = 0;
let dica = 0;
let exe = "";
let detalhe = "";

const t = () => TEXTOS[idioma];
const tauri = () => window.__TAURI__;

function pintar() {
  const x = t();
  document.documentElement.lang = idioma;
  document.querySelectorAll("[data-t]").forEach((e) => (e.textContent = x[e.dataset.t]));

  const comSlides = passo === "boasVindas" || passo === "instalando" || passo === "concluido";
  $("apresentacao").hidden = !comSlides;
  for (const id of ["licenca", "opcoes", "erro"]) $(id).hidden = passo !== id;

  if (comSlides) {
    const [titulo, texto] = x.slides[slide];
    $("slideTitulo").textContent = passo === "concluido" ? x.concluido : titulo;
    $("slideTexto").textContent = passo === "concluido" ? titulo + ". " + texto : texto;
    const imagem = $("slideImagem");
    if (imagem.getAttribute("src") !== IMAGENS[slide]) imagem.src = IMAGENS[slide];
    imagem.alt = titulo;
    imagem.className = slide === 0 ? "logo" : "";
    $("pontos").replaceChildren(
      ...x.slides.map(([nome], i) => {
        const b = document.createElement("button");
        b.type = "button";
        b.setAttribute("aria-label", nome);
        b.setAttribute("aria-current", String(i === slide));
        b.addEventListener("click", () => {
          slide = i;
          pintar();
        });
        return b;
      }),
    );
  }

  $("dicaTexto").textContent = x.dicas[dica];
  $("progresso").hidden = passo !== "instalando";

  $("btnVoltar").hidden = passo !== "licenca" && passo !== "opcoes" && passo !== "erro";
  $("btnAvancar").hidden = passo === "instalando";
  $("btnAvancar").textContent = passo === "opcoes" ? x.instalar : passo === "concluido" ? x.abrir : passo === "erro" ? x.tentar : x.avancar;
  $("btnAvancar").disabled = passo === "licenca" && !$("aceite").checked;
  $("btnCancelar").hidden = passo === "instalando";
  $("btnCancelar").textContent = passo === "concluido" ? x.fechar : x.cancelar;
}

function ir(novo) {
  passo = novo;
  pintar();
}

function falhar(e) {
  detalhe = String(e);
  $("erroTexto").textContent = detalhe;
  ir("erro");
}

async function instalar() {
  ir("instalando");
  $("etapa").textContent = t().instalando;
  try {
    exe = await tauri().core.invoke("executar_instalacao", { destino: $("destino").value, atalhoDesktop: $("atalho").checked });
    ir("concluido");
    if ($("abrirNoFim").checked) await abrir();
  } catch (e) {
    falhar(e);
  }
}

async function abrir() {
  try {
    await tauri().core.invoke("abrir_aplicativo_instalado", { exePath: exe });
    await fechar();
  } catch (e) {
    falhar(e);
  }
}

const fechar = () => tauri().window.getCurrentWindow().close();

$("btnAvancar").addEventListener("click", () => {
  if (passo === "boasVindas") ir("licenca");
  else if (passo === "licenca") ir("opcoes");
  else if (passo === "opcoes" || passo === "erro") void instalar();
  else if (passo === "concluido") void abrir();
});
$("btnVoltar").addEventListener("click", () => ir(PASSOS[passo === "erro" ? 2 : PASSOS.indexOf(passo) - 1]));
$("btnCancelar").addEventListener("click", () => void fechar());
$("aceite").addEventListener("change", pintar);
$("idioma").addEventListener("change", (e) => {
  idioma = e.target.value;
  pintar();
});
$("btnCopiar").addEventListener("click", () => void navigator.clipboard.writeText(detalhe));
$("btnProcurar").addEventListener("click", async () => {
  $("btnProcurar").disabled = true;
  try {
    const escolhida = await tauri().core.invoke("escolher_pasta_instalacao", { inicial: $("destino").value });
    if (escolhida) $("destino").value = escolhida;
  } catch (e) {
    falhar(e);
  } finally {
    $("btnProcurar").disabled = false;
  }
});

async function iniciar() {
  // Idioma do sistema como ponto de partida.
  const sistema = navigator.language || "pt-BR";
  idioma = sistema === "pt-PT" ? "pt-PT" : sistema.startsWith("pt") ? "pt-BR" : sistema.startsWith("es") ? "es" : "en";
  $("idioma").value = idioma;
  pintar();
  setInterval(() => {
    slide = (slide + 1) % IMAGENS.length;
    dica = (dica + 1) % t().dicas.length;
    pintar();
  }, 8000);
  try {
    const info = await tauri().core.invoke("obter_info_instalador");
    $("versao").textContent = info.versao;
    $("destino").value = info.pastaPadrao;
    $("textoLicenca").textContent = await (await fetch("/license.txt")).text();
    await tauri().event.listen("progresso", ({ payload }) => {
      $("cheio").style.width = payload.porcentagem + "%";
      $("barra").setAttribute("aria-valuenow", payload.porcentagem);
      $("etapa").textContent = payload.porcentagem + "% · " + payload.etapa;
    });
  } catch (e) {
    falhar(e);
  }
}

void iniciar();
