import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState, type FormEvent } from "react";
import { Pencil, Plus, Power, Truck, X } from "lucide-react";

import { LoadingOverlay } from "@/components/ui/spinner";
import { getStoredToken } from "@/lib/auth";
import { formatCurrency } from "@/lib/format";
import {
  activateShippingCity,
  createShippingCity,
  deactivateShippingCity,
  getAdminShippingCities,
  getShippingConfig,
  updateAdminShippingConfig,
  updateShippingCity,
  type ShippingCityDto,
} from "@/services/shippingService";

export const Route = createFileRoute("/admin/frete")({
  head: () => ({ meta: [{ title: "Frete e Cidades — MARÉ" }] }),
  component: AdminFrete,
});

const errorMessage = (error: unknown, fallback: string): string =>
  error instanceof Error && error.message.trim().length > 0 ? error.message : fallback;

/** Converte "7,00" / "7.00" / "R$ 7,00" em centavos. Retorna `null` quando inválido. */
const parseFeeToCents = (value: string): number | null => {
  const cleaned = value.replace(/R\$/gi, "").replace(/\s/g, "").trim();

  if (cleaned.length === 0) return null;

  const normalized = cleaned.includes(",")
    ? cleaned.replace(/\./g, "").replace(",", ".")
    : cleaned;

  const parsed = Number(normalized);

  if (!Number.isFinite(parsed) || parsed < 0) return null;

  return Math.round(parsed * 100);
};

const feeToInputValue = (feeCents: number): string =>
  (feeCents / 100).toFixed(2).replace(".", ",");

const sortByCityName = (cities: ShippingCityDto[]): ShippingCityDto[] =>
  [...cities].sort((a, b) => a.cityName.localeCompare(b.cityName, "pt-BR"));

const normalizeState = (value: string): string => value.trim().toUpperCase();

const DEFAULT_SHIPPING_CONFIG = { freeShippingEnabled: true, freeShippingMinCents: 19999 };

const isValidState = (value: string): boolean => /^[A-Z]{2}$/.test(value);

function AdminFrete() {
  const [cities, setCities] = useState<ShippingCityDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const [cityName, setCityName] = useState("");
  const [state, setState] = useState("");
  const [fee, setFee] = useState("");
  const [creating, setCreating] = useState(false);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [editCityName, setEditCityName] = useState("");
  const [editState, setEditState] = useState("");
  const [editFee, setEditFee] = useState("");
  const [savingEdit, setSavingEdit] = useState(false);

  const [configLoading, setConfigLoading] = useState(true);
  const [freeShippingEnabled, setFreeShippingEnabled] = useState(
    DEFAULT_SHIPPING_CONFIG.freeShippingEnabled
  );
  const [freeShippingMin, setFreeShippingMin] = useState(
    feeToInputValue(DEFAULT_SHIPPING_CONFIG.freeShippingMinCents)
  );
  const [savingConfig, setSavingConfig] = useState(false);

  const requireToken = (): string | null => {
    const token = getStoredToken();

    if (!token) {
      setError("Sua sessão expirou. Faça login novamente para gerir o frete.");
      return null;
    }

    return token;
  };

  useEffect(() => {
    let cancelled = false;

    const load = async () => {
      const token = getStoredToken();

      if (!token) {
        if (!cancelled) {
          setError("Sua sessão expirou. Faça login novamente para gerir o frete.");
          setLoading(false);
          setConfigLoading(false);
        }
        return;
      }

      try {
        const data = await getAdminShippingCities(token);
        if (!cancelled) setCities(sortByCityName(data));
      } catch (err) {
        if (!cancelled) {
          setError(errorMessage(err, "Não foi possível carregar as cidades atendidas."));
        }
      } finally {
        if (!cancelled) setLoading(false);
      }

      try {
        const config = await getShippingConfig().catch(() => DEFAULT_SHIPPING_CONFIG);
        if (!cancelled) {
          setFreeShippingEnabled(config.freeShippingEnabled);
          setFreeShippingMin(feeToInputValue(config.freeShippingMinCents));
        }
      } catch {
        if (!cancelled) {
          setFreeShippingEnabled(DEFAULT_SHIPPING_CONFIG.freeShippingEnabled);
          setFreeShippingMin(feeToInputValue(DEFAULT_SHIPPING_CONFIG.freeShippingMinCents));
        }
      } finally {
        if (!cancelled) setConfigLoading(false);
      }
    };

    void load();

    return () => {
      cancelled = true;
    };
  }, []);

  const handleSaveConfig = async () => {
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const freeShippingMinCents = parseFeeToCents(freeShippingMin);

    if (freeShippingMinCents === null) {
      setError("Informe um valor mínimo válido em reais (ex.: 199,99).");
      return;
    }

    setSavingConfig(true);

    try {
      const updated = await updateAdminShippingConfig(
        { freeShippingEnabled, freeShippingMinCents },
        token
      );
      const saved = updated ?? { freeShippingEnabled, freeShippingMinCents };

      setFreeShippingEnabled(saved.freeShippingEnabled);
      setFreeShippingMin(feeToInputValue(saved.freeShippingMinCents));
      setFeedback("Configuração de frete grátis salva com sucesso.");
    } catch (err) {
      setError(errorMessage(err, "Não foi possível salvar a configuração de frete grátis."));
    } finally {
      setSavingConfig(false);
    }
  };

  const handleCreate = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const finalCityName = cityName.trim();
    const finalState = normalizeState(state);
    const feeCents = parseFeeToCents(fee);

    if (finalCityName.length === 0) {
      setError("Informe a cidade.");
      return;
    }

    if (!isValidState(finalState)) {
      setError("Informe a UF com 2 letras (ex.: AL).");
      return;
    }

    if (feeCents === null) {
      setError("Informe uma taxa válida em reais (ex.: 7,00).");
      return;
    }

    setCreating(true);

    try {
      const created = await createShippingCity(
        { cityName: finalCityName, state: finalState, feeCents },
        token
      );
      setCities((prev) =>
        sortByCityName([...prev.filter((item) => item.id !== created.id), created])
      );
      setCityName("");
      setState("");
      setFee("");
      setFeedback(`Cidade "${created.cityName} - ${created.state}" adicionada com sucesso.`);
    } catch (err) {
      setError(errorMessage(err, "Não foi possível criar a cidade atendida."));
    } finally {
      setCreating(false);
    }
  };

  const startEdit = (city: ShippingCityDto) => {
    setEditingId(city.id);
    setEditCityName(city.cityName);
    setEditState(city.state);
    setEditFee(feeToInputValue(city.feeCents));
    setError(null);
    setFeedback(null);
  };

  const cancelEdit = () => {
    setEditingId(null);
    setEditCityName("");
    setEditState("");
    setEditFee("");
  };

  const handleUpdate = async () => {
    if (!editingId) return;

    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const finalCityName = editCityName.trim();
    const finalState = normalizeState(editState);
    const feeCents = parseFeeToCents(editFee);

    if (finalCityName.length === 0 || !isValidState(finalState) || feeCents === null) {
      setError("Informe a cidade, a UF (2 letras) e uma taxa válida para atualizar.");
      return;
    }

    setSavingEdit(true);

    try {
      await updateShippingCity(editingId, { cityName: finalCityName, state: finalState, feeCents }, token);
      setCities((prev) =>
        sortByCityName(
          prev.map((city) =>
            city.id === editingId
              ? { ...city, cityName: finalCityName, state: finalState, feeCents }
              : city
          )
        )
      );
      setFeedback(`Cidade "${finalCityName} - ${finalState}" atualizada com sucesso.`);
      cancelEdit();
    } catch (err) {
      setError(errorMessage(err, "Não foi possível atualizar a cidade atendida."));
    } finally {
      setSavingEdit(false);
    }
  };

  const handleToggle = async (city: ShippingCityDto) => {
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    setBusyId(city.id);

    try {
      if (city.isActive) {
        await deactivateShippingCity(city.id, token);
      } else {
        await activateShippingCity(city.id, token);
      }

      setCities((prev) =>
        prev.map((item) => (item.id === city.id ? { ...item, isActive: !city.isActive } : item))
      );
      setFeedback(
        `Cidade "${city.cityName} - ${city.state}" ${city.isActive ? "desativada" : "ativada"} com sucesso.`
      );
    } catch (err) {
      setError(
        errorMessage(
          err,
          `Não foi possível ${city.isActive ? "desativar" : "ativar"} a cidade atendida.`
        )
      );
    } finally {
      setBusyId(null);
    }
  };

  const isBusy = creating || savingEdit || busyId !== null || savingConfig;

  return (
    <div className="p-4 sm:p-6 lg:p-8">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-2 text-3xl font-bold text-slate-800">
            <Truck className="size-7 text-yellow-600" /> Frete e Cidades
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {cities.length} cidade{cities.length === 1 ? "" : "s"} atendida
            {cities.length === 1 ? "" : "s"} · taxa fixa por cidade (R$). Cidades inativas deixam de
            receber entregas no checkout.
          </p>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="mb-5 rounded-md border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700"
        >
          {error}
        </div>
      )}

      {feedback && (
        <div
          role="status"
          className="mb-5 rounded-md border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700"
        >
          {feedback}
        </div>
      )}

      <section className="mb-8 rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="mb-4 flex items-center gap-2 text-lg font-semibold text-slate-800">
          <Truck className="size-4 text-yellow-600" /> Frete grátis
        </h2>

        {configLoading ? (
          <p className="text-sm font-medium text-slate-500">
            A carregar configuração de frete grátis...
          </p>
        ) : (
          <div className="grid gap-4 sm:grid-cols-3 sm:items-end">
            <div className="flex items-center gap-3 sm:col-span-1">
              <input
                id="frete-gratis-ativo"
                type="checkbox"
                checked={freeShippingEnabled}
                onChange={(event) => setFreeShippingEnabled(event.target.checked)}
                className="size-4 rounded border-slate-300"
              />
              <label htmlFor="frete-gratis-ativo" className="text-sm font-medium text-slate-700">
                Ativar frete grátis automático
              </label>
            </div>

            <div>
              <label htmlFor="frete-gratis-minimo" className="block text-sm font-medium text-slate-700">
                Valor mínimo (R$)
              </label>
              <input
                id="frete-gratis-minimo"
                type="text"
                inputMode="decimal"
                value={freeShippingMin}
                onChange={(event) => setFreeShippingMin(event.target.value)}
                placeholder="199,99"
                className="mt-1 block w-full rounded-md border border-slate-300 p-2"
              />
            </div>

            <div>
              <button
                type="button"
                onClick={() => void handleSaveConfig()}
                disabled={isBusy}
                className="inline-flex items-center gap-2 rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-50"
              >
                Salvar frete grátis
              </button>
            </div>

            <p className="text-xs text-slate-500 sm:col-span-3">
              Quando ativo, o frete é grátis para pedidos com subtotal acima de{" "}
              {formatCurrency((parseFeeToCents(freeShippingMin) ?? 0) / 100)}.
            </p>
          </div>
        )}
      </section>

      <section className="mb-8 rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
        <h2 className="mb-4 flex items-center gap-2 text-lg font-semibold text-slate-800">
          <Plus className="size-4 text-yellow-600" /> Nova cidade atendida
        </h2>

        <form onSubmit={handleCreate} className="grid gap-4 sm:grid-cols-3">
          <div>
            <label htmlFor="frete-cidade" className="block text-sm font-medium text-slate-700">
              Cidade
            </label>
            <input
              id="frete-cidade"
              type="text"
              value={cityName}
              onChange={(event) => setCityName(event.target.value)}
              placeholder="Maceió"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div>
            <label htmlFor="frete-uf" className="block text-sm font-medium text-slate-700">
              UF
            </label>
            <input
              id="frete-uf"
              type="text"
              value={state}
              maxLength={2}
              onChange={(event) => setState(normalizeState(event.target.value))}
              placeholder="AL"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2 uppercase"
            />
          </div>

          <div>
            <label htmlFor="frete-taxa" className="block text-sm font-medium text-slate-700">
              Taxa (R$)
            </label>
            <input
              id="frete-taxa"
              type="text"
              inputMode="decimal"
              value={fee}
              onChange={(event) => setFee(event.target.value)}
              placeholder="7,00"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div className="sm:col-span-3">
            <button
              type="submit"
              disabled={isBusy}
              className="inline-flex items-center gap-2 rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-50"
            >
              <Plus className="size-4" /> Adicionar cidade
            </button>
          </div>
        </form>
      </section>

      <section className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
        {loading ? (
          <p className="p-6 text-sm font-medium text-slate-500">A carregar cidades atendidas...</p>
        ) : cities.length === 0 ? (
          <p className="p-6 text-sm text-slate-500">
            Nenhuma cidade atendida cadastrada. Adicione a primeira acima.
          </p>
        ) : (
          <table aria-label="Cidades atendidas" className="min-w-full divide-y divide-gray-200">
            <thead className="bg-gray-50">
              <tr>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Cidade
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  UF
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Taxa fixa
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Status
                </th>
                <th className="px-6 py-3 text-right text-xs font-medium uppercase tracking-wider text-gray-500">
                  Ações
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200 bg-white">
              {cities.map((city) => {
                const isEditing = editingId === city.id;

                return (
                  <tr key={city.id}>
                    <td className="px-6 py-4 text-sm font-medium text-slate-800">
                      {isEditing ? (
                        <input
                          aria-label={`Cidade de ${city.cityName}`}
                          type="text"
                          value={editCityName}
                          onChange={(event) => setEditCityName(event.target.value)}
                          className="w-full rounded-md border border-slate-300 p-2 text-sm"
                        />
                      ) : (
                        city.cityName
                      )}
                    </td>
                    <td className="px-6 py-4 text-sm text-slate-600">
                      {isEditing ? (
                        <input
                          aria-label={`UF de ${city.cityName}`}
                          type="text"
                          value={editState}
                          maxLength={2}
                          onChange={(event) => setEditState(normalizeState(event.target.value))}
                          className="w-16 rounded-md border border-slate-300 p-2 text-sm uppercase"
                        />
                      ) : (
                        <code className="rounded bg-slate-100 px-2 py-1 text-xs">{city.state}</code>
                      )}
                    </td>
                    <td className="px-6 py-4 text-sm text-slate-600">
                      {isEditing ? (
                        <input
                          aria-label={`Taxa de ${city.cityName}`}
                          type="text"
                          inputMode="decimal"
                          value={editFee}
                          onChange={(event) => setEditFee(event.target.value)}
                          className="w-28 rounded-md border border-slate-300 p-2 text-sm"
                        />
                      ) : (
                        formatCurrency(city.feeCents / 100)
                      )}
                    </td>
                    <td className="px-6 py-4 text-sm">
                      <span
                        className={
                          city.isActive
                            ? "rounded-full bg-emerald-100 px-3 py-1 text-xs font-semibold text-emerald-700"
                            : "rounded-full bg-slate-200 px-3 py-1 text-xs font-semibold text-slate-600"
                        }
                      >
                        {city.isActive ? "Ativa" : "Inativa"}
                      </span>
                    </td>
                    <td className="px-6 py-4 text-right text-sm">
                      {isEditing ? (
                        <div className="flex justify-end gap-2">
                          <button
                            type="button"
                            onClick={() => void handleUpdate()}
                            disabled={isBusy}
                            className="rounded-md bg-slate-900 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                          >
                            Salvar
                          </button>
                          <button
                            type="button"
                            onClick={cancelEdit}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <X className="size-3" /> Cancelar
                          </button>
                        </div>
                      ) : (
                        <div className="flex justify-end gap-2">
                          <button
                            type="button"
                            aria-label={`Editar ${city.cityName}`}
                            onClick={() => startEdit(city)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Pencil className="size-3" /> Editar
                          </button>
                          <button
                            type="button"
                            aria-label={`${city.isActive ? "Desativar" : "Ativar"} ${city.cityName}`}
                            onClick={() => void handleToggle(city)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Power className="size-3" />
                            {city.isActive ? "Desativar" : "Ativar"}
                          </button>
                        </div>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        )}
      </section>

      <LoadingOverlay show={loading || configLoading || isBusy} />
    </div>
  );
}
