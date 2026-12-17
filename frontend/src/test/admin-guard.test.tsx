import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor, within } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as AdminRoute } from "@/routes/admin";
import { Route as DashboardRoute } from "@/routes/admin.index";
import type { OrderDto, ProductSummaryDto } from "@/services/api";

const { navigateMock } = vi.hoisted(() => ({ navigateMock: vi.fn() }));

vi.mock("@tanstack/react-router", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@tanstack/react-router")>();
  const React = await import("react");

  return {
    ...actual,
    useNavigate: () => navigateMock,
    Outlet: () => React.createElement("div", { "data-testid": "admin-outlet" }, "Conteúdo admin"),
    Link: ({
      to,
      children,
      ...rest
    }: {
      to?: unknown;
      children?: ReactNode;
    } & Record<string, unknown>) => {
      const { activeOptions: _activeOptions, search: _search, params: _params, ...domProps } = rest;
      void _activeOptions;
      void _search;
      void _params;

      return React.createElement(
        "a",
        { href: typeof to === "string" ? to : "#", ...domProps },
        children
      );
    },
  };
});

const AdminLayout = AdminRoute.options.component as ComponentType;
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

const productsPage = (products: ProductSummaryDto[]): Response =>
  jsonResponse({
    content: products,
    totalElements: products.length,
    totalPages: 1,
    number: 0,
    size: 50,
  });

const order = (overrides: Pick<OrderDto, "id" | "status" | "totalAmountCents">): OrderDto => ({
  id: overrides.id,
  status: overrides.status,
  totalAmountCents: overrides.totalAmountCents,
  shippingFeeCents: 0,
  shippingAddress: "Rua das Conchas, 10",
  createdAt: "2026-01-01T00:00:00Z",
  items: [],
});

const product = (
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

const summaryCard = (label: string): HTMLElement => {
  const element = screen.getByText(label).closest("div.rounded-lg");

  if (!(element instanceof HTMLElement)) throw new Error(`Card não encontrado: ${label}`);

  return element;
};

beforeEach(() => {
  navigateMock.mockReset();
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});

describe("AdminLayout — guarda RBAC", () => {
  it("mostra o estado de verificação sem expor sidebar nem Outlet", () => {
    storeValidSession();
    fetchMock.mockImplementation(() => new Promise<Response>(() => {}));

    render(createElement(AdminLayout));

    expect(screen.getByText("A verificar suas permissões...")).toBeInTheDocument();
    expect(screen.queryByText("Painel Administrativo")).not.toBeInTheDocument();
    expect(screen.queryByTestId("admin-outlet")).not.toBeInTheDocument();
  });

  it("libera sidebar e Outlet quando o backend autoriza", async () => {
    storeValidSession();
    fetchMock.mockImplementation(() => Promise.resolve(jsonResponse([])));

    render(createElement(AdminLayout));

    expect(await screen.findByText("Painel Administrativo")).toBeInTheDocument();
    expect(screen.getByText("Dashboard")).toBeInTheDocument();
    expect(screen.getByText("Gestão de Vendas")).toBeInTheDocument();
    expect(screen.getByTestId("admin-outlet")).toBeInTheDocument();
  });

  it("exibe 'Acesso restrito' em 403 sem expor o painel", async () => {
    storeValidSession();
    fetchMock.mockImplementation(() =>
      Promise.resolve(jsonResponse({ message: "Acesso negado" }, 403))
    );

    render(createElement(AdminLayout));

    expect(await screen.findByText("Acesso restrito")).toBeInTheDocument();
    expect(screen.queryByTestId("admin-outlet")).not.toBeInTheDocument();
    expect(screen.queryByText("Painel Administrativo")).not.toBeInTheDocument();
  });

  it("em 401 limpa o token e redireciona para /login", async () => {
    storeValidSession();
    fetchMock.mockImplementation(() =>
      Promise.resolve(jsonResponse({ message: "Sessão expirada" }, 401))
    );

    render(createElement(AdminLayout));

    await waitFor(() => {
      expect(navigateMock).toHaveBeenCalledWith({
        to: "/login",
        search: { redirect: "/admin" },
      });
    });
    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull();
    expect(screen.queryByTestId("admin-outlet")).not.toBeInTheDocument();
  });

  it("redireciona para /login quando não há sessão", async () => {
    fetchMock.mockImplementation(() => Promise.resolve(jsonResponse([])));

    render(createElement(AdminLayout));

    await waitFor(() => {
      expect(navigateMock).toHaveBeenCalledWith({
        to: "/login",
        search: { redirect: "/admin" },
      });
    });
  });

  it("abre e fecha o menu drawer mobile do painel administrativo", async () => {
    storeValidSession();
    fetchMock.mockImplementation(() => Promise.resolve(jsonResponse([])));

    render(createElement(AdminLayout));

    const openButton = await screen.findByRole("button", { name: "Abrir menu administrativo" });
    expect(screen.queryByRole("dialog", { name: "Menu administrativo" })).not.toBeInTheDocument();

    openButton.click();

    const drawer = await screen.findByRole("dialog", { name: "Menu administrativo" });
    expect(within(drawer).getByText("Gestão de Vendas")).toBeInTheDocument();

    within(drawer).getByRole("button", { name: "Fechar menu administrativo" }).click();

    await waitFor(() => {
      expect(screen.queryByRole("dialog", { name: "Menu administrativo" })).not.toBeInTheDocument();
    });
  });
});

describe("AdminDashboard — métricas", () => {
  it("calcula pedidos, receita, pendentes, ativos e sem estoque", async () => {
    storeValidSession();

    const orders = [
      order({ id: "o1", status: "PAID", totalAmountCents: 10000 }),
      order({ id: "o2", status: "SHIPPED", totalAmountCents: 2000 }),
      order({ id: "o3", status: "PENDING", totalAmountCents: 5000 }),
      order({ id: "o4", status: "CANCELLED", totalAmountCents: 7000 }),
    ];
    const products = [
      product({ id: "p1", name: "Anel A", isActive: true, stockQuantity: 5 }),
      product({ id: "p2", name: "Colar B", isActive: true, stockQuantity: 0 }),
      product({ id: "p3", name: "Brinco C", isActive: false, stockQuantity: 3 }),
    ];

    fetchMock.mockImplementation((input: unknown) => {
      const url = String(input);

      if (url.includes("/admin/orders")) return Promise.resolve(jsonResponse(orders));
      if (url.includes("/products/todos")) return Promise.resolve(productsPage(products));

      return Promise.resolve(jsonResponse({}, 404));
    });

    render(createElement(AdminDashboard));

    expect(await screen.findByText("R$ 120,00")).toBeInTheDocument();
    expect(within(summaryCard("Total de pedidos")).getByText("4")).toBeInTheDocument();
    expect(within(summaryCard("Pedidos pendentes")).getByText("1")).toBeInTheDocument();
    expect(within(summaryCard("Produtos ativos")).getByText("2")).toBeInTheDocument();
    expect(within(summaryCard("Sem estoque")).getByText("1")).toBeInTheDocument();
    expect(screen.getByText("Gestão de vendas")).toBeInTheDocument();
    expect(screen.getByText("Cadastrar nova joia")).toBeInTheDocument();
  });

  it("exibe erro amigável quando o carregamento falha", async () => {
    storeValidSession();
    fetchMock.mockImplementation(() =>
      Promise.resolve(jsonResponse({ message: "Falha ao carregar" }, 500))
    );

    render(createElement(AdminDashboard));

    expect(await screen.findByRole("alert")).toHaveTextContent("Falha ao carregar");
  });
});
