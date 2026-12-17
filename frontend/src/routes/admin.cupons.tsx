import { createFileRoute } from "@tanstack/react-router";
import { Fragment, useEffect, useState, type FormEvent } from "react";
import { Pencil, Plus, Power, Tag, X } from "lucide-react";

import { LoadingOverlay } from "@/components/ui/spinner";
import { getStoredToken } from "@/lib/auth";
import { formatCurrency } from "@/lib/format";
import {
  activateAdminCoupon,
  createAdminCoupon,
  deactivateAdminCoupon,
  getAdminCoupons,
  updateAdminCoupon,
  type CouponDto,
  type CouponPayload,
  type DiscountType,
} from "@/services/couponService";

export const Route = createFileRoute("/admin/cupons")({
  head: () => ({ meta: [{ title: "Cupons de desconto — MARÉ" }] }),
  component: AdminCupons,
});

const errorMessage = (error: unknown, fallback: string): string =>
  error instanceof Error && error.message.trim().length > 0 ? error.message : fallback;

const normalizeCode = (value: string): string => value.trim().toUpperCase();

/** Converte "10,00" / "10.00" / "R$ 10,00" em centavos. Retorna `null` quando inválido. */
const parseMoneyToCents = (value: string): number | null => {
  const cleaned = value.replace(/R\$/gi, "").replace(/\s/g, "").trim();

  if (cleaned.length === 0) return null;

  const normalized = cleaned.includes(",")
    ? cleaned.replace(/\./g, "").replace(",", ".")
    : cleaned;

  const parsed = Number(normalized);

  if (!Number.isFinite(parsed) || parsed < 0) return null;

  return Math.round(parsed * 100);
};

const centsToInputValue = (cents: number): string => (cents / 100).toFixed(2).replace(".", ",");

const parsePercentage = (value: string): number | null => {
  const cleaned = value.replace(/%/g, "").replace(/\s/g, "").replace(",", ".").trim();

  if (cleaned.length === 0) return null;

  const parsed = Number(cleaned);

  if (!Number.isInteger(parsed) || parsed < 1 || parsed > 100) return null;

  return parsed;
};

const parsePositiveInt = (value: string): number | null => {
  const cleaned = value.trim();

  if (!/^\d+$/.test(cleaned)) return null;

  const parsed = Number(cleaned);

  if (!Number.isSafeInteger(parsed) || parsed < 1) return null;

  return parsed;
};

const toDateTimeInputValue = (value: string | null): string => {
  if (!value) return "";

  return value.slice(0, 16);
};

const toExpiresAtPayload = (value: string): string | null => {
  const trimmed = value.trim();

  if (trimmed.length === 0) return null;

  return /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(trimmed) ? `${trimmed}:00` : trimmed;
};

const formatExpiresAt = (value: string | null): string => {
  if (!value) return "Sem validade";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return value;

  return new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" }).format(date);
};

const discountTypeLabel = (type: DiscountType): string =>
  type === "PERCENTAGE" ? "Porcentagem" : "Valor fixo";

const formatDiscount = (coupon: CouponDto): string =>
  coupon.discountType === "PERCENTAGE"
    ? `${coupon.discountValue}%`
    : formatCurrency(coupon.discountValue / 100);

const buildPayload = (
  fields: {
    code: string;
    discountType: DiscountType;
    value: string;
    firstPurchaseOnly: boolean;
    minOrder: string;
    maxUses: string;
    expiresAt: string;
    isActive: boolean;
  }
): { payload: CouponPayload } | { error: string } => {
  const code = normalizeCode(fields.code);

  if (code.length === 0) return { error: "Informe o código do cupom." };
  if (code.length > 50) return { error: "O código do cupom deve ter no máximo 50 caracteres." };

  let discountValue: number | null;

  if (fields.discountType === "PERCENTAGE") {
    discountValue = parsePercentage(fields.value);
    if (discountValue === null) {
      return { error: "Informe um percentual inteiro entre 1 e 100." };
    }
  } else {
    discountValue = parseMoneyToCents(fields.value);
    if (discountValue === null || discountValue <= 0) {
      return { error: "Informe um valor de desconto válido em reais (ex.: 10,00)." };
    }
  }

  const minOrderTrimmed = fields.minOrder.trim();
  const minOrderCents = minOrderTrimmed.length === 0 ? 0 : parseMoneyToCents(minOrderTrimmed);

  if (minOrderCents === null) {
    return { error: "Informe um valor mínimo válido em reais (ex.: 100,00)." };
  }

  const maxUsesTrimmed = fields.maxUses.trim();
  const maxUses = maxUsesTrimmed.length === 0 ? null : parsePositiveInt(maxUsesTrimmed);

  if (maxUsesTrimmed.length > 0 && maxUses === null) {
    return { error: "Informe um limite de usos inteiro maior que zero." };
  }

  return {
    payload: {
      code,
      discountType: fields.discountType,
      discountValue,
      firstPurchaseOnly: fields.firstPurchaseOnly,
      minOrderCents,
      maxUses,
      expiresAt: toExpiresAtPayload(fields.expiresAt),
      isActive: fields.isActive,
    },
  };
};

function AdminCupons() {
  const [coupons, setCoupons] = useState<CouponDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const [code, setCode] = useState("");
  const [discountType, setDiscountType] = useState<DiscountType>("PERCENTAGE");
  const [value, setValue] = useState("");
  const [firstPurchaseOnly, setFirstPurchaseOnly] = useState(false);
  const [minOrder, setMinOrder] = useState("");
  const [maxUses, setMaxUses] = useState("");
  const [expiresAt, setExpiresAt] = useState("");
  const [isActive, setIsActive] = useState(true);
  const [creating, setCreating] = useState(false);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [editCode, setEditCode] = useState("");
  const [editDiscountType, setEditDiscountType] = useState<DiscountType>("PERCENTAGE");
  const [editValue, setEditValue] = useState("");
  const [editFirstPurchaseOnly, setEditFirstPurchaseOnly] = useState(false);
  const [editMinOrder, setEditMinOrder] = useState("");
  const [editMaxUses, setEditMaxUses] = useState("");
  const [editExpiresAt, setEditExpiresAt] = useState("");
  const [editIsActive, setEditIsActive] = useState(true);
  const [savingEdit, setSavingEdit] = useState(false);

  const requireToken = (): string | null => {
    const token = getStoredToken();

    if (!token) {
      setError("Sua sessão expirou. Faça login novamente para gerir os cupons.");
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
          setError("Sua sessão expirou. Faça login novamente para gerir os cupons.");
          setLoading(false);
        }
        return;
      }

      try {
        const data = await getAdminCoupons(token);
        if (!cancelled) setCoupons(data);
      } catch (err) {
        if (!cancelled) {
          setError(errorMessage(err, "Não foi possível carregar os cupons."));
        }
      } finally {
        if (!cancelled) setLoading(false);
      }
    };

    void load();

    return () => {
      cancelled = true;
    };
  }, []);

  const resetCreateForm = () => {
    setCode("");
    setDiscountType("PERCENTAGE");
    setValue("");
    setFirstPurchaseOnly(false);
    setMinOrder("");
    setMaxUses("");
    setExpiresAt("");
    setIsActive(true);
  };

  const handleCreate = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const result = buildPayload({
      code,
      discountType,
      value,
      firstPurchaseOnly,
      minOrder,
      maxUses,
      expiresAt,
      isActive,
    });

    if ("error" in result) {
      setError(result.error);
      return;
    }

    setCreating(true);

    try {
      const created = await createAdminCoupon(result.payload, token);
      setCoupons((prev) => [created, ...prev.filter((item) => item.id !== created.id)]);
      resetCreateForm();
      setFeedback(`Cupom "${created.code}" criado com sucesso.`);
    } catch (err) {
      setError(errorMessage(err, "Não foi possível criar o cupom."));
    } finally {
      setCreating(false);
    }
  };

  const startEdit = (coupon: CouponDto) => {
    setEditingId(coupon.id);
    setEditCode(coupon.code);
    setEditDiscountType(coupon.discountType);
    setEditValue(
      coupon.discountType === "PERCENTAGE"
        ? String(coupon.discountValue)
        : centsToInputValue(coupon.discountValue)
    );
    setEditFirstPurchaseOnly(Boolean(coupon.firstPurchaseOnly));
    setEditMinOrder(centsToInputValue(coupon.minOrderCents ?? 0));
    setEditMaxUses(coupon.maxUses != null ? String(coupon.maxUses) : "");
    setEditExpiresAt(toDateTimeInputValue(coupon.expiresAt));
    setEditIsActive(Boolean(coupon.isActive));
    setError(null);
    setFeedback(null);
  };

  const cancelEdit = () => {
    setEditingId(null);
    setEditCode("");
    setEditDiscountType("PERCENTAGE");
    setEditValue("");
    setEditFirstPurchaseOnly(false);
    setEditMinOrder("");
    setEditMaxUses("");
    setEditExpiresAt("");
    setEditIsActive(true);
  };

  const handleUpdate = async () => {
    if (!editingId) return;

    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    const result = buildPayload({
      code: editCode,
      discountType: editDiscountType,
      value: editValue,
      firstPurchaseOnly: editFirstPurchaseOnly,
      minOrder: editMinOrder,
      maxUses: editMaxUses,
      expiresAt: editExpiresAt,
      isActive: editIsActive,
    });

    if ("error" in result) {
      setError(result.error);
      return;
    }

    setSavingEdit(true);

    try {
      const updated = await updateAdminCoupon(editingId, result.payload, token);
      const saved: CouponDto = {
        ...updated,
        ...result.payload,
        id: editingId,
        currentUses: updated?.currentUses ?? 0,
        createdAt: updated?.createdAt ?? "",
      };

      setCoupons((prev) => prev.map((item) => (item.id === editingId ? saved : item)));
      setFeedback(`Cupom "${saved.code}" atualizado com sucesso.`);
      cancelEdit();
    } catch (err) {
      setError(errorMessage(err, "Não foi possível atualizar o cupom."));
    } finally {
      setSavingEdit(false);
    }
  };

  const handleToggle = async (coupon: CouponDto) => {
    setError(null);
    setFeedback(null);

    const token = requireToken();
    if (!token) return;

    setBusyId(coupon.id);

    try {
      if (coupon.isActive) {
        await deactivateAdminCoupon(coupon.id, token);
      } else {
        await activateAdminCoupon(coupon.id, token);
      }

      setCoupons((prev) =>
        prev.map((item) => (item.id === coupon.id ? { ...item, isActive: !coupon.isActive } : item))
      );
      setFeedback(
        `Cupom "${coupon.code}" ${coupon.isActive ? "desativado" : "ativado"} com sucesso.`
      );
    } catch (err) {
      setError(
        errorMessage(
          err,
          `Não foi possível ${coupon.isActive ? "desativar" : "ativar"} o cupom.`
        )
      );
    } finally {
      setBusyId(null);
    }
  };

  const isBusy = creating || savingEdit || busyId !== null;

  return (
    <div className="p-4 sm:p-6 lg:p-8">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-2 text-3xl font-bold text-slate-800">
            <Tag className="size-7 text-yellow-600" /> Cupons de Desconto
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {coupons.length} cupom{coupons.length === 1 ? "" : "s"} cadastrado
            {coupons.length === 1 ? "" : "s"} · descontos validados no servidor durante o checkout.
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
          <Plus className="size-4 text-yellow-600" /> Novo cupom
        </h2>

        <form onSubmit={handleCreate} className="grid gap-4 sm:grid-cols-3">
          <div>
            <label htmlFor="cupom-codigo" className="block text-sm font-medium text-slate-700">
              Código
            </label>
            <input
              id="cupom-codigo"
              type="text"
              value={code}
              maxLength={50}
              onChange={(event) => setCode(normalizeCode(event.target.value))}
              placeholder="BEMVINDO10"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2 uppercase"
            />
          </div>

          <div>
            <label htmlFor="cupom-tipo" className="block text-sm font-medium text-slate-700">
              Tipo de desconto
            </label>
            <select
              id="cupom-tipo"
              value={discountType}
              onChange={(event) => setDiscountType(event.target.value as DiscountType)}
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            >
              <option value="PERCENTAGE">Porcentagem</option>
              <option value="FIXED">Valor fixo</option>
            </select>
          </div>

          <div>
            <label htmlFor="cupom-valor" className="block text-sm font-medium text-slate-700">
              {discountType === "PERCENTAGE" ? "Valor do desconto (%)" : "Valor do desconto (R$)"}
            </label>
            <input
              id="cupom-valor"
              type="text"
              inputMode={discountType === "PERCENTAGE" ? "numeric" : "decimal"}
              value={value}
              onChange={(event) => setValue(event.target.value)}
              placeholder={discountType === "PERCENTAGE" ? "10" : "10,00"}
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div>
            <label htmlFor="cupom-minimo" className="block text-sm font-medium text-slate-700">
              Valor mínimo do pedido (R$)
            </label>
            <input
              id="cupom-minimo"
              type="text"
              inputMode="decimal"
              value={minOrder}
              onChange={(event) => setMinOrder(event.target.value)}
              placeholder="0,00"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div>
            <label htmlFor="cupom-max-usos" className="block text-sm font-medium text-slate-700">
              Limite máximo de usos
            </label>
            <input
              id="cupom-max-usos"
              type="text"
              inputMode="numeric"
              value={maxUses}
              onChange={(event) => setMaxUses(event.target.value)}
              placeholder="Ilimitado"
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div>
            <label htmlFor="cupom-validade" className="block text-sm font-medium text-slate-700">
              Validade (opcional)
            </label>
            <input
              id="cupom-validade"
              type="datetime-local"
              value={expiresAt}
              onChange={(event) => setExpiresAt(event.target.value)}
              className="mt-1 block w-full rounded-md border border-slate-300 p-2"
            />
          </div>

          <div className="flex items-center gap-3 sm:col-span-1">
            <input
              id="cupom-primeira-compra"
              type="checkbox"
              checked={firstPurchaseOnly}
              onChange={(event) => setFirstPurchaseOnly(event.target.checked)}
              className="size-4 rounded border-slate-300"
            />
            <label
              htmlFor="cupom-primeira-compra"
              className="text-sm font-medium text-slate-700"
            >
              Somente primeira compra
            </label>
          </div>

          <div className="flex items-center gap-3 sm:col-span-2">
            <input
              id="cupom-ativo"
              type="checkbox"
              checked={isActive}
              onChange={(event) => setIsActive(event.target.checked)}
              className="size-4 rounded border-slate-300"
            />
            <label htmlFor="cupom-ativo" className="text-sm font-medium text-slate-700">
              Ativo
            </label>
          </div>

          <div className="sm:col-span-3">
            <button
              type="submit"
              disabled={isBusy}
              className="inline-flex items-center gap-2 rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-slate-800 disabled:opacity-50"
            >
              <Plus className="size-4" /> Criar cupom
            </button>
          </div>
        </form>
      </section>

      <section className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
        {loading ? (
          <p className="p-6 text-sm font-medium text-slate-500">A carregar cupons...</p>
        ) : coupons.length === 0 ? (
          <p className="p-6 text-sm text-slate-500">
            Nenhum cupom cadastrado. Crie o primeiro acima.
          </p>
        ) : (
          <table aria-label="Cupons cadastrados" className="min-w-full divide-y divide-gray-200">
            <thead className="bg-gray-50">
              <tr>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Código
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Desconto
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Regras e usos
                </th>
                <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                  Validade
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
              {coupons.map((coupon) => {
                const isEditing = editingId === coupon.id;

                return (
                  <Fragment key={coupon.id}>
                    <tr>
                      <td className="px-6 py-4 text-sm font-medium text-slate-800">
                        <code className="rounded bg-slate-100 px-2 py-1 text-xs">
                          {coupon.code}
                        </code>
                      </td>
                      <td className="px-6 py-4 text-sm text-slate-600">
                        <span className="block font-semibold text-slate-800">
                          {formatDiscount(coupon)}
                        </span>
                        <span className="text-xs text-slate-500">
                          {discountTypeLabel(coupon.discountType)}
                        </span>
                      </td>
                      <td className="px-6 py-4 text-xs text-slate-600">
                        <span className="block">
                          {coupon.minOrderCents > 0
                            ? `Mínimo ${formatCurrency(coupon.minOrderCents / 100)}`
                            : "Sem valor mínimo"}
                        </span>
                        {coupon.firstPurchaseOnly && (
                          <span className="mt-1 block font-medium text-slate-700">
                            Somente primeira compra
                          </span>
                        )}
                        <span className="mt-1 block">
                          {coupon.currentUses} uso{coupon.currentUses === 1 ? "" : "s"}
                          {coupon.maxUses != null ? ` de ${coupon.maxUses}` : " (ilimitado)"}
                        </span>
                      </td>
                      <td className="px-6 py-4 text-sm text-slate-600">
                        {formatExpiresAt(coupon.expiresAt)}
                      </td>
                      <td className="px-6 py-4 text-sm">
                        <span
                          className={
                            coupon.isActive
                              ? "rounded-full bg-emerald-100 px-3 py-1 text-xs font-semibold text-emerald-700"
                              : "rounded-full bg-slate-200 px-3 py-1 text-xs font-semibold text-slate-600"
                          }
                        >
                          {coupon.isActive ? "Ativo" : "Inativo"}
                        </span>
                      </td>
                      <td className="px-6 py-4 text-right text-sm">
                        <div className="flex justify-end gap-2">
                          <button
                            type="button"
                            aria-label={`Editar ${coupon.code}`}
                            onClick={() => startEdit(coupon)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Pencil className="size-3" /> Editar
                          </button>
                          <button
                            type="button"
                            aria-label={`${coupon.isActive ? "Desativar" : "Ativar"} ${coupon.code}`}
                            onClick={() => void handleToggle(coupon)}
                            disabled={isBusy}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50"
                          >
                            <Power className="size-3" />
                            {coupon.isActive ? "Desativar" : "Ativar"}
                          </button>
                        </div>
                      </td>
                    </tr>

                    {isEditing && (
                      <tr className="bg-slate-50">
                        <td colSpan={6} className="px-6 py-5">
                          <div className="grid gap-4 sm:grid-cols-3">
                            <div>
                              <span className="block text-xs font-medium text-slate-600">
                                Código
                              </span>
                              <input
                                aria-label={`Código de ${coupon.code}`}
                                type="text"
                                value={editCode}
                                maxLength={50}
                                onChange={(event) =>
                                  setEditCode(normalizeCode(event.target.value))
                                }
                                className="mt-1 w-full rounded-md border border-slate-300 p-2 text-sm uppercase"
                              />
                            </div>

                            <div>
                              <span className="block text-xs font-medium text-slate-600">
                                Tipo de desconto
                              </span>
                              <select
                                aria-label={`Tipo de ${coupon.code}`}
                                value={editDiscountType}
                                onChange={(event) =>
                                  setEditDiscountType(event.target.value as DiscountType)
                                }
                                className="mt-1 w-full rounded-md border border-slate-300 p-2 text-sm"
                              >
                                <option value="PERCENTAGE">Porcentagem</option>
                                <option value="FIXED">Valor fixo</option>
                              </select>
                            </div>

                            <div>
                              <span className="block text-xs font-medium text-slate-600">
                                {editDiscountType === "PERCENTAGE"
                                  ? "Valor do desconto (%)"
                                  : "Valor do desconto (R$)"}
                              </span>
                              <input
                                aria-label={`Valor de ${coupon.code}`}
                                type="text"
                                inputMode={
                                  editDiscountType === "PERCENTAGE" ? "numeric" : "decimal"
                                }
                                value={editValue}
                                onChange={(event) => setEditValue(event.target.value)}
                                className="mt-1 w-full rounded-md border border-slate-300 p-2 text-sm"
                              />
                            </div>

                            <div>
                              <span className="block text-xs font-medium text-slate-600">
                                Valor mínimo do pedido (R$)
                              </span>
                              <input
                                aria-label={`Valor mínimo de ${coupon.code}`}
                                type="text"
                                inputMode="decimal"
                                value={editMinOrder}
                                onChange={(event) => setEditMinOrder(event.target.value)}
                                className="mt-1 w-full rounded-md border border-slate-300 p-2 text-sm"
                              />
                            </div>

                            <div>
                              <span className="block text-xs font-medium text-slate-600">
                                Limite máximo de usos
                              </span>
                              <input
                                aria-label={`Limite de usos de ${coupon.code}`}
                                type="text"
                                inputMode="numeric"
                                value={editMaxUses}
                                onChange={(event) => setEditMaxUses(event.target.value)}
                                placeholder="Ilimitado"
                                className="mt-1 w-full rounded-md border border-slate-300 p-2 text-sm"
                              />
                            </div>

                            <div>
                              <span className="block text-xs font-medium text-slate-600">
                                Validade (opcional)
                              </span>
                              <input
                                aria-label={`Validade de ${coupon.code}`}
                                type="datetime-local"
                                value={editExpiresAt}
                                onChange={(event) => setEditExpiresAt(event.target.value)}
                                className="mt-1 w-full rounded-md border border-slate-300 p-2 text-sm"
                              />
                            </div>

                            <label className="flex items-center gap-2 text-sm text-slate-700">
                              <input
                                type="checkbox"
                                aria-label={`Somente primeira compra de ${coupon.code}`}
                                checked={editFirstPurchaseOnly}
                                onChange={(event) =>
                                  setEditFirstPurchaseOnly(event.target.checked)
                                }
                                className="size-4 rounded border-slate-300"
                              />
                              Somente primeira compra
                            </label>

                            <label className="flex items-center gap-2 text-sm text-slate-700">
                              <input
                                type="checkbox"
                                aria-label={`Ativo de ${coupon.code}`}
                                checked={editIsActive}
                                onChange={(event) => setEditIsActive(event.target.checked)}
                                className="size-4 rounded border-slate-300"
                              />
                              Ativo
                            </label>

                            <div className="flex items-end justify-end gap-2 sm:col-span-1">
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
                          </div>
                        </td>
                      </tr>
                    )}
                  </Fragment>
                );
              })}
            </tbody>
          </table>
        )}
      </section>

      <LoadingOverlay show={loading || isBusy} />
    </div>
  );
}
