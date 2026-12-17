import { createFileRoute } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { Eye, Search, ShoppingBag } from "lucide-react";

import { LoadingOverlay } from "@/components/ui/spinner";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { formatCurrency } from "@/lib/format";
import { httpGet, httpPatch } from "@/lib/http";

export const Route = createFileRoute("/admin/vendas")({
  head: () => ({ meta: [{ title: "Gestão de Vendas — MARÉ" }] }),
  component: VendasAdmin,
});

export type OrderStatus = "PENDING" | "PAID" | "SHIPPED" | "DELIVERED" | "CANCELLED";

export interface AdminOrderItem {
  id: string;
  productNameSnapshot: string;
  unitPriceCentsSnapshot: number;
  size: string;
  color?: string | null;
  quantity: number;
}

/** Alinhado ao AdminOrderDTO do backend (nunca expõe CPF/senha). */
export interface AdminOrder {
  id: string;
  status: OrderStatus;
  totalAmountCents: number;
  shippingFeeCents: number;
  discountCents: number;
  couponCode: string | null;
  shippingAddress: string;
  paymentGatewayId: string | null;
  customerName: string | null;
  customerEmail: string | null;
  createdAt: string;
  items: AdminOrderItem[];
}

type StatusFilter = "ALL" | OrderStatus;

const STATUS_TABS: { value: StatusFilter; label: string }[] = [
  { value: "ALL", label: "Todos" },
  { value: "PENDING", label: "Pendentes" },
  { value: "PAID", label: "Pagos" },
  { value: "SHIPPED", label: "Enviados" },
  { value: "DELIVERED", label: "Entregues" },
  { value: "CANCELLED", label: "Cancelados" },
];

const STATUS_LABELS: Record<OrderStatus, string> = {
  PENDING: "Pendente",
  PAID: "Pago",
  SHIPPED: "Enviado",
  DELIVERED: "Entregue",
  CANCELLED: "Cancelado",
};

const STATUS_BADGE_CLASSES: Record<OrderStatus, string> = {
  PENDING: "bg-amber-100 text-amber-800",
  PAID: "bg-blue-100 text-blue-800",
  SHIPPED: "bg-indigo-100 text-indigo-800",
  DELIVERED: "bg-emerald-100 text-emerald-800",
  CANCELLED: "bg-red-100 text-red-800",
};

const statusLabel = (status: string): string =>
  STATUS_LABELS[status as OrderStatus] ?? status;

const statusBadgeClass = (status: string): string =>
  STATUS_BADGE_CLASSES[status as OrderStatus] ?? "bg-slate-100 text-slate-700";

const formatDate = (value: string): string => {
  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return value;

  return new Intl.DateTimeFormat("pt-BR").format(date);
};

const formatDateTime = (value: string): string => {
  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return value;

  return new Intl.DateTimeFormat("pt-BR", {
    dateStyle: "short",
    timeStyle: "short",
  }).format(date);
};

const errorMessage = (error: unknown, fallback: string): string =>
  error instanceof Error && error.message.trim().length > 0 ? error.message : fallback;

function VendasAdmin() {
  const [orders, setOrders] = useState<AdminOrder[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const [activeStatus, setActiveStatus] = useState<StatusFilter>("ALL");
  const [searchTerm, setSearchTerm] = useState("");

  const [selectedOrderId, setSelectedOrderId] = useState<string | null>(null);
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [statusError, setStatusError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;

    const fetchOrders = async () => {
      try {
        const data = await httpGet<AdminOrder[]>("/admin/orders", {
          auth: true,
          errorMessage: "Erro ao buscar pedidos.",
        });

        if (active) setOrders(Array.isArray(data) ? data : []);
      } catch (err: unknown) {
        if (active) {
          setError(errorMessage(err, "Erro ao buscar pedidos."));
        }
      } finally {
        if (active) setLoading(false);
      }
    };

    void fetchOrders();

    return () => {
      active = false;
    };
  }, []);

  const selectedOrder = orders.find((order) => order.id === selectedOrderId) ?? null;

  const countForStatus = (status: StatusFilter): number =>
    status === "ALL"
      ? orders.length
      : orders.filter((order) => order.status === status).length;

  const normalizedSearch = searchTerm.trim().toLowerCase();

  const filteredOrders = orders.filter((order) => {
    if (activeStatus !== "ALL" && order.status !== activeStatus) return false;

    if (normalizedSearch.length === 0) return true;

    const haystacks = [order.customerName ?? "", order.customerEmail ?? "", order.id];

    return haystacks.some((value) => value.toLowerCase().includes(normalizedSearch));
  });

  const handleStatusChange = async (orderId: string, newStatus: OrderStatus) => {
    setStatusError(null);
    setFeedback(null);
    setUpdatingStatus(true);

    try {
      await httpPatch<void>(
        `/admin/orders/${orderId}/status`,
        { status: newStatus },
        { auth: true, errorMessage: "Erro ao atualizar status." }
      );

      setOrders((prev) =>
        prev.map((order) => (order.id === orderId ? { ...order, status: newStatus } : order))
      );
      setFeedback("Status do pedido atualizado com sucesso.");
    } catch (err: unknown) {
      setStatusError(errorMessage(err, "Erro de comunicação."));
    } finally {
      setUpdatingStatus(false);
    }
  };

  const openDetails = (orderId: string) => {
    setSelectedOrderId(orderId);
    setStatusError(null);
    setFeedback(null);
  };

  const closeDetails = () => {
    setSelectedOrderId(null);
    setStatusError(null);
  };

  if (loading) {
    return (
      <>
        <div className="p-8 text-slate-500">A carregar vendas...</div>
        <LoadingOverlay show />
      </>
    );
  }

  return (
    <div className="p-4 sm:p-6 lg:p-8">
      <div className="mb-6">
        <h1 className="mb-1 flex items-center gap-2 text-3xl font-bold text-slate-800">
          <ShoppingBag className="size-7 text-yellow-600" /> Gestão de Vendas
        </h1>
        <p className="text-sm text-slate-500">
          {orders.length} pedido{orders.length === 1 ? "" : "s"} registrado
          {orders.length === 1 ? "" : "s"} · acompanhe pagamentos, envios e dados de entrega.
        </p>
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

      <div className="mb-5 flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
        <div
          aria-label="Filtrar pedidos por status"
          className="flex flex-wrap gap-2"
        >
          {STATUS_TABS.map((tab) => {
            const count = countForStatus(tab.value);
            const isActive = activeStatus === tab.value;

            return (
              <button
                key={tab.value}
                type="button"
                aria-pressed={isActive}
                onClick={() => setActiveStatus(tab.value)}
                className={`inline-flex items-center gap-2 rounded-full border px-4 py-2 text-sm font-medium transition-colors ${
                  isActive
                    ? "border-slate-900 bg-slate-900 text-white"
                    : "border-slate-300 bg-white text-slate-700 hover:bg-slate-100"
                }`}
              >
                <span>{tab.label}</span>
                <span
                  className={`rounded-full px-2 py-0.5 text-xs font-semibold ${
                    isActive ? "bg-white/20 text-white" : "bg-slate-100 text-slate-600"
                  }`}
                >
                  {count}
                </span>
              </button>
            );
          })}
        </div>

        <div className="w-full lg:w-80">
          <label htmlFor="admin-vendas-busca" className="sr-only">
            Buscar pedidos
          </label>
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400" />
            <input
              id="admin-vendas-busca"
              type="search"
              value={searchTerm}
              onChange={(event) => setSearchTerm(event.target.value)}
              placeholder="Buscar por cliente, e-mail ou ID do pedido"
              className="block w-full rounded-md border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm"
            />
          </div>
        </div>
      </div>

      <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
        <table aria-label="Pedidos" className="min-w-full divide-y divide-gray-200">
          <thead className="bg-gray-50">
            <tr>
              <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                Data / ID
              </th>
              <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                Cliente
              </th>
              <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                Itens
              </th>
              <th className="px-6 py-3 text-left text-xs font-medium uppercase tracking-wider text-gray-500">
                Total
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
            {filteredOrders.map((order) => (
              <tr key={order.id} className="hover:bg-slate-50">
                <td className="whitespace-nowrap px-6 py-4">
                  <div className="text-sm font-medium text-gray-900">
                    {formatDate(order.createdAt)}
                  </div>
                  <div className="font-mono text-xs text-gray-500" title={order.id}>
                    {order.id.split("-")[0]}...
                  </div>
                </td>
                <td className="px-6 py-4 text-sm text-gray-700">
                  <div className="font-medium text-slate-800">
                    {order.customerName || "Cliente não informado"}
                  </div>
                  <div className="text-xs text-slate-500">
                    {order.customerEmail || "E-mail não informado"}
                  </div>
                </td>
                <td className="px-6 py-4 text-sm text-gray-500">
                  <ul className="list-inside list-disc">
                    {order.items.map((item) => (
                      <li key={item.id}>
                        {item.quantity}x {item.productNameSnapshot} (Tam: {item.size})
                      </li>
                    ))}
                  </ul>
                </td>
                <td className="whitespace-nowrap px-6 py-4 text-sm font-medium text-gray-900">
                  {formatCurrency(order.totalAmountCents / 100)}
                </td>
                <td className="whitespace-nowrap px-6 py-4">
                  <span
                    className={`rounded-full px-2.5 py-1 text-xs font-semibold ${statusBadgeClass(
                      order.status
                    )}`}
                  >
                    {statusLabel(order.status)}
                  </span>
                </td>
                <td className="whitespace-nowrap px-6 py-4 text-right text-sm font-medium">
                  <button
                    type="button"
                    onClick={() => openDetails(order.id)}
                    className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100"
                  >
                    <Eye className="size-3" /> Ver detalhes
                  </button>
                </td>
              </tr>
            ))}
            {filteredOrders.length === 0 && (
              <tr>
                <td colSpan={6} className="px-6 py-8 text-center text-sm text-gray-500">
                  {orders.length === 0
                    ? "Nenhuma venda registrada."
                    : "Nenhum pedido encontrado para os filtros selecionados."}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      <Dialog
        open={selectedOrder !== null}
        onOpenChange={(open) => {
          if (!open) closeDetails();
        }}
      >
        {selectedOrder && (
          <DialogContent className="max-h-[85vh] max-w-3xl overflow-y-auto">
            <DialogHeader>
              <DialogTitle className="text-xl font-bold text-slate-800">
                Detalhes do pedido
              </DialogTitle>
              <DialogDescription>
                Pedido {selectedOrder.id} · {formatDateTime(selectedOrder.createdAt)}
              </DialogDescription>
            </DialogHeader>

            {statusError && (
              <div
                role="alert"
                className="rounded-md border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700"
              >
                {statusError}
              </div>
            )}

            <div className="grid gap-4 sm:grid-cols-2">
              <section className="rounded-md border border-slate-200 p-4">
                <h3 className="mb-2 text-sm font-semibold uppercase tracking-wide text-slate-500">
                  Cliente
                </h3>
                <p className="text-sm font-medium text-slate-800">
                  {selectedOrder.customerName || "Cliente não informado"}
                </p>
                <p className="text-sm text-slate-600">
                  {selectedOrder.customerEmail || "E-mail não informado"}
                </p>
              </section>

              <section className="rounded-md border border-slate-200 p-4">
                <h3 className="mb-2 text-sm font-semibold uppercase tracking-wide text-slate-500">
                  Endereço de entrega
                </h3>
                <p className="text-sm text-slate-700">
                  {selectedOrder.shippingAddress || "Endereço não informado"}
                </p>
              </section>
            </div>

            <section className="rounded-md border border-slate-200 p-4">
              <h3 className="mb-3 text-sm font-semibold uppercase tracking-wide text-slate-500">
                Itens do pedido
              </h3>
              <div className="overflow-x-auto">
                <table aria-label="Itens do pedido" className="min-w-full text-sm">
                  <thead>
                    <tr className="border-b border-slate-200 text-left text-xs uppercase text-slate-500">
                      <th className="py-2 pr-3">Produto</th>
                      <th className="py-2 pr-3">Tamanho</th>
                      <th className="py-2 pr-3">Cor</th>
                      <th className="py-2 pr-3">Qtd.</th>
                      <th className="py-2 text-right">Valor unitário</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {selectedOrder.items.map((item) => (
                      <tr key={item.id}>
                        <td className="py-2 pr-3 font-medium text-slate-800">
                          {item.productNameSnapshot}
                        </td>
                        <td className="py-2 pr-3 text-slate-600">{item.size}</td>
                        <td className="py-2 pr-3 text-slate-600">{item.color || "—"}</td>
                        <td className="py-2 pr-3 text-slate-600">{item.quantity}</td>
                        <td className="whitespace-nowrap py-2 text-right text-slate-700">
                          {formatCurrency(item.unitPriceCentsSnapshot / 100)}
                        </td>
                      </tr>
                    ))}
                    {selectedOrder.items.length === 0 && (
                      <tr>
                        <td colSpan={5} className="py-3 text-center text-slate-500">
                          Nenhum item registrado neste pedido.
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </section>

            <div className="grid gap-4 sm:grid-cols-2">
              <section className="rounded-md border border-slate-200 p-4">
                <h3 className="mb-3 text-sm font-semibold uppercase tracking-wide text-slate-500">
                  Resumo financeiro
                </h3>
                <dl className="space-y-2 text-sm">
                  <div className="flex justify-between">
                    <dt className="text-slate-600">Subtotal</dt>
                    <dd className="text-slate-800">
                      {formatCurrency(
                        Math.max(
                          0,
                          selectedOrder.totalAmountCents -
                            selectedOrder.shippingFeeCents +
                            (selectedOrder.discountCents ?? 0)
                        ) / 100
                      )}
                    </dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-600">
                      Desconto
                      {selectedOrder.couponCode ? ` (${selectedOrder.couponCode})` : ""}
                    </dt>
                    <dd className="text-slate-800">
                      -{formatCurrency((selectedOrder.discountCents ?? 0) / 100)}
                    </dd>
                  </div>
                  <div className="flex justify-between">
                    <dt className="text-slate-600">Frete</dt>
                    <dd className="text-slate-800">
                      {selectedOrder.shippingFeeCents === 0
                        ? "Grátis"
                        : formatCurrency(selectedOrder.shippingFeeCents / 100)}
                    </dd>
                  </div>
                  <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-bold">
                    <dt>Total</dt>
                    <dd>{formatCurrency(selectedOrder.totalAmountCents / 100)}</dd>
                  </div>
                </dl>
              </section>

              <section className="space-y-4 rounded-md border border-slate-200 p-4">
                <div>
                  <h3 className="mb-1 text-sm font-semibold uppercase tracking-wide text-slate-500">
                    Pagamento
                  </h3>
                  <p className="text-xs text-slate-500">ID do pagamento (Mercado Pago)</p>
                  <p className="break-all text-sm font-medium text-slate-800">
                    {selectedOrder.paymentGatewayId || "Não informado"}
                  </p>
                </div>

                <div>
                  <label
                    htmlFor="admin-order-status"
                    className="mb-1 block text-sm font-semibold uppercase tracking-wide text-slate-500"
                  >
                    Status do pedido
                  </label>
                  <select
                    id="admin-order-status"
                    value={selectedOrder.status}
                    disabled={updatingStatus}
                    onChange={(event) =>
                      void handleStatusChange(
                        selectedOrder.id,
                        event.target.value as OrderStatus
                      )
                    }
                    className="block w-full rounded-md border border-slate-300 bg-white p-2 text-sm disabled:opacity-60"
                  >
                    <option value="PENDING">Pendente</option>
                    <option value="PAID">Pago</option>
                    <option value="SHIPPED">Enviado</option>
                    <option value="DELIVERED">Entregue</option>
                    <option value="CANCELLED">Cancelado</option>
                  </select>
                </div>
              </section>
            </div>

            <DialogFooter>
              <DialogClose asChild>
                <button
                  type="button"
                  className="rounded-md border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-100"
                >
                  Fechar
                </button>
              </DialogClose>
            </DialogFooter>
          </DialogContent>
        )}
      </Dialog>
    </div>
  );
}
