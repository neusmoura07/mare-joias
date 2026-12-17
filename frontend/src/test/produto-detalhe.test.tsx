import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { Route as ProdutoRoute } from "@/routes/produto.$slug";
import type { ProductDetail } from "@/types/product";

const { getShippingConfigMock } = vi.hoisted(() => ({ getShippingConfigMock: vi.fn() }));

vi.mock("@/services/shippingService", () => ({
  getShippingConfig: getShippingConfigMock,
}));

vi.mock("@/contexts/cart-context", () => ({
  useCart: () => ({ addItem: vi.fn() }),
}));

vi.mock("@tanstack/react-router", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@tanstack/react-router")>();
  const React = await import("react");

  return {
    ...actual,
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

const ProductPage = ProdutoRoute.options.component as ComponentType;

const makeProduct = (
  overrides: Partial<ProductDetail> & { materialName?: string | null } = {}
): ProductDetail =>
  ({
    id: "prod-1",
    sku: "SKU-1",
    name: "Anel Maré",
    slug: "anel-mare",
    description: "Anel de teste",
    material: "Prata 925",
    priceCents: 15000,
    imageUrl: "https://example.com/anel.jpg",
    stockQuantity: 1,
    isActive: true,
    categoryName: "Prata 925",
    categorySlug: "prata-925",
    sizes: [{ id: "size-1", sizeName: "Único", stockQuantity: 1 }],
    ...overrides,
  }) as ProductDetail;

const renderProduct = (product: ProductDetail): void => {
  vi.spyOn(ProdutoRoute, "useLoaderData").mockReturnValue({
    product,
    relatedProducts: [],
  } as never);

  render(createElement(ProductPage));
};

beforeEach(() => {
  getShippingConfigMock.mockReset();
  getShippingConfigMock.mockResolvedValue({
    freeShippingEnabled: true,
    freeShippingMinCents: 19999,
  });
});

describe("ProductPage — estoque e garantia Prata 925", () => {
  it("não exibe o aviso de baixo estoque mesmo com 1 unidade disponível", async () => {
    renderProduct(
      makeProduct({
        sizes: [{ id: "size-1", sizeName: "Único", stockQuantity: 1 }],
      })
    );

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();
    expect(screen.queryByText(/Restam apenas/i)).not.toBeInTheDocument();
    expect(screen.getByText("Garantia exclusiva para peças em Prata 925")).toBeInTheDocument();
  });

  it("não exibe o aviso de baixo estoque com 2 unidades disponíveis", async () => {
    renderProduct(
      makeProduct({
        sizes: [{ id: "size-1", sizeName: "Único", stockQuantity: 2 }],
      })
    );

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();
    expect(screen.queryByText(/Restam apenas/i)).not.toBeInTheDocument();
  });

  it("reconhece Prata 925 de forma case-insensitive em materialName", async () => {
    renderProduct(
      makeProduct({
        categoryName: "Anéis",
        material: "Outro material",
        materialName: "prata 925",
      })
    );

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();
    expect(screen.getByText("Garantia exclusiva para peças em Prata 925")).toBeInTheDocument();
  });

  it("não exibe o selo de garantia para produtos que não são de Prata 925", async () => {
    renderProduct(
      makeProduct({
        categoryName: "Semijoias",
        categorySlug: "semijoias",
        material: "Banhado a Ouro",
      })
    );

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();
    expect(
      screen.queryByText("Garantia exclusiva para peças em Prata 925")
    ).not.toBeInTheDocument();
    expect(screen.queryByText(/Garantia/i)).not.toBeInTheDocument();
  });

  it("exibe dinamicamente o valor configurado de frete grátis", async () => {
    getShippingConfigMock.mockResolvedValue({
      freeShippingEnabled: true,
      freeShippingMinCents: 25000,
    });

    renderProduct(makeProduct());

    expect(await screen.findByText("Frete grátis acima de R$ 250,00")).toBeInTheDocument();
  });

  it("não promete frete grátis quando a configuração está desativada", async () => {
    getShippingConfigMock.mockResolvedValue({
      freeShippingEnabled: false,
      freeShippingMinCents: 19999,
    });

    renderProduct(makeProduct());

    expect(await screen.findByText("Frete calculado no checkout")).toBeInTheDocument();
    expect(screen.queryByText(/Frete grátis acima de/)).not.toBeInTheDocument();
  });
});
