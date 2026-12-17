import { useEffect, useState, type FormEvent } from "react";
import { createFileRoute, Link, redirect, useNavigate } from "@tanstack/react-router";

import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { LoadingOverlay } from "@/components/ui/spinner";
import { clearStoredToken, getAuthSession } from "@/lib/auth";
import { formatCurrency } from "@/lib/format";
import {
  ApiHttpError,
  createCustomerAddress,
  deleteCustomerAddress,
  getCustomerAddresses,
  getMyOrders,
  syncOrderPayment,
  type AddressDto,
  type OrderDto,
} from "@/services/api";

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

/** Limite imposto pelo backend (`MaxAddressesReachedException` -> 422). */
const MAX_ADDRESSES = 3;

function MinhaContaPage() {
  const navigate = useNavigate();
  const [email, setEmail] = useState<string>("");
  const [orders, setOrders] = useState<OrderDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [syncingOrderId, setSyncingOrderId] = useState<string | null>(null);
  const [orderSyncError, setOrderSyncError] = useState<string | null>(null);

  const [addresses, setAddresses] = useState<AddressDto[]>([]);
  const [addressesLoading, setAddressesLoading] = useState(true);
  const [addressesError, setAddressesError] = useState<string | null>(null);
  const [newZipCode, setNewZipCode] = useState("");
  const [newStreet, setNewStreet] = useState("");
  const [addressFormError, setAddressFormError] = useState<string | null>(null);
  const [savingAddress, setSavingAddress] = useState(false);
  const [removingAddressId, setRemovingAddressId] = useState<string | null>(null);

  useEffect(() => {
    const session = getAuthSession();

    if (!session) {
      void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
      return;
    }

    setEmail(session.email);
    setLoading(true);
    setError(null);
    setOrderSyncError(null);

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

  useEffect(() => {
    const session = getAuthSession();

    if (!session) return;

    let active = true;

    setAddressesLoading(true);
    setAddressesError(null);

    getCustomerAddresses(session.token)
      .then((data) => {
        if (active) setAddresses(data);
      })
      .catch((err: unknown) => {
        if (!active) return;

        if (err instanceof ApiHttpError && err.status === 401) {
          clearStoredToken();
          void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
          return;
        }

        setAddressesError(
          err instanceof Error ? err.message : "Não foi possível carregar seus endereços."
        );
      })
      .finally(() => {
        if (active) setAddressesLoading(false);
      });

    return () => {
      active = false;
    };
  }, [navigate]);

  const maxAddressesReached = addresses.length >= MAX_ADDRESSES;

  const handleAddAddress = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();

    if (savingAddress || maxAddressesReached) return;

    const session = getAuthSession();

    if (!session) {
      void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
      return;
    }

    const zipCode = newZipCode.trim();
    const street = newStreet.trim();

    if (!zipCode || !street) {
      setAddressFormError("Informe o CEP e o endereço para cadastrar.");
      return;
    }

    setSavingAddress(true);
    setAddressFormError(null);

    try {
      const id = await createCustomerAddress({ zipCode, street }, session.token);

      setAddresses((current) => [...current, { id, zipCode, street }]);
      setNewZipCode("");
      setNewStreet("");
    } catch (err: unknown) {
      if (err instanceof ApiHttpError && err.status === 401) {
        clearStoredToken();
        void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
        return;
      }

      if (err instanceof ApiHttpError && err.status === 422) {
        setAddressFormError("Você já atingiu o limite de 3 endereços.");
        return;
      }

      setAddressFormError(
        err instanceof Error ? err.message : "Não foi possível salvar o endereço."
      );
    } finally {
      setSavingAddress(false);
    }
  };

  const handleRemoveAddress = async (addressId: string) => {
    if (removingAddressId) return;

    const session = getAuthSession();

    if (!session) {
      void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
      return;
    }

    setRemovingAddressId(addressId);
    setAddressesError(null);

    try {
      await deleteCustomerAddress(addressId, session.token);
      setAddresses((current) => current.filter((address) => address.id !== addressId));
    } catch (err: unknown) {
      if (err instanceof ApiHttpError && err.status === 401) {
        clearStoredToken();
        void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
        return;
      }

      setAddressesError(
        err instanceof Error ? err.message : "Não foi possível remover o endereço."
      );
    } finally {
      setRemovingAddressId(null);
    }
  };

  const handleSyncOrderPayment = async (orderId: string) => {
    if (syncingOrderId !== null) return;

    const session = getAuthSession();

    if (!session) {
      void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
      return;
    }

    setSyncingOrderId(orderId);
    setOrderSyncError(null);

    try {
      const result = await syncOrderPayment(orderId, session.token);

      setOrders((current) =>
        current.map((order) =>
          order.id === orderId ? { ...order, status: result.status } : order
        )
      );
    } catch (err: unknown) {
      if (err instanceof ApiHttpError && err.status === 401) {
        clearStoredToken();
        void navigate({ to: "/login", search: { redirect: "/minha-conta" } });
        return;
      }

      setOrderSyncError(
        err instanceof Error ? err.message : "Não foi possível verificar o pagamento."
      );
    } finally {
      setSyncingOrderId(null);
    }
  };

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
          <p className="mt-6 text-sm text-muted-foreground">A carregar seus pedidos...</p>
        )}

        {!loading && error && (
          <div
            role="alert"
            className="mt-6 rounded-md border border-red-200 bg-red-50 p-4 text-sm font-medium text-red-600"
          >
            {error}
          </div>
        )}

        {!loading && !error && orderSyncError && (
          <div
            role="alert"
            className="mt-6 rounded-md border border-red-200 bg-red-50 p-4 text-sm font-medium text-red-600"
          >
            {orderSyncError}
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
                      <span className="text-muted-foreground">
                        (Tam. {item.size}
                        {item.color ? ` · Cor ${item.color}` : ""})
                      </span>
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

              {order.status === "PENDING" && (
                <div className="mt-3 flex justify-end">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => void handleSyncOrderPayment(order.id)}
                    disabled={syncingOrderId === order.id}
                  >
                    {syncingOrderId === order.id ? "Verificando..." : "Verificar pagamento"}
                  </Button>
                </div>
              )}
            </article>
          ))}
        </div>

        <h2 className="mt-14 font-serif text-3xl">Meus endereços</h2>

        {addressesLoading && (
          <p className="mt-6 text-sm text-muted-foreground">A carregar seus endereços...</p>
        )}

        {!addressesLoading && addressesError && (
          <div
            role="alert"
            className="mt-6 rounded-md border border-red-200 bg-red-50 p-4 text-sm font-medium text-red-600"
          >
            {addressesError}
          </div>
        )}

        {!addressesLoading && !addressesError && addresses.length === 0 && (
          <p className="mt-6 text-sm text-muted-foreground">
            Você ainda não cadastrou nenhum endereço.
          </p>
        )}

        {!addressesLoading && addresses.length > 0 && (
          <ul className="mt-6 space-y-3">
            {addresses.map((address) => (
              <li
                key={address.id}
                className="flex flex-wrap items-start justify-between gap-4 border border-slate-200 bg-background p-5"
              >
                <div>
                  <p className="font-medium">{address.street}</p>
                  <p className="mt-1 text-sm text-muted-foreground">CEP {address.zipCode}</p>
                </div>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  aria-label={`Remover endereço ${address.street}`}
                  onClick={() => void handleRemoveAddress(address.id)}
                  disabled={removingAddressId !== null}
                >
                  Remover
                </Button>
              </li>
            ))}
          </ul>
        )}

        <div className="mt-8 border border-slate-200 bg-background p-5 sm:p-6">
          <h3 className="font-serif text-2xl">Novo endereço</h3>
          <p className="mt-2 text-sm text-muted-foreground">
            Você pode cadastrar até {MAX_ADDRESSES} endereços.
          </p>

          {maxAddressesReached && (
            <p className="mt-3 rounded-md border border-amber-200 bg-amber-50 p-3 text-sm font-medium text-amber-800">
              Limite de {MAX_ADDRESSES} endereços atingido. Remova um endereço para cadastrar
              outro.
            </p>
          )}

          {addressFormError && (
            <div
              role="alert"
              className="mt-3 rounded-md border border-red-200 bg-red-50 p-3 text-sm font-medium text-red-600"
            >
              {addressFormError}
            </div>
          )}

          <form onSubmit={handleAddAddress} className="mt-5 grid gap-4 sm:grid-cols-2">
            <div className="space-y-2">
              <Label htmlFor="address-zip">CEP</Label>
              <Input
                id="address-zip"
                name="zipCode"
                value={newZipCode}
                onChange={(event) => setNewZipCode(event.target.value)}
                placeholder="00000-000"
                disabled={maxAddressesReached || savingAddress}
                className="h-12"
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="address-street">Endereço</Label>
              <Input
                id="address-street"
                name="street"
                value={newStreet}
                onChange={(event) => setNewStreet(event.target.value)}
                placeholder="Rua e número"
                disabled={maxAddressesReached || savingAddress}
                className="h-12"
              />
            </div>
            <div className="sm:col-span-2">
              <Button
                type="submit"
                disabled={maxAddressesReached || savingAddress}
                className="w-full sm:w-auto"
              >
                {savingAddress ? "A guardar..." : "Adicionar endereço"}
              </Button>
            </div>
          </form>
        </div>
      </section>
      <LoadingOverlay
        show={loading || addressesLoading || savingAddress || removingAddressId !== null}
      />
    </main>
  );
}
