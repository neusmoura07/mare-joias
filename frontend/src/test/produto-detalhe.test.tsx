import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { Route as ProdutoRoute } from "@/routes/produto.$slug";
import type { ProductDetail } from "@/types/product";

const { getShippingConfigMock, addItemMock } = vi.hoisted(() => ({
  getShippingConfigMock: vi.fn(),
  addItemMock: vi.fn(),
}));

vi.mock("@/services/shippingService", () => ({
  getShippingConfig: getShippingConfigMock,
}));

vi.mock("@/contexts/cart-context", () => ({
  useCart: () => ({ addItem: addItemMock }),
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
  addItemMock.mockReset();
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

describe("ProductPage — galeria de imagens", () => {
  it("exibe miniaturas clicáveis e troca a imagem principal ao selecionar", async () => {
    const user = userEvent.setup();

    renderProduct(
      makeProduct({
        imageUrl: "https://example.com/anel-1.jpg",
        images: [
          { id: "img-1", imageUrl: "https://example.com/anel-1.jpg", displayOrder: 0 },
          { id: "img-2", imageUrl: "https://example.com/anel-2.jpg", displayOrder: 1 },
          { id: "img-3", imageUrl: "https://example.com/anel-3.jpg", displayOrder: 2 },
        ],
      })
    );

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();

    const mainImage = screen.getByRole("img", { name: "Anel Maré" });
    expect(mainImage).toHaveAttribute("src", "https://example.com/anel-1.jpg");
    expect(screen.getAllByRole("button", { name: /Ver imagem/ })).toHaveLength(3);

    const secondThumbnail = screen.getByRole("button", { name: "Ver imagem 2" });
    expect(secondThumbnail).toHaveAttribute("aria-pressed", "false");

    await user.click(secondThumbnail);

    expect(mainImage).toHaveAttribute("src", "https://example.com/anel-2.jpg");
    expect(secondThumbnail).toHaveAttribute("aria-pressed", "true");
  });

  it("navega entre as imagens com os botões anterior e próxima em ciclo", async () => {
    const user = userEvent.setup();

    renderProduct(
      makeProduct({
        imageUrl: "https://example.com/anel-1.jpg",
        images: [
          { id: "img-1", imageUrl: "https://example.com/anel-1.jpg", displayOrder: 0 },
          { id: "img-2", imageUrl: "https://example.com/anel-2.jpg", displayOrder: 1 },
          { id: "img-3", imageUrl: "https://example.com/anel-3.jpg", displayOrder: 2 },
        ],
      })
    );

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();

    const mainImage = screen.getByRole("img", { name: "Anel Maré" });
    const nextButton = screen.getByRole("button", { name: "Próxima imagem" });
    const previousButton = screen.getByRole("button", { name: "Imagem anterior" });

    await user.click(nextButton);
    expect(mainImage).toHaveAttribute("src", "https://example.com/anel-2.jpg");

    await user.click(nextButton);
    expect(mainImage).toHaveAttribute("src", "https://example.com/anel-3.jpg");

    await user.click(nextButton);
    expect(mainImage).toHaveAttribute("src", "https://example.com/anel-1.jpg");

    await user.click(previousButton);
    expect(mainImage).toHaveAttribute("src", "https://example.com/anel-3.jpg");
  });

  it("ordena a galeria por displayOrder e não duplica a foto de capa", async () => {
    const user = userEvent.setup();

    renderProduct(
      makeProduct({
        imageUrl: "https://example.com/anel-1.jpg",
        images: [
          { id: "img-2", imageUrl: "https://example.com/anel-2.jpg", displayOrder: 1 },
          { id: "img-1", imageUrl: "https://example.com/anel-1.jpg", displayOrder: 0 },
        ],
      })
    );

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();

    const thumbnails = screen.getAllByRole("button", { name: /Ver imagem/ });
    expect(thumbnails).toHaveLength(2);

    await user.click(screen.getByRole("button", { name: "Ver imagem 2" }));
    expect(screen.getByRole("img", { name: "Anel Maré" })).toHaveAttribute(
      "src",
      "https://example.com/anel-2.jpg"
    );
  });

  it("mantém a imagem única sem controles de galeria quando não há fotos adicionais", async () => {
    renderProduct(makeProduct({ imageUrl: "https://example.com/anel-unico.jpg" }));

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();

    expect(screen.getByRole("img", { name: "Anel Maré" })).toHaveAttribute(
      "src",
      "https://example.com/anel-unico.jpg"
    );
    expect(screen.queryByRole("button", { name: /Ver imagem/ })).toBeNull();
    expect(screen.queryByRole("button", { name: "Próxima imagem" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Imagem anterior" })).not.toBeInTheDocument();
  });
});

describe("ProductPage — opções de cor / banho", () => {
  it("exibe seletor de cor, filtra os tamanhos e envia sizeId + color corretos", async () => {
    const user = userEvent.setup();
    const product = makeProduct({
      sizes: [
        { id: "size-prata-16", sizeName: "16", stockQuantity: 2, color: "Prata" },
        { id: "size-dourado-18", sizeName: "18", stockQuantity: 3, color: "Dourado" },
      ],
    });

    renderProduct(product);

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();

    const prataButton = screen.getByRole("button", { name: "Prata" });
    const douradoButton = screen.getByRole("button", { name: "Dourado" });

    expect(prataButton).toHaveAttribute("aria-pressed", "true");
    expect(douradoButton).toHaveAttribute("aria-pressed", "false");
    expect(screen.getByRole("button", { name: "16" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "18" })).toBeNull();

    await user.click(douradoButton);

    expect(douradoButton).toHaveAttribute("aria-pressed", "true");
    expect(prataButton).toHaveAttribute("aria-pressed", "false");
    expect(screen.getByRole("button", { name: "18" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "16" })).toBeNull();

    await user.click(screen.getByRole("button", { name: "Adicionar ao carrinho" }));

    expect(addItemMock).toHaveBeenCalledWith(
      product,
      "18",
      "size-dourado-18",
      1,
      "Dourado"
    );
  });

  it("usa o estoque independente da combinação cor + tamanho", async () => {
    const user = userEvent.setup();
    const product = makeProduct({
      sizes: [
        { id: "size-prata-16", sizeName: "16", stockQuantity: 0, color: "Prata" },
        { id: "size-dourado-16", sizeName: "16", stockQuantity: 4, color: "Dourado" },
      ],
    });

    renderProduct(product);

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();

    expect(screen.getByRole("button", { name: "Esgotado" })).toBeDisabled();

    await user.click(screen.getByRole("button", { name: "Dourado" }));

    const addButton = screen.getByRole("button", { name: "Adicionar ao carrinho" });
    expect(addButton).toBeEnabled();

    await user.click(addButton);

    expect(addItemMock).toHaveBeenCalledWith(
      product,
      "16",
      "size-dourado-16",
      1,
      "Dourado"
    );
  });

  it("não exibe seletor de cor para produtos sem cores cadastradas", async () => {
    renderProduct(makeProduct());

    expect(await screen.findByText("Frete grátis acima de R$ 199,99")).toBeInTheDocument();
    expect(screen.queryByRole("group", { name: "Escolha a cor" })).toBeNull();
  });
});
