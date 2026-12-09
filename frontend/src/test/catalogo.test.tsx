import { createElement, type ComponentType, type ReactNode } from "react";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { Route as CatalogoRoute } from "@/routes/catalogo";
import { getProductBySlug, getProducts } from "@/services/productService";
import type { Product } from "@/types/product";

const { getCategoriesMock } = vi.hoisted(() => ({ getCategoriesMock: vi.fn() }));

vi.mock("@/services/categoryService", () => ({
  getCategories: getCategoriesMock,
}));

const apiCategories = [
  { id: "cat-1", name: "Anéis", slug: "aneis", isActive: true },
  { id: "cat-2", name: "Colares", slug: "colares", isActive: true },
  { id: "cat-3", name: "Brincos", slug: "brincos", isActive: true },
  { id: "cat-4", name: "Pulseiras", slug: "pulseiras", isActive: true },
];

const { navigateMock, searchState } = vi.hoisted(() => ({
  navigateMock: vi.fn(),
  searchState: { current: {} as { busca?: string; categoria?: string } },
}));

vi.mock("@tanstack/react-router", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@tanstack/react-router")>();
  const React = await import("react");

  return {
    ...actual,
    useNavigate: () => navigateMock,
    Link: ({
      to,
      params,
      children,
      ...rest
    }: {
      to?: unknown;
      params?: Record<string, unknown>;
      children?: ReactNode;
    } & Record<string, unknown>) => {
      const { activeOptions: _activeOptions, search: _search, ...domProps } = rest;
      void _activeOptions;
      void _search;

      const slug = params && typeof params["slug"] === "string" ? params["slug"] : "";
      const href = typeof to === "string" ? to.replace("$slug", slug) : "#";

      return React.createElement("a", { href, ...domProps }, children);
    },
  };
});

vi.mock("@/components/ui/select", async () => {
  const React = await import("react");

  return {
    Select: ({
      value,
      onValueChange,
      children,
    }: {
      value?: string;
      onValueChange?: (value: string) => void;
      children?: ReactNode;
    }) =>
      React.createElement(
        "select",
        {
          "aria-label": "Ordenar",
          value,
          onChange: (event: { target: { value: string } }) => onValueChange?.(event.target.value),
        },
        children
      ),
    SelectTrigger: () => null,
    SelectValue: () => null,
    SelectContent: ({ children }: { children?: ReactNode }) =>
      React.createElement(React.Fragment, null, children),
    SelectItem: ({ value, children }: { value: string; children?: ReactNode }) =>
      React.createElement("option", { value }, children),
  };
});

vi.mock("@/components/ui/sheet", async () => {
  const React = await import("react");

  return {
    Sheet: ({ children }: { children?: ReactNode }) =>
      React.createElement(React.Fragment, null, children),
    SheetTrigger: ({ children }: { children?: ReactNode }) =>
      React.createElement(React.Fragment, null, children),
    SheetContent: () => null,
    SheetHeader: ({ children }: { children?: ReactNode }) =>
      React.createElement(React.Fragment, null, children),
    SheetTitle: ({ children }: { children?: ReactNode }) =>
      React.createElement(React.Fragment, null, children),
  };
});

const CatalogPage = CatalogoRoute.options.component as ComponentType;

const makeProduct = (
  overrides: Partial<Product> & Pick<Product, "id" | "name" | "priceCents">
): Product => ({
  sku: `SKU-${overrides.id}`,
  slug: overrides.id,
  description: "Peça de teste",
  material: "Prata 925",
  imageUrl: "https://example.com/joia.jpg",
  stockQuantity: 10,
  isActive: true,
  categoryName: "Anéis",
  categorySlug: "aneis",
  ...overrides,
});

const anel = makeProduct({ id: "prod-1", name: "Anel Lua", priceCents: 5000 });
const colar = makeProduct({ id: "prod-2", name: "Colar Sol", priceCents: 30000 });
const brinco = makeProduct({ id: "prod-3", name: "Brinco Mar", priceCents: 90000 });

const jsonResponse = (body: unknown, status = 200): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });

const pageResponse = (content: Product[]): Response =>
  jsonResponse({
    content,
    totalElements: content.length,
    totalPages: 1,
    number: 0,
    size: 50,
  });

const fetchMock = vi.fn();

const firstCall = (): [string, RequestInit] => {
  const call = fetchMock.mock.calls[0];

  if (!call) throw new Error("fetch não foi chamado");

  return call as [string, RequestInit];
};

const calledUrls = (): URL[] =>
  fetchMock.mock.calls.map((call) => new URL(String(call[0])));

const namesInOrder = (): (string | null)[] =>
  screen
    .getAllByText(/^(Anel Lua|Colar Sol|Brinco Mar)$/)
    .map((element) => element.textContent);

beforeEach(() => {
  navigateMock.mockReset();
  searchState.current = {};
  fetchMock.mockReset();
  getCategoriesMock.mockReset();
  getCategoriesMock.mockResolvedValue(apiCategories);
  vi.stubGlobal("fetch", fetchMock);
  vi.spyOn(CatalogoRoute, "useSearch").mockImplementation(() => searchState.current as never);
});

describe("getProducts", () => {
  it("mantém a assinatura legada (page, size)", async () => {
    fetchMock.mockResolvedValueOnce(pageResponse([]));

    await getProducts(0, 4);
    const [url] = firstCall();
    const parsed = new URL(url);

    expect(parsed.pathname.endsWith("/products")).toBe(true);
    expect(parsed.searchParams.get("page")).toBe("0");
    expect(parsed.searchParams.get("size")).toBe("4");
    expect(parsed.searchParams.get("name")).toBeNull();
    expect(parsed.searchParams.get("categorySlug")).toBeNull();
  });

  it("envia filtros de name e categorySlug com trim", async () => {
    fetchMock.mockResolvedValueOnce(pageResponse([]));

    await getProducts({ page: 1, size: 20, name: "  anel  ", categorySlug: " aneis " });
    const [url] = firstCall();
    const parsed = new URL(url);

    expect(parsed.searchParams.get("page")).toBe("1");
    expect(parsed.searchParams.get("size")).toBe("20");
    expect(parsed.searchParams.get("name")).toBe("anel");
    expect(parsed.searchParams.get("categorySlug")).toBe("aneis");
  });
});

describe("getProductBySlug", () => {
  it("converte 404 em Error NOT_FOUND", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ message: "Produto não encontrado" }, 404));

    await expect(getProductBySlug("nao-existe")).rejects.toThrow("NOT_FOUND");
  });

  it("retorna o detalhe quando encontrado", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ ...anel, sizes: [] }));

    await expect(getProductBySlug(anel.slug)).resolves.toMatchObject({ name: "Anel Lua" });
  });
});

describe("CatalogPage — filtros e ordenação", () => {
  it("carrega a coleção sem filtros", async () => {
    fetchMock.mockResolvedValueOnce(pageResponse([colar, brinco, anel]));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Colar Sol")).toBeInTheDocument();
    expect(screen.getByText("3 peças")).toBeInTheDocument();

    const [url] = firstCall();
    const parsed = new URL(url);
    expect(parsed.searchParams.get("name")).toBeNull();
    expect(parsed.searchParams.get("categorySlug")).toBeNull();
  });

  it("aplica categorySlug vindo da URL", async () => {
    searchState.current = { categoria: "aneis" };
    fetchMock.mockResolvedValueOnce(pageResponse([anel]));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Anel Lua")).toBeInTheDocument();
    expect(new URL(firstCall()[0]).searchParams.get("categorySlug")).toBe("aneis");
    expect(screen.getAllByText("Anéis").length).toBeGreaterThan(0);
  });

  it("envia name quando há busca na URL", async () => {
    searchState.current = { busca: "lua" };
    fetchMock.mockResolvedValueOnce(pageResponse([anel]));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Anel Lua")).toBeInTheDocument();
    expect(new URL(firstCall()[0]).searchParams.get("name")).toBe("lua");
    expect(screen.getByText(/Resultados para/)).toBeInTheDocument();
  });

  it("consolida produtos únicos ao selecionar 2+ categorias", async () => {
    searchState.current = { categoria: "aneis,colares" };
    fetchMock
      .mockResolvedValueOnce(pageResponse([anel, colar]))
      .mockResolvedValueOnce(pageResponse([colar]));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Anel Lua")).toBeInTheDocument();
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));

    expect(calledUrls().map((url) => url.searchParams.get("categorySlug"))).toEqual([
      "aneis",
      "colares",
    ]);
    expect(screen.getAllByText("Colar Sol")).toHaveLength(1);
    expect(screen.getByText("2 peças")).toBeInTheDocument();
  });

  it("sincroniza o checkbox de categoria com a query string", async () => {
    fetchMock.mockResolvedValueOnce(pageResponse([colar]));

    render(createElement(CatalogPage));
    await screen.findByText("Colar Sol");

    const user = userEvent.setup();
    await user.click(screen.getByRole("checkbox", { name: "Anéis" }));

    expect(navigateMock).toHaveBeenCalledWith({
      to: "/catalogo",
      search: { categoria: "aneis" },
      resetScroll: false,
    });
  });

  it("filtra por preço máximo no client", async () => {
    fetchMock.mockResolvedValueOnce(pageResponse([colar, brinco, anel]));

    render(createElement(CatalogPage));
    await screen.findByText("Brinco Mar");

    fireEvent.change(screen.getByLabelText("Preço máximo"), { target: { value: "50000" } });

    expect(screen.queryByText("Brinco Mar")).not.toBeInTheDocument();
    expect(screen.getByText("Colar Sol")).toBeInTheDocument();
    expect(screen.getByText("Anel Lua")).toBeInTheDocument();
    expect(screen.getByText("2 peças")).toBeInTheDocument();
  });

  it("usa Menor preço como ordenação padrão e não oferece Destaques", async () => {
    fetchMock.mockResolvedValueOnce(pageResponse([colar, brinco, anel]));

    render(createElement(CatalogPage));
    await screen.findByText("Colar Sol");

    const select = screen.getByRole("combobox", { name: "Ordenar" });

    expect(select).toHaveValue("price-asc");
    expect(screen.queryByText("Destaques")).not.toBeInTheDocument();
    expect(screen.queryByRole("option", { name: "Destaques" })).not.toBeInTheDocument();
    expect(screen.getByRole("option", { name: "Menor preço" })).toBeInTheDocument();
    expect(screen.getByRole("option", { name: "Maior preço" })).toBeInTheDocument();
    expect(namesInOrder()).toEqual(["Anel Lua", "Colar Sol", "Brinco Mar"]);
  });

  it("ordena por menor e maior preço", async () => {
    fetchMock.mockResolvedValueOnce(pageResponse([colar, brinco, anel]));

    render(createElement(CatalogPage));
    await screen.findByText("Colar Sol");

    const user = userEvent.setup();
    const select = screen.getByRole("combobox", { name: "Ordenar" });

    await user.selectOptions(select, "price-asc");
    expect(namesInOrder()).toEqual(["Anel Lua", "Colar Sol", "Brinco Mar"]);

    await user.selectOptions(select, "price-desc");
    expect(namesInOrder()).toEqual(["Brinco Mar", "Colar Sol", "Anel Lua"]);
  });

  it("exibe estado vazio amigável quando a busca não retorna nada", async () => {
    searchState.current = { busca: "inexistente" };
    fetchMock.mockResolvedValueOnce(pageResponse([]));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Nenhuma peça encontrada")).toBeInTheDocument();
    expect(
      screen.getAllByRole("button", { name: "Limpar filtros" }).length
    ).toBeGreaterThan(0);
  });

  it("exibe erro amigável e permite tentar novamente", async () => {
    fetchMock.mockRejectedValueOnce(new Error("falha de rede"));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Não foi possível carregar a coleção")).toBeInTheDocument();

    fetchMock.mockResolvedValueOnce(pageResponse([anel]));
    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Tentar novamente" }));

    expect(await screen.findByText("Anel Lua")).toBeInTheDocument();
  });

  it("limpa busca e filtros via navegação sem resetar o scroll", async () => {
    searchState.current = { busca: "lua", categoria: "aneis" };
    fetchMock.mockResolvedValueOnce(pageResponse([anel]));

    render(createElement(CatalogPage));
    await screen.findByText("Anel Lua");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Limpar filtros" }));

    expect(navigateMock).toHaveBeenCalledWith({
      to: "/catalogo",
      search: {},
      resetScroll: false,
    });
  });

  it("remove uma categoria sem resetar o scroll", async () => {
    searchState.current = { busca: "lua", categoria: "aneis" };
    fetchMock.mockResolvedValueOnce(pageResponse([anel]));

    render(createElement(CatalogPage));
    await screen.findByText("Anel Lua");

    const user = userEvent.setup();
    await user.click(screen.getByRole("checkbox", { name: "Anéis" }));

    expect(navigateMock).toHaveBeenCalledWith({
      to: "/catalogo",
      search: { busca: "lua" },
      resetScroll: false,
    });
  });

  it("limpa apenas a busca sem resetar o scroll", async () => {
    searchState.current = { busca: "lua", categoria: "aneis" };
    fetchMock.mockResolvedValueOnce(pageResponse([anel]));

    render(createElement(CatalogPage));
    await screen.findByText("Anel Lua");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Limpar busca" }));

    expect(navigateMock).toHaveBeenCalledWith({
      to: "/catalogo",
      search: { categoria: "aneis" },
      resetScroll: false,
    });
  });
});

describe("CatalogPage — categorias dinâmicas", () => {
  it("renderiza categorias ativas vindas da API", async () => {
    getCategoriesMock.mockResolvedValueOnce([
      ...apiCategories,
      { id: "cat-5", name: "Broches", slug: "broches", isActive: true },
    ]);
    fetchMock.mockResolvedValueOnce(pageResponse([anel]));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Anel Lua")).toBeInTheDocument();

    const user = userEvent.setup();
    await user.click(await screen.findByRole("checkbox", { name: "Broches" }));

    expect(navigateMock).toHaveBeenCalledWith({
      to: "/catalogo",
      search: { categoria: "broches" },
      resetScroll: false,
    });
  });

  it("mantém o fallback quando a API de categorias falha", async () => {
    getCategoriesMock.mockRejectedValueOnce(new Error("offline"));
    fetchMock.mockResolvedValueOnce(pageResponse([anel]));

    render(createElement(CatalogPage));

    expect(await screen.findByText("Anel Lua")).toBeInTheDocument();
    expect(screen.getByRole("checkbox", { name: "Anéis" })).toBeInTheDocument();
  });

  it("aceita qualquer slug válido da URL mesmo fora da lista estática", async () => {
    searchState.current = { categoria: "broches" };
    fetchMock.mockResolvedValueOnce(pageResponse([]));

    render(createElement(CatalogPage));

    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    expect(new URL(firstCall()[0]).searchParams.get("categorySlug")).toBe("broches");
  });
});
