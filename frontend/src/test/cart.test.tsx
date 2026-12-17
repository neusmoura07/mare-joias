import { act, render, waitFor } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { CartProvider, useCart } from "@/contexts/cart-context";
import type { Product } from "@/types/product";

const STORAGE_KEY = "mare_cart_items";

const makeProduct = (overrides: Partial<Product> & Pick<Product, "id" | "name" | "priceCents">): Product => ({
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

const anel = makeProduct({ id: "prod-1", name: "Anel Maré", priceCents: 10000 });
const colar = makeProduct({ id: "prod-2", name: "Colar Maré", priceCents: 25050 });

let cart: ReturnType<typeof useCart> | undefined;

function CartProbe() {
  cart = useCart();
  return null;
}

const getCart = (): ReturnType<typeof useCart> => {
  if (!cart) throw new Error("CartProvider não renderizado");

  return cart;
};

const renderCart = () => render(
  <CartProvider>
    <CartProbe />
  </CartProvider>
);

describe("CartProvider / useCart", () => {
  it("adiciona item e calcula itemCount, subtotal e isOpen", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17", 2);
    });

    expect(getCart().items).toHaveLength(1);
    expect(getCart().items[0]).toMatchObject({ size: "17", sizeId: "size-17", quantity: 2 });
    expect(getCart().itemCount).toBe(2);
    expect(getCart().subtotal).toBe(200);
    expect(getCart().isOpen).toBe(true);
  });

  it("soma a quantidade para o mesmo product.id + sizeId", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17", 1);
    });
    act(() => {
      getCart().addItem(anel, "17", "size-17", 3);
    });

    expect(getCart().items).toHaveLength(1);
    expect(getCart().items[0]?.quantity).toBe(4);
    expect(getCart().itemCount).toBe(4);
    expect(getCart().subtotal).toBe(400);
  });

  it("cria linhas distintas para tamanhos diferentes", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17", 1);
    });
    act(() => {
      getCart().addItem(anel, "19", "size-19", 2);
    });

    expect(getCart().items).toHaveLength(2);
    expect(getCart().itemCount).toBe(3);
    expect(getCart().subtotal).toBe(300);
  });

  it("atualiza quantidade respeitando o mínimo de 1", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17", 2);
    });
    act(() => {
      getCart().updateQuantity(anel.id, "17", 5);
    });

    expect(getCart().items[0]?.quantity).toBe(5);
    expect(getCart().itemCount).toBe(5);

    act(() => {
      getCart().updateQuantity(anel.id, "17", 0);
    });

    expect(getCart().items[0]?.quantity).toBe(1);
  });

  it("cria linhas distintas para a mesma joia e tamanho com cores diferentes", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17-prata", 1, "Prata");
    });
    act(() => {
      getCart().addItem(anel, "17", "size-17-dourado", 2, "Dourado");
    });

    expect(getCart().items).toHaveLength(2);
    expect(getCart().items[0]).toMatchObject({
      size: "17",
      sizeId: "size-17-prata",
      color: "Prata",
      quantity: 1,
    });
    expect(getCart().items[1]).toMatchObject({
      size: "17",
      sizeId: "size-17-dourado",
      color: "Dourado",
      quantity: 2,
    });
    expect(getCart().itemCount).toBe(3);
  });

  it("atualiza e remove apenas a variação da cor selecionada", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17-prata", 1, "Prata");
    });
    act(() => {
      getCart().addItem(anel, "17", "size-17-dourado", 2, "Dourado");
    });
    act(() => {
      getCart().updateQuantity(anel.id, "17", 5, "Dourado");
    });

    expect(getCart().items.find((item) => item.color === "Dourado")?.quantity).toBe(5);
    expect(getCart().items.find((item) => item.color === "Prata")?.quantity).toBe(1);

    act(() => {
      getCart().removeItem(anel.id, "17", "Prata");
    });

    expect(getCart().items).toHaveLength(1);
    expect(getCart().items[0]).toMatchObject({ color: "Dourado", quantity: 5 });
  });

  it("remove item por productId + tamanho", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17", 1);
    });
    act(() => {
      getCart().addItem(colar, "Único", "size-unico", 1);
    });
    act(() => {
      getCart().removeItem(anel.id, "17");
    });

    expect(getCart().items).toHaveLength(1);
    expect(getCart().items[0]?.product.id).toBe(colar.id);
  });

  it("limpa o carrinho", () => {
    renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17", 1);
    });
    act(() => {
      getCart().clearCart();
    });

    expect(getCart().items).toHaveLength(0);
    expect(getCart().itemCount).toBe(0);
    expect(getCart().subtotal).toBe(0);
  });

  it("persiste os itens em localStorage e restaura ao remontar", async () => {
    const view = renderCart();

    act(() => {
      getCart().addItem(anel, "17", "size-17", 2);
    });

    await waitFor(() => {
      const saved = JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? "[]") as unknown[];
      expect(saved).toHaveLength(1);
    });

    view.unmount();
    renderCart();

    expect(getCart().items).toHaveLength(1);
    expect(getCart().items[0]?.product.name).toBe("Anel Maré");
    expect(getCart().items[0]?.quantity).toBe(2);
  });

  it("inicia com carrinho vazio quando o storage está corrompido", () => {
    window.localStorage.setItem(STORAGE_KEY, "{json-invalido");

    renderCart();

    expect(getCart().items).toEqual([]);
  });
});
