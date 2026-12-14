// Criação de uma retificação. O nome é montado sozinho a partir do FO, cliente e dono.
import { useState } from "react";
import type { IdiomaApp, RespostaCoordenada } from "../tipos";
import type { NovaObraPayload } from "../api/tauri";
import { traduzir } from "../i18n";
import { limparFo, nomeAutomatico } from "../nomeObra";
import { BotaoGps, CampoFrentes, CampoMaterial, SeletorEspessura, SeletorTecnico, ajustarFrentes, type ListaTecnicos } from "./camposObra";
import { Modal, botaoPrimario, campo } from "./ui";

interface Props {
  aberto: boolean;
  idioma: IdiomaApp;
  tecnicos: ListaTecnicos;
  onFechar: () => void;
  onInterpretarCoordenadas: (entrada: string) => Promise<RespostaCoordenada>;
  onCriar: (payload: NovaObraPayload) => Promise<void>;
}

/** Data de hoje no fuso do computador, em AAAA-MM-DD. */
const hoje = () => new Date().toLocaleDateString("sv-SE");
/** "26C/": o ano com dois algarismos. */
const prefixoOrc = () => `${String(new Date().getFullYear()).slice(-2)}C/`;

function Rotulo({ para, children }: { para: string; children: string }) {
  return (
    <label htmlFor={para} className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
      {children}
    </label>
  );
}

export function NovaObraModal(props: Props) {
  return props.aberto ? <Formulario {...props} /> : null;
}

function Formulario({ idioma, tecnicos, onFechar, onInterpretarCoordenadas, onCriar }: Props) {
  const t = (k: string) => traduzir(idioma, k);
  const [v, setV] = useState<NovaObraPayload>(() => ({
    nome: "", ehPredio: false, fo: "", orc: prefixoOrc(), cliente: "", donoDaObra: "", telefone: "", telefoneDono: "",
    contato: "", material: "", espessura: "", frentes: "", instalacao: "", pormenores: "", dataVisita: hoje(),
    tecnico: "", morada: "", coordenadaOuLink: "",
  }));
  const [coord, setCoord] = useState<RespostaCoordenada | null>(null);
  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState("");
  const mudar = (parte: Partial<NovaObraPayload>) => setV((a) => ({ ...a, ...parte }));
  const nome = nomeAutomatico(v.fo, v.cliente, v.donoDaObra);

  async function validarLink(entrada: string) {
    setCoord(entrada.trim() ? await onInterpretarCoordenadas(entrada) : null);
  }

  async function enviar(e: React.FormEvent) {
    e.preventDefault();
    if (!nome) return;
    setSalvando(true);
    setErro("");
    try {
      // Só o prefixo do orçamento significa que não há orçamento.
      await onCriar({ ...v, nome, orc: v.orc.trim() === prefixoOrc() ? "" : v.orc, frentes: ajustarFrentes(v.frentes) });
      onFechar();
    } catch (falha) {
      setErro(String(falha));
    } finally {
      setSalvando(false);
    }
  }

  const texto = (id: string, rotulo: string, chave: "cliente" | "donoDaObra" | "telefone" | "telefoneDono" | "morada" | "orc", tipo = "text") => (
    <div>
      <Rotulo para={id}>{rotulo}</Rotulo>
      <input id={id} type={tipo} maxLength={200} value={v[chave]} onChange={(e) => mudar({ [chave]: e.target.value })} className={campo} />
    </div>
  );
  const tipologia = (predio: boolean, rotulo: string) => (
    <button
      type="button"
      aria-pressed={v.ehPredio === predio}
      onClick={() => mudar({ ehPredio: predio })}
      className={`cursor-pointer rounded-lg border px-3 py-2 text-xs font-semibold ${
        v.ehPredio === predio ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]" : "border-[var(--color-border)]"
      }`}
    >
      {rotulo}
    </button>
  );

  return (
    <Modal titulo={t("retificacao.nova")} fechar={t("comum.fechar")} onFechar={onFechar} largo>
      <form onSubmit={enviar} className="space-y-3">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-[1fr_auto]">
          <div>
            <Rotulo para="nova-nome">{t("campo.nome")}</Rotulo>
            <input id="nova-nome" disabled value={nome} placeholder={t("campo.nome_automatico")} className={`${campo} font-semibold disabled:opacity-70`} />
          </div>
          <fieldset>
            <legend className="mb-1 text-xs font-medium text-[var(--color-muted-foreground)]">{t("campo.tipologia")}</legend>
            <div className="flex gap-1.5">
              {tipologia(false, t("lista.tipo_obra"))}
              {tipologia(true, t("campo.predio"))}
            </div>
          </fieldset>
        </div>

        <div className="flex flex-wrap gap-3">
          <div className="w-28">
            <Rotulo para="nova-fo">{t("campo.fo")}</Rotulo>
            <input id="nova-fo" inputMode="numeric" value={v.fo} onChange={(e) => mudar({ fo: limparFo(e.target.value) })} className={campo} />
          </div>
          <div className="w-48">{texto("nova-orc", t("campo.orc"), "orc")}</div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          {texto("nova-cliente", t("campo.cliente"), "cliente")}
          {texto("nova-tel", t("campo.telefone"), "telefone", "tel")}
          {texto("nova-dono", t("campo.dono_obra"), "donoDaObra")}
          {texto("nova-tel-dono", t("campo.telefone_dono"), "telefoneDono", "tel")}
          <div className="sm:col-span-2">
            <Rotulo para="nova-material">{t("campo.material")}</Rotulo>
            <CampoMaterial id="nova-material" valor={v.material} onMudar={(material) => mudar({ material })} t={t} />
          </div>
          <div>
            <Rotulo para="nova-esp">{t("campo.espessura")}</Rotulo>
            <SeletorEspessura id="nova-esp" valor={v.espessura} onMudar={(espessura) => mudar({ espessura })} />
          </div>
          <div>
            <Rotulo para="nova-frentes">{`${t("campo.frentes")} (cm)`}</Rotulo>
            <CampoFrentes id="nova-frentes" valor={v.frentes} onMudar={(frentes) => mudar({ frentes })} t={t} />
          </div>
          <div>
            <Rotulo para="nova-data">{t("campo.data_visita")}</Rotulo>
            <input id="nova-data" type="date" value={v.dataVisita} onChange={(e) => mudar({ dataVisita: e.target.value })} className={campo} />
          </div>
          <div>
            <Rotulo para="nova-tec">{t("campo.tecnico")}</Rotulo>
            <SeletorTecnico id="nova-tec" valor={v.tecnico} onMudar={(tecnico) => mudar({ tecnico })} tecnicos={tecnicos} t={t} />
          </div>
        </div>

        {texto("nova-morada", t("campo.morada"), "morada")}

        <div className="space-y-1.5">
          <Rotulo para="nova-coord">{t("localizacao.colar_link")}</Rotulo>
          <div className="flex items-start gap-2">
            <input
              id="nova-coord"
              value={v.coordenadaOuLink}
              onChange={(e) => mudar({ coordenadaOuLink: e.target.value })}
              onBlur={() => void validarLink(v.coordenadaOuLink)}
              placeholder="https://coordenadas.arqueirover.de/?c=38.768120,-9.165940"
              className={`${campo} min-w-0 flex-1`}
            />
            <BotaoGps
              t={t}
              onPosicao={(c) => {
                mudar({ coordenadaOuLink: c });
                void validarLink(c);
              }}
            />
          </div>
          {coord?.linkCanonico && <p className="text-xs text-[var(--status-ok-fg)]">{coord.linkCanonico}</p>}
          {coord?.aviso && <p className="text-xs font-semibold text-[var(--status-warn-fg)]">{coord.aviso}</p>}
        </div>

        <div>
          <Rotulo para="nova-porm">{t("campo.pormenores")}</Rotulo>
          <textarea id="nova-porm" rows={2} value={v.pormenores} onChange={(e) => mudar({ pormenores: e.target.value })} className={campo} />
        </div>

        {erro && <p role="alert" className="text-sm font-semibold text-[var(--status-err-fg)]">{erro}</p>}
        <div className="flex items-center justify-end gap-2">
          <button type="button" onClick={onFechar} className="cursor-pointer rounded-lg border border-[var(--color-border)] px-4 py-2 text-xs font-semibold">
            {t("comum.cancelar")}
          </button>
          <button type="submit" disabled={salvando || !nome} className={botaoPrimario}>
            {t("comum.confirmar")}
          </button>
        </div>
      </form>
    </Modal>
  );
}
