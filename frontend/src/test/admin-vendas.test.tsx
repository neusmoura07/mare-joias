import { createElement, type ComponentType } from "react";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as VendasRoute, type AdminOrder } from "@/routes/admin.vendas";

const VendasAdmin = VendasRoute.options.component as ComponentType;

const jsonResponse = (body: unknown, status = 200): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });

const fetchMock = vi.fn();

const validToken = (): string => {
  const payload = btoa(
    JSON.stringify({
      sub: "admin@mare.com",
      role: "ADMIN",
      exp: Math.floor(Date.now() / 1000) + 3600,
    })
  )
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");

  return `header.${payload}.signature`;
};

const storeValidSession = (): string => {
  const token = validToken();
  window.localStorage.setItem(TOKEN_STORAGE_KEY, token);
  return token;
};

const pendingOrder: AdminOrder = {
  id: "11111111-1111-1111-1111-111111111111",
  status: "PENDING",
  totalAmountCents: 9700,
  shippingFeeCents: 700,
  discountCents: 1000,
  couponCode: "BEMVINDO10",
  shippingAddress: "Rua das Conchas, 10 — CEP 57000-000",
  paymentGatewayId: "MP-99887766",
  customerName: "Ana Souza",
  customerEmail: "ana@example.com",
  createdAt: "2026-12-15T14:30:00",
  items: [
    {
      id: "item-1",
      productNameSnapshot: "Anel Maré",
      unitPriceCentsSnapshot: 5000,
      size: "16",
      color: "Prata",
      quantity: 2,
    },
  ],
};

const paidOrder: AdminOrder = {
  id: "22222222-2222-2222-2222-222222222222",
  status: "PAID",
  totalAmountCents: 15000,
  shippingFeeCents: 0,
  discountCents: 0,
  couponCode: null,
  shippingAddress: "Av. Atlântica, 100 — CEP 20040-020",
  paymentGatewayId: "MP-11223344",
  customerName: "Bruno Lima",
  customerEmail: "bruno@example.com",
  createdAt: "2026-12-14T10:00:00",
  items: [
    {
      id: "item-2",
      productNameSnapshot: "Colar Lua",
      unitPriceCentsSnapshot: 7500,
      size: "Único",
      color: null,
      quantity: 2,
    },
  ],
};

const deliveredOrder: AdminOrder = {
  id: "33333333-3333-3333-3333-333333333333",
  status: "DELIVERED",
  totalAmountCents: 12000,
  shippingFeeCents: 1200,
  discountCents: 0,
  couponCode: null,
  shippingAddress: "Rua do Sol, 50 — CEP 57000-100",
  paymentGatewayId: "MP-55667788",
  customerName: "Carla Dias",
  customerEmail: "carla@example.com",
  createdAt: "2026-12-10T09:15:00",
  items: [],
};

const mockOrdersApi = (orders: AdminOrder[], onPatch?: () => Response | Promise<Response>): void => {
  fetchMock.mockImplementation((input: unknown, init?: RequestInit) => {
    const url = String(input);
    const method = init?.method ?? "GET";

    if (url.endsWith("/admin/orders") && method === "GET") {
      return Promise.resolve(jsonResponse(orders));
    }

    if (url.includes("/admin/orders/") && url.endsWith("/status") && method === "PATCH") {
      return Promise.resolve(onPatch ? onPatch() : new Response(null, { status: 204 }));
    }

    return Promise.reject(new Error(`Chamada inesperada: ${method} ${url}`));
  });
};

beforeEach(() => {
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});

describe("AdminVendas", () => {
  it("lista pedidos com cliente, badges traduzidas e contadores por status", async () => {
    storeValidSession();
    mockOrdersApi([pendingOrder, paidOrder, deliveredOrder]);

    render(createElement(VendasAdmin));

    const table = await screen.findByRole("table", { name: "Pedidos" });
    const tableQueries = within(table);

    expect(tableQueries.getByText("Ana Souza")).toBeInTheDocument();
    expect(tableQueries.getByText("ana@example.com")).toBeInTheDocument();
    expect(tableQueries.getByText("Bruno Lima")).toBeInTheDocument();
    expect(tableQueries.getByText("Carla Dias")).toBeInTheDocument();

    expect(tableQueries.getByText("Pendente")).toBeInTheDocument();
    expect(tableQueries.getByText("Pago")).toBeInTheDocument();
    expect(tableQueries.getByText("Entregue")).toBeInTheDocument();

    expect(screen.getByRole("button", { name: /Todos/ })).toHaveTextContent("3");
    expect(screen.getByRole("button", { name: /Pendentes/ })).toHaveTextContent("1");
    expect(screen.getByRole("button", { name: /Pagos/ })).toHaveTextContent("1");
    expect(screen.getByRole("button", { name: /Enviados/ })).toHaveTextContent("0");
    expect(screen.getByRole("button", { name: /Entregues/ })).toHaveTextContent("1");
    expect(screen.getByRole("button", { name: /Cancelados/ })).toHaveTextContent("0");
  });

  it("filtra os pedidos pelas abas de status", async () => {
    storeValidSession();
    mockOrdersApi([pendingOrder, paidOrder, deliveredOrder]);

    const user = userEvent.setup();
    render(createElement(VendasAdmin));
    await screen.findByRole("table", { name: "Pedidos" });

    await user.click(screen.getByRole("button", { name: /Pagos/ }));

    expect(screen.getByText("Bruno Lima")).toBeInTheDocument();
    expect(screen.queryByText("Ana Souza")).not.toBeInTheDocument();
    expect(screen.queryByText("Carla Dias")).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Cancelados/ }));

    expect(
      screen.getByText("Nenhum pedido encontrado para os filtros selecionados.")
    ).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Todos/ }));

    expect(screen.getByText("Ana Souza")).toBeInTheDocument();
    expect(screen.getByText("Bruno Lima")).toBeInTheDocument();
    expect(screen.getByText("Carla Dias")).toBeInTheDocument();
  });

  it("busca rapidamente por nome do cliente, e-mail ou ID do pedido", async () => {
    storeValidSession();
    mockOrdersApi([pendingOrder, paidOrder, deliveredOrder]);

    const user = userEvent.setup();
    render(createElement(VendasAdmin));
    await screen.findByRole("table", { name: "Pedidos" });

    const searchInput = screen.getByPlaceholderText("Buscar por cliente, e-mail ou ID do pedido");

    await user.type(searchInput, "bruno");
    expect(screen.getByText("Bruno Lima")).toBeInTheDocument();
    expect(screen.queryByText("Ana Souza")).not.toBeInTheDocument();

    await user.clear(searchInput);
    await user.type(searchInput, "carla@example.com");
    expect(screen.getByText("Carla Dias")).toBeInTheDocument();
    expect(screen.queryByText("Bruno Lima")).not.toBeInTheDocument();

    await user.clear(searchInput);
    await user.type(searchInput, "11111111");
    expect(screen.getByText("Ana Souza")).toBeInTheDocument();
    expect(screen.queryByText("Carla Dias")).not.toBeInTheDocument();
  });

  it("abre o modal com todos os detalhes do pedido", async () => {
    storeValidSession();
    mockOrdersApi([pendingOrder, paidOrder, deliveredOrder]);

    const user = userEvent.setup();
    render(createElement(VendasAdmin));
    await screen.findByRole("table", { name: "Pedidos" });

    const row = screen.getByText("Ana Souza").closest("tr");

    if (!row) throw new Error("Linha do pedido não encontrada");

    await user.click(within(row).getByRole("button", { name: /Ver detalhes/ }));

    const dialog = await screen.findByRole("dialog");
    const dialogQueries = within(dialog);

    expect(dialogQueries.getByText("Ana Souza")).toBeInTheDocument();
    expect(dialogQueries.getByText("ana@example.com")).toBeInTheDocument();
    expect(dialogQueries.getByText("Rua das Conchas, 10 — CEP 57000-000")).toBeInTheDocument();

    expect(dialogQueries.getByText("Anel Maré")).toBeInTheDocument();
    expect(dialogQueries.getByText("16")).toBeInTheDocument();
    expect(dialogQueries.getByText("Prata")).toBeInTheDocument();
    expect(dialogQueries.getByText("2")).toBeInTheDocument();
    expect(dialogQueries.getByText("R$ 50,00")).toBeInTheDocument();

    expect(dialogQueries.getByText("Desconto (BEMVINDO10)")).toBeInTheDocument();
    expect(dialogQueries.getByText("-R$ 10,00")).toBeInTheDocument();
    expect(dialogQueries.getByText("R$ 7,00")).toBeInTheDocument();
    expect(dialogQueries.getByText("R$ 100,00")).toBeInTheDocument();
    expect(dialogQueries.getByText("R$ 97,00")).toBeInTheDocument();

    expect(dialogQueries.getByText("MP-99887766")).toBeInTheDocument();
    expect(dialogQueries.getByLabelText("Status do pedido")).toHaveValue("PENDING");
  });

  it("atualiza o status do pedido pelo modal e reflete na listagem", async () => {
    const token = storeValidSession();
    mockOrdersApi([pendingOrder, paidOrder, deliveredOrder]);

    const user = userEvent.setup();
    render(createElement(VendasAdmin));
    await screen.findByRole("table", { name: "Pedidos" });

    const row = screen.getByText("Ana Souza").closest("tr");

    if (!row) throw new Error("Linha do pedido não encontrada");

    await user.click(within(row).getByRole("button", { name: /Ver detalhes/ }));

    const dialog = await screen.findByRole("dialog");
    const statusSelect = within(dialog).getByLabelText("Status do pedido");

    await user.selectOptions(statusSelect, "SHIPPED");

    await waitFor(() =>
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining(`/admin/orders/${pendingOrder.id}/status`),
        expect.objectContaining({
          method: "PATCH",
          body: JSON.stringify({ status: "SHIPPED" }),
          headers: expect.objectContaining({ Authorization: `Bearer ${token}` }),
        })
      )
    );

    expect(await screen.findByText("Status do pedido atualizado com sucesso.")).toBeInTheDocument();
    expect(statusSelect).toHaveValue("SHIPPED");

    await user.click(within(dialog).getByRole("button", { name: "Fechar" }));

    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());

    const updatedRow = screen.getByText("Ana Souza").closest("tr");

    if (!updatedRow) throw new Error("Linha do pedido não encontrada");

    expect(within(updatedRow).getByText("Enviado")).toBeInTheDocument();
  });

  it("exibe erro amigável quando o carregamento falha", async () => {
    storeValidSession();
    fetchMock.mockResolvedValue(jsonResponse({ message: "Falha ao carregar pedidos." }, 500));

    render(createElement(VendasAdmin));

    expect(await screen.findByRole("alert")).toHaveTextContent("Falha ao carregar pedidos.");
  });
});
