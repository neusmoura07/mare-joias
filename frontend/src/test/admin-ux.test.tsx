import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { ProductTable, type Product } from "@/components/admin/ProductTable";
import { Route as DashboardRoute } from "@/routes/admin.index";
import type { OrderDto, ProductSummaryDto } from "@/services/api";

const { navigateMock } = vi.hoisted(() => ({ navigateMock: vi.fn() }));

vi.mock("@tanstack/react-router", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@tanstack/react-router")>();
  const React = await import("react");

  return {
    ...actual,
    useNavigate: () => navigateMock,
    Link: ({
      to,
      children,
      ...rest
    }: {
      to?: unknown;
      children?: ReactNode;
    } & Record<string, unknown>) => {
      const { params: _params, search: _search, activeOptions: _activeOptions, ...domProps } = rest;
      void _params;
      void _search;
      void _activeOptions;

      return React.createElement(
        "a",
        { href: typeof to === "string" ? to : "#", ...domProps },
        children
      );
    },
  };
});

const AdminDashboard = DashboardRoute.options.component as ComponentType;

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

const storeValidSession = (): void => {
  window.localStorage.setItem(TOKEN_STORAGE_KEY, validToken());
};

const summaryCard = (label: string): HTMLElement => {
  const element = screen.getByText(label).closest("div.rounded-lg");

  if (!(element instanceof HTMLElement)) throw new Error(`Card não encontrado: ${label}`);

  return element;
};

const dashboardOrder = (
  overrides: Pick<OrderDto, "id" | "status" | "totalAmountCents" | "createdAt">
): OrderDto => ({
  id: overrides.id,
  status: overrides.status,
  totalAmountCents: overrides.totalAmountCents,
  shippingFeeCents: 0,
  shippingAddress: "Rua das Conchas, 10",
  createdAt: overrides.createdAt,
  items: [],
});

const dashboardProduct = (
  overrides: Pick<ProductSummaryDto, "id" | "name" | "isActive" | "stockQuantity">
): ProductSummaryDto => ({
  id: overrides.id,
  sku: `SKU-${overrides.id}`,
  name: overrides.name,
  slug: overrides.id,
  description: "Peça de teste",
  material: "Prata 925",
  priceCents: 10000,
  imageUrl: null,
  stockQuantity: overrides.stockQuantity,
  isActive: overrides.isActive,
  categoryName: "Anéis",
  categorySlug: "aneis",
});

const productsPage = (products: ProductSummaryDto[]): Response =>
  jsonResponse({
    content: products,
    totalElements: products.length,
    totalPages: 1,
    number: 0,
    size: 50,
  });

const tableProduct = (overrides: Partial<Product> & Pick<Product, "id" | "name" | "sku">): Product => ({
  priceCents: 19900,
  stockQuantity: 5,
  imageUrl: null,
  isActive: true,
  isFeatured: false,
  categoryName: "Anéis",
  ...overrides,
});

beforeEach(() => {
  navigateMock.mockReset();
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});

describe("AdminDashboard — filtro de período", () => {
  const now = new Date();
  const todayIso = now.toISOString();
  const monthDate = new Date(
    now.getFullYear(),
    now.getMonth(),
    now.getDate() === 1 ? 15 : 1,
    12,
    0,
    0
  );
  const yearDate = new Date(now.getFullYear(), (now.getMonth() + 6) % 12, 10, 12, 0, 0);
  const previousYearDate = new Date(now.getFullYear() - 1, 5, 10, 12, 0, 0);

  const orders = [
    dashboardOrder({
      id: "o-today",
      status: "PAID",
      totalAmountCents: 10000,
      createdAt: todayIso,
    }),
    dashboardOrder({
      id: "o-month",
      status: "SHIPPED",
      totalAmountCents: 5000,
      createdAt: monthDate.toISOString(),
    }),
    dashboardOrder({
      id: "o-year",
      status: "PENDING",
      totalAmountCents: 7000,
      createdAt: yearDate.toISOString(),
    }),
    dashboardOrder({
      id: "o-previous-year",
      status: "CANCELLED",
      totalAmountCents: 3000,
      createdAt: previousYearDate.toISOString(),
    }),
  ];

  const products = [
    dashboardProduct({ id: "p1", name: "Anel A", isActive: true, stockQuantity: 5 }),
    dashboardProduct({ id: "p2", name: "Colar B", isActive: true, stockQuantity: 0 }),
    dashboardProduct({ id: "p3", name: "Brinco C", isActive: false, stockQuantity: 3 }),
  ];

  const setup = () => {
    storeValidSession();

    fetchMock.mockImplementation((input: unknown) => {
      const url = String(input);

      if (url.includes("/admin/orders")) return Promise.resolve(jsonResponse(orders));
      if (url.includes("/products/todos")) return Promise.resolve(productsPage(products));

      return Promise.resolve(jsonResponse({}, 404));
    });

    render(createElement(AdminDashboard));
  };

  it("usa 'Todos' por padrão e soma todo o histórico", async () => {
    setup();

    await screen.findByText("R$ 150,00");

    expect(screen.getByRole("button", { name: "Todos" })).toHaveAttribute(
      "aria-pressed",
      "true"
    );
    expect(within(summaryCard("Total de pedidos")).getByText("4")).toBeInTheDocument();
    expect(within(summaryCard("Receita confirmada")).getByText("R$ 150,00")).toBeInTheDocument();
    expect(within(summaryCard("Ticket médio")).getByText("R$ 75,00")).toBeInTheDocument();
    expect(within(summaryCard("Pedidos pendentes")).getByText("1")).toBeInTheDocument();
  });

  it("recalcula os indicadores ao filtrar por Dia, Mês e Ano", async () => {
    setup();
    await screen.findByText("R$ 150,00");

    const user = userEvent.setup();

    await user.click(screen.getByRole("button", { name: "Dia" }));
    expect(within(summaryCard("Total de pedidos")).getByText("1")).toBeInTheDocument();
    expect(within(summaryCard("Receita confirmada")).getByText("R$ 100,00")).toBeInTheDocument();
    expect(within(summaryCard("Ticket médio")).getByText("R$ 100,00")).toBeInTheDocument();
    expect(within(summaryCard("Pedidos pendentes")).getByText("0")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Mês" }));
    expect(within(summaryCard("Total de pedidos")).getByText("2")).toBeInTheDocument();
    expect(within(summaryCard("Receita confirmada")).getByText("R$ 150,00")).toBeInTheDocument();
    expect(within(summaryCard("Ticket médio")).getByText("R$ 75,00")).toBeInTheDocument();
    expect(within(summaryCard("Pedidos pendentes")).getByText("0")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Ano" }));
    expect(within(summaryCard("Total de pedidos")).getByText("3")).toBeInTheDocument();
    expect(within(summaryCard("Receita confirmada")).getByText("R$ 150,00")).toBeInTheDocument();
    expect(within(summaryCard("Pedidos pendentes")).getByText("1")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Todos" }));
    expect(within(summaryCard("Total de pedidos")).getByText("4")).toBeInTheDocument();
  });
});

describe("ProductTable — busca rápida e filtro por status", () => {
  const produtos = [
    tableProduct({ id: "1", name: "Anel Maré", sku: "AN-001", isFeatured: true }),
    tableProduct({ id: "2", name: "Brinco Sol", sku: "BR-002" }),
    tableProduct({ id: "3", name: "Colar Lua", sku: "CL-003", isActive: false }),
  ];

  const renderTable = () =>
    render(
      createElement(ProductTable, {
        produtos,
        loading: false,
        onActivate: vi.fn(),
        onDeactivate: vi.fn(),
      })
    );

  it("filtra por nome e por SKU, mantendo o badge de Lançamento", async () => {
    renderTable();

    expect(screen.getByText("Anel Maré")).toBeInTheDocument();
    expect(screen.getByText("Brinco Sol")).toBeInTheDocument();
    expect(screen.getByText("Colar Lua")).toBeInTheDocument();
    expect(screen.getByText("Lançamento")).toBeInTheDocument();

    const user = userEvent.setup();
    const search = screen.getByLabelText("Buscar por nome ou SKU");

    await user.type(search, "brinco");
    expect(screen.getByText("Brinco Sol")).toBeInTheDocument();
    expect(screen.queryByText("Anel Maré")).not.toBeInTheDocument();
    expect(screen.queryByText("Colar Lua")).not.toBeInTheDocument();

    await user.clear(search);
    await user.type(search, "CL-003");
    expect(screen.getByText("Colar Lua")).toBeInTheDocument();
    expect(screen.queryByText("Brinco Sol")).not.toBeInTheDocument();
  });

  it("filtra por status Ativos e Inativos e limpa os filtros", async () => {
    renderTable();

    const user = userEvent.setup();
    const statusFilter = screen.getByLabelText("Status");

    await user.selectOptions(statusFilter, "Inativos");
    expect(screen.getByText("Colar Lua")).toBeInTheDocument();
    expect(screen.queryByText("Anel Maré")).not.toBeInTheDocument();
    expect(screen.queryByText("Brinco Sol")).not.toBeInTheDocument();

    await user.selectOptions(statusFilter, "Ativos");
    expect(screen.getByText("Anel Maré")).toBeInTheDocument();
    expect(screen.getByText("Brinco Sol")).toBeInTheDocument();
    expect(screen.queryByText("Colar Lua")).not.toBeInTheDocument();

    await user.type(screen.getByLabelText("Buscar por nome ou SKU"), "inexistente");
    expect(screen.getByText("Nenhuma joia corresponde aos filtros selecionados.")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: /Limpar filtros/ }));
    await waitFor(() => expect(screen.getByLabelText("Status")).toHaveValue("all"));
    expect(screen.getByLabelText("Buscar por nome ou SKU")).toHaveValue("");
    expect(screen.getByText("Colar Lua")).toBeInTheDocument();
  });
});
