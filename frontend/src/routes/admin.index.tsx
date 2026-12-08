import { useEffect, useMemo, useState } from "react";
import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import {
  ArrowRight,
  Clock3,
  PackageCheck,
  PackageX,
  Receipt,
  ShoppingBag,
  Wallet,
  type LucideIcon,
} from "lucide-react";

import { clearStoredToken, getAuthSession } from "@/lib/auth";
import { formatCurrency } from "@/lib/format";
import { Spinner, LoadingOverlay } from "@/components/ui/spinner";
import {
  ApiHttpError,
  getAdminOrders,
  getAdminProducts,
  type OrderDto,
  type ProductSummaryDto,
} from "@/services/api";

export const Route = createFileRoute("/admin/")({
  head: () => ({
    meta: [
      { title: "Dashboard — MARÉ" },
      { name: "description", content: "Visão geral de pedidos, receita e catálogo da MARÉ." },
    ],
  }),
  component: AdminDashboard,
});

const PAID_ORDER_STATUSES = new Set(["PAID", "SHIPPED", "DELIVERED"]);

type PeriodFilter = "day" | "month" | "year" | "all";

const PERIOD_OPTIONS: { value: PeriodFilter; label: string }[] = [
  { value: "day", label: "Dia" },
  { value: "month", label: "Mês" },
  { value: "year", label: "Ano" },
  { value: "all", label: "Todos" },
];

const PERIOD_HINTS: Record<PeriodFilter, string> = {
  day: "hoje",
  month: "mês atual",
  year: "ano atual",
  all: "todo o histórico",
};

/** Verifica se `createdAt` pertence ao período escolhido, comparando no fuso local. */
const isOrderInPeriod = (
  createdAt: string,
  period: PeriodFilter,
  reference: Date = new Date()
): boolean => {
  if (period === "all") return true;

  const date = new Date(createdAt);

  if (Number.isNaN(date.getTime())) return false;

  const sameYear = date.getFullYear() === reference.getFullYear();

  if (period === "year") return sameYear;

  const sameMonth = sameYear && date.getMonth() === reference.getMonth();

  if (period === "month") return sameMonth;

  return sameMonth && date.getDate() === reference.getDate();
};


const SummaryCard = ({
  icon: Icon,
  label,
  value,
  hint,
}: {
  icon: LucideIcon;
  label: string;
  value: string;
  hint: string;
}) => (
  <div className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
    <div className="flex items-center gap-2 text-slate-500">
      <Icon className="size-4 text-yellow-600" />
      <p className="text-xs font-semibold uppercase tracking-wider">{label}</p>
    </div>
    <p className="mt-3 text-2xl font-bold text-slate-800">{value}</p>
    <p className="mt-1 text-xs text-slate-500">{hint}</p>
  </div>
);

const QuickLink = ({ to, label }: { to: "/admin/vendas" | "/admin/produtos" | "/admin/produtos/novo"; label: string }) => (
  <Link
    to={to}
    className="flex items-center justify-between gap-3 rounded-md border border-slate-200 bg-white px-4 py-3 text-sm font-medium text-slate-700 transition-colors hover:border-slate-300 hover:bg-slate-50"
  >
    {label}
    <ArrowRight className="size-4 text-slate-400" />
  </Link>
);

function AdminDashboard() {
  const navigate = useNavigate();
  const [orders, setOrders] = useState<OrderDto[]>([]);
  const [products, setProducts] = useState<ProductSummaryDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [period, setPeriod] = useState<PeriodFilter>("all");

  useEffect(() => {
    const session = getAuthSession();

    if (!session) {
      void navigate({ to: "/login", search: { redirect: "/admin" } });
      return;
    }

    let active = true;

    Promise.all([getAdminOrders(session.token), getAdminProducts(session.token)])
      .then(([currentOrders, currentProducts]) => {
        if (active) {
          setOrders(currentOrders);
          setProducts(currentProducts);
        }
      })
      .catch((err: unknown) => {
        if (!active) return;

        if (err instanceof ApiHttpError && err.status === 401) {
          clearStoredToken();
          void navigate({ to: "/login", search: { redirect: "/admin" } });
          return;
        }

        setError(
          err instanceof Error ? err.message : "Não foi possível carregar os indicadores."
        );
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [navigate]);

  const metrics = useMemo(() => {
    const now = new Date();
    const periodOrders = orders.filter((order) => isOrderInPeriod(order.createdAt, period, now));
    const paidOrders = periodOrders.filter((order) => PAID_ORDER_STATUSES.has(order.status));
    const revenueCents = paidOrders.reduce(
      (total, order) => total + order.totalAmountCents,
      0
    );

    return {
      totalOrders: periodOrders.length,
      revenueCents,
      averageTicketCents:
        paidOrders.length > 0 ? Math.round(revenueCents / paidOrders.length) : 0,
      pendingOrders: periodOrders.filter((order) => order.status === "PENDING").length,
      activeProducts: products.filter((product) => product.isActive).length,
      outOfStockProducts: products.filter((product) => product.stockQuantity <= 0).length,
    };
  }, [orders, products, period]);

  const periodHint = PERIOD_HINTS[period];

  return (
    <div className="p-8">
      <div className="mb-8">
        <p className="text-xs font-semibold uppercase tracking-wider text-slate-500">
          Painel Administrativo
        </p>
        <h1 className="mt-2 text-3xl font-bold text-slate-800">Dashboard</h1>
        <p className="mt-2 text-sm text-slate-500">
          Resumo de vendas e catálogo atualizados diretamente do servidor. Os indicadores de
          pedidos consideram o período selecionado.
        </p>
        <div
          role="group"
          aria-label="Filtrar indicadores por período"
          className="mt-4 flex flex-wrap items-center gap-2"
        >
          <span className="mr-1 text-xs font-semibold uppercase tracking-wider text-slate-500">
            Período
          </span>
          {PERIOD_OPTIONS.map((option) => (
            <button
              key={option.value}
              type="button"
              aria-pressed={period === option.value}
              onClick={() => setPeriod(option.value)}
              className={
                period === option.value
                  ? "rounded-md border border-slate-900 bg-slate-900 px-3 py-1.5 text-xs font-semibold text-white transition-colors"
                  : "rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-600 transition-colors hover:bg-slate-100"
              }
            >
              {option.label}
            </button>
          ))}
        </div>
      </div>

      {loading && (
        <div className="flex items-center gap-2 text-sm text-slate-500">
          <Spinner size="sm" />
          <span>A carregar indicadores...</span>
        </div>
      )}

      {!loading && error && (
        <div
          role="alert"
          className="mb-8 rounded-md border border-red-200 bg-red-50 p-4 text-sm font-medium text-red-600"
        >
          {error}
        </div>
      )}

      {!loading && !error && (
        <>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            <SummaryCard
              icon={ShoppingBag}
              label="Total de pedidos"
              value={String(metrics.totalOrders)}
              hint={`Pedidos registados ${
                period === "all" ? "em todo o histórico" : `em ${periodHint}`
              }`}
            />
            <SummaryCard
              icon={Wallet}
              label="Receita confirmada"
              value={formatCurrency(metrics.revenueCents / 100)}
              hint={`Pedidos pagos, enviados ou entregues · ${
                period === "all" ? "todo o histórico" : periodHint
              }`}
            />
            <SummaryCard
              icon={Receipt}
              label="Ticket médio"
              value={formatCurrency(metrics.averageTicketCents / 100)}
              hint={`Receita confirmada ÷ pedidos pagos · ${
                period === "all" ? "todo o histórico" : periodHint
              }`}
            />
            <SummaryCard
              icon={Clock3}
              label="Pedidos pendentes"
              value={String(metrics.pendingOrders)}
              hint={`Aguardando pagamento · ${
                period === "all" ? "todo o histórico" : periodHint
              }`}
            />
            <SummaryCard
              icon={PackageCheck}
              label="Produtos ativos"
              value={String(metrics.activeProducts)}
              hint="Visíveis na loja"
            />
            <SummaryCard
              icon={PackageX}
              label="Sem estoque"
              value={String(metrics.outOfStockProducts)}
              hint="Produtos com estoque zerado"
            />
          </div>

          <section className="mt-10">
            <h2 className="mb-4 text-lg font-semibold text-slate-800">Atalhos rápidos</h2>
            <div className="grid gap-3 sm:grid-cols-3">
              <QuickLink to="/admin/vendas" label="Gestão de vendas" />
              <QuickLink to="/admin/produtos" label="Gerir produtos" />
              <QuickLink to="/admin/produtos/novo" label="Cadastrar nova joia" />
            </div>
          </section>
        </>
      )}
      <LoadingOverlay show={loading} />
    </div>
  );
}
