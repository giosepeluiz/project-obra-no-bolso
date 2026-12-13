import { useState } from "react";
import { X } from "lucide-react";
import type { IdiomaApp, RespostaCoordenada } from "../tipos";
import type { NovaObraPayload } from "../api/tauri";
import { traduzir } from "../i18n";

interface Props {
  aberto: boolean;
  idioma: IdiomaApp;
  onFechar: () => void;
  onInterpretarCoordenadas: (entrada: string) => Promise<RespostaCoordenada>;
  onCriar: (payload: NovaObraPayload) => Promise<void>;
}

export function NovaObraModal({
  aberto,
  idioma,
  onFechar,
  onInterpretarCoordenadas,
  onCriar,
}: Props) {
  const [nome, setNome] = useState("");
  const [ehPredio, setEhPredio] = useState(false);
  const [fo, setFo] = useState("");
  const [orc, setOrc] = useState("");
  const [cliente, setCliente] = useState("");
  const [donoDaObra, setDonoDaObra] = useState("");
  const [telefone, setTelefone] = useState("");
  const [contato, setContato] = useState("");
  const [material, setMaterial] = useState("");
  const [espessura, setEspessura] = useState("");
  const [frentes, setFrentes] = useState("");
  const [instalacao, setInstalacao] = useState("");
  const [pormenores, setPormenores] = useState("");
  const [dataVisita, setDataVisita] = useState("");
  const [tecnico, setTecnico] = useState("");
  const [morada, setMorada] = useState("");
  const [coordenadaOuLink, setCoordenadaOuLink] = useState("");
  const [coordPreview, setCoordPreview] = useState<RespostaCoordenada | null>(null);
  const [salvando, setSalvando] = useState(false);

  if (!aberto) return null;
  const t = (k: string) => traduzir(idioma, k);

  async function validarLink() {
    if (!coordenadaOuLink.trim()) {
      setCoordPreview(null);
      return;
    }
    const r = await onInterpretarCoordenadas(coordenadaOuLink);
    setCoordPreview(r);
  }

  async function enviar(e: React.FormEvent) {
    e.preventDefault();
    if (!nome.trim()) return;
    setSalvando(true);
    try {
      await onCriar({
        nome,
        ehPredio,
        fo,
        orc,
        cliente,
        donoDaObra,
        telefone,
        contato,
        material,
        espessura,
        frentes,
        instalacao,
        pormenores,
        dataVisita,
        tecnico,
        morada,
        coordenadaOuLink,
      });
      setNome("");
      setFo("");
      setCliente("");
      setCoordenadaOuLink("");
      setCoordPreview(null);
      onFechar();
    } finally {
      setSalvando(false);
    }
  }

  const camposExtras: [string, string, (v: string) => void, string][] = [
    ["nova-fo", t("campo.fo"), setFo, fo],
    ["nova-orc", t("campo.orc"), setOrc, orc],
    ["nova-cliente", t("campo.cliente"), setCliente, cliente],
    ["nova-dono", t("campo.dono_obra"), setDonoDaObra, donoDaObra],
    ["nova-tel", t("campo.telefone"), setTelefone, telefone],
    ["nova-contato", t("campo.contato"), setContato, contato],
    ["nova-material", t("campo.material"), setMaterial, material],
    ["nova-esp", t("campo.espessura"), setEspessura, espessura],
    ["nova-frentes", t("campo.frentes"), setFrentes, frentes],
    ["nova-inst", t("campo.instalacao"), setInstalacao, instalacao],
    ["nova-data", t("campo.data_visita"), setDataVisita, dataVisita],
    ["nova-tec", t("campo.tecnico"), setTecnico, tecnico],
  ];

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="titulo-nova-obra"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
    >
      <form
        onSubmit={enviar}
        className="flex max-h-[88vh] w-full max-w-2xl flex-col overflow-hidden rounded-xl border border-[var(--color-border)] bg-[var(--color-surface)] shadow-xl"
      >
        <div className="flex items-center justify-between border-b border-[var(--color-border)] px-5 py-4">
          <h2 id="titulo-nova-obra" className="text-lg font-bold">
            {t("retificacao.nova")}
          </h2>
          <button
            type="button"
            onClick={onFechar}
            aria-label={t("comum.fechar")}
            className="rounded-md p-2 text-[var(--color-muted-foreground)]"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto p-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div className="sm:col-span-2">
              <label htmlFor="nova-nome" className="mb-1 block text-xs font-semibold">
                {t("campo.nome")} *
              </label>
              <input
                id="nova-nome"
                required
                value={nome}
                onChange={(e) => setNome(e.target.value)}
                className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
              />
            </div>
            <div>
              <span className="mb-1 block text-xs font-semibold">{t("retificacao.titulo")}</span>
              <div className="grid grid-cols-2 gap-1.5">
                <button
                  type="button"
                  onClick={() => setEhPredio(false)}
                  className={`rounded-md border px-2 py-2 text-xs font-semibold ${
                    !ehPredio
                      ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                      : "border-[var(--color-border)]"
                  }`}
                >
                  {t("lista.tipo_obra")}
                </button>
                <button
                  type="button"
                  onClick={() => setEhPredio(true)}
                  className={`rounded-md border px-2 py-2 text-xs font-semibold ${
                    ehPredio
                      ? "border-[var(--color-primary)] bg-[var(--status-info-bg)] text-[var(--color-primary)]"
                      : "border-[var(--color-border)]"
                  }`}
                >
                  {t("lista.tipo_predio")}
                </button>
              </div>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            {camposExtras.map(([id, rotulo, setter, val]) => (
              <div key={id}>
                <label htmlFor={id} className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
                  {rotulo}
                </label>
                <input
                  id={id}
                  value={val}
                  onChange={(e) => setter(e.target.value)}
                  className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
                />
              </div>
            ))}
          </div>

          <div>
            <label htmlFor="nova-morada" className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
              {t("campo.morada")}
            </label>
            <input
              id="nova-morada"
              value={morada}
              onChange={(e) => setMorada(e.target.value)}
              className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
            />
          </div>

          <div>
            <label htmlFor="nova-coord" className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
              {t("localizacao.colar_link")}
            </label>
            <input
              id="nova-coord"
              value={coordenadaOuLink}
              onChange={(e) => setCoordenadaOuLink(e.target.value)}
              onBlur={validarLink}
              placeholder="https://coordenadas.arqueirover.de/?c=38.768120,-9.165940"
              className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
            />
            {coordPreview?.linkCanonico && (
              <p className="mt-1 text-xs text-[var(--status-ok-fg)]">
                {coordPreview.linkCanonico}
              </p>
            )}
            {coordPreview?.aviso && (
              <p className="mt-1 text-xs font-semibold text-[var(--status-warn-fg)]">
                {coordPreview.aviso}
              </p>
            )}
          </div>

          <div>
            <label htmlFor="nova-porm" className="mb-1 block text-xs font-medium text-[var(--color-muted-foreground)]">
              {t("campo.pormenores")}
            </label>
            <textarea
              id="nova-porm"
              rows={2}
              value={pormenores}
              onChange={(e) => setPormenores(e.target.value)}
              className="w-full rounded-md border border-[var(--color-border)] bg-[var(--color-surface)] px-3 py-2 text-sm"
            />
          </div>
        </div>

        <div className="flex justify-end gap-2 border-t border-[var(--color-border)] px-5 py-3">
          <button
            type="button"
            onClick={onFechar}
            className="rounded-md border border-[var(--color-border)] px-4 py-2 text-xs font-semibold"
          >
            {t("comum.cancelar")}
          </button>
          <button
            type="submit"
            disabled={salvando || !nome.trim()}
            className="rounded-md bg-[var(--color-primary)] px-4 py-2 text-xs font-semibold text-[var(--color-on-primary)] disabled:opacity-50"
          >
            {t("comum.confirmar")}
          </button>
        </div>
      </form>
    </div>
  );
}
