import { useEffect, useState } from "react";
import { createFileRoute, Link, redirect, useNavigate } from "@tanstack/react-router";

import { Button } from "@/components/ui/button";
import { Spinner, LoadingOverlay } from "@/components/ui/spinner";
import { clearStoredToken, getAuthSession } from "@/lib/auth";
import { formatCurrency } from "@/lib/format";
import { ApiHttpError, getMyOrders, type OrderDto } from "@/services/api";

export const Route = createFileRoute("/minha-conta")({
  beforeLoad: () => {
    if (typeof window === "undefined") return;

    if (!getAuthSession()) {
      throw redirect({ to: "/login", search: { redirect: "/minha-conta" } });
    }
  },
  head: () => ({
    meta: [
      { title: "Minha conta — MARÉ" },
      {
        name: "description",
        content: "Acompanhe seus pedidos e dados da sua conta MARÉ.",
      },
      { property: "og:title", content: "Minha conta — MARÉ" },
      {
        property: "og:description",
        content: "Acompanhe seus pedidos e dados da sua conta MARÉ.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: MinhaContaPage,
});

const ORDER_STATUS_LABELS: Record<string, string> = {
  PENDING: "Pendente",
  PAID: "Pago",
  SHIPPED: "Enviado",
  DELIVERED: "Entregue",
  CANCELLED: "Cancelado",
};

const ORDER_STATUS_STYLES: Record<string, string> = {
  PENDING: "bg-amber-100 text-amber-800",
  PAID: "bg-green-100 text-green-800",
  SHIPPED: "bg-blue-100 text-blue-800",
  DELIVERED: "bg-emerald-100 text-emerald-800",
  CANCELLED: "bg-red-100 text-red-800",
};

const orderStatusLabel = (status: string): string => ORDER_STATUS_LABELS[status] ?? status;

const orderStatusStyle = (status: string): string =>
  ORDER_STATUS_STYLES[status] ?? "bg-slate-100 text-slate-700";

const formatOrderDate = (value: string): string => {
  const date = new Date(value);

  return Number.isNaN(date.getTime()) ? value : date.toLocaleDateString("pt-BR");
};

function MinhaContaPage() {
  const navigate = useNavigate();
  const [email, setEmail] = useState<string>("");
  const [orders, setOrders] = useState<OrderDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const session = getAuthSession();

    if (!session) {
      void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
      return;
    }

    setEmail(session.email);
    setLoading(true);
    setError(null);

    let active = true;

    getMyOrders(session.token)
      .then((data) => {
        if (active) setOrders(data);
      })
      .catch((err: unknown) => {
        if (!active) return;

        if (err instanceof ApiHttpError && err.status === 401) {
          clearStoredToken();
          void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
          return;
        }

        setError(
          err instanceof Error ? err.message : "Não foi possível carregar seus pedidos."
        );
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [navigate]);

  const handleLogout = () => {
    clearStoredToken();
    void navigate({ to: "/" });
  };

  return (
    <main className="bg-ivory">
      <section className="mx-auto max-w-[1000px] px-5 py-12 sm:px-8 lg:py-20">
        <div className="flex flex-wrap items-end justify-between gap-6">
          <div>
            <p className="text-[11px] font-bold uppercase tracking-[0.25em] text-gold">
              Minha conta
            </p>
            <h1 className="mt-3 font-serif text-5xl leading-none sm:text-6xl">Minha conta</h1>
            {email && (
              <p className="mt-4 text-sm text-muted-foreground">
                Sessão iniciada como{" "}
                <span className="font-semibold text-foreground">{email}</span>
              </p>
            )}
          </div>

          <div className="flex flex-wrap gap-3">
            <Button asChild variant="outline">
              <Link to="/catalogo">Continuar comprando</Link>
            </Button>
            <Button type="button" onClick={handleLogout}>
              Sair
            </Button>
          </div>
        </div>

        <h2 className="mt-12 font-serif text-3xl">Meus pedidos</h2>

        {loading && (
          <div className="mt-6 flex items-center gap-2 text-sm text-muted-foreground">
            <Spinner size="md" /> A carregar seus pedidos...
          </div>
        )}

        {!loading && error && (
          <div
            role="alert"
            className="mt-6 rounded-md border border-red-200 bg-red-50 p-4 text-sm font-medium text-red-600"
          >
            {error}
          </div>
        )}

        {!loading && !error && orders.length === 0 && (
          <div className="mt-6 border border-slate-200 bg-background p-8 text-center">
            <p className="text-sm text-muted-foreground">
              Você ainda não fez nenhum pedido. Suas próximas joias aparecem aqui.
            </p>
            <Button asChild className="mt-6">
              <Link to="/catalogo">Explorar coleção</Link>
            </Button>
          </div>
        )}

        <div className="mt-6 space-y-5">
          {orders.map((order) => (
            <article key={order.id} className="border border-slate-200 bg-background p-5 sm:p-6">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <p className="font-mono text-xs uppercase tracking-widest text-muted-foreground">
                    Pedido {order.id.slice(0, 8)}
                  </p>
                  <p className="mt-1 text-sm text-muted-foreground">
                    {formatOrderDate(order.createdAt)}
                  </p>
                </div>
                <span
                  className={`rounded-full px-3 py-1 text-xs font-semibold ${orderStatusStyle(order.status)}`}
                >
                  {orderStatusLabel(order.status)}
                </span>
              </div>

              <ul className="mt-4 divide-y border-y">
                {order.items.map((item) => (
                  <li key={item.id} className="flex items-center justify-between gap-4 py-2 text-sm">
                    <span>
                      {item.quantity}x {item.productNameSnapshot}{" "}
                      <span className="text-muted-foreground">(Tam. {item.size})</span>
                    </span>
                    <span className="font-medium">
                      {formatCurrency((item.unitPriceCentsSnapshot * item.quantity) / 100)}
                    </span>
                  </li>
                ))}
              </ul>

              <div className="mt-4 flex flex-wrap items-end justify-between gap-3 text-sm">
                <p className="text-muted-foreground">Entrega: {order.shippingAddress}</p>
                <p className="text-base font-semibold">
                  Total {formatCurrency(order.totalAmountCents / 100)}
                </p>
              </div>
            </article>
          ))}
        </div>
      </section>
      <LoadingOverlay show={loading} />
    </main>
  );
}
