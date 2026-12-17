import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as CheckoutRoute } from "@/routes/checkout";
import type { AddressDto } from "@/services/api";
import type { ShippingConfigDto, ShippingQuoteDto } from "@/services/shippingService";

const { checkoutItems, clearCartMock } = vi.hoisted(() => ({
  checkoutItems: [
    {
      product: {
        id: "product-1",
        sku: "SKU-1",
        name: "Anel Maré",
        slug: "anel-mare",
        description: "Anel de teste",
        material: "Prata 925",
        priceCents: 10000,
        imageUrl: "https://example.com/anel.png",
        stockQuantity: 5,
        isActive: true,
        categoryName: "Anéis",
        categorySlug: "aneis",
      },
      size: "16",
      sizeId: "size-1",
      quantity: 1,
    },
  ],
  clearCartMock: vi.fn(),
}));

vi.mock("@/contexts/cart-context", () => ({
  useCart: () => ({
    items: checkoutItems,
    isOpen: false,
    itemCount: 1,
    subtotal: 100,
    addItem: vi.fn(),
    removeItem: vi.fn(),
    updateQuantity: vi.fn(),
    clearCart: clearCartMock,
    setIsOpen: vi.fn(),
  }),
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

const CheckoutPage = CheckoutRoute.options.component as ComponentType;

const jsonResponse = (body: unknown, status = 200): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });

const fetchMock = vi.fn();

const validToken = (): string => {
  const payload = btoa(
    JSON.stringify({
      sub: "cliente@mare.com",
      role: "CUSTOMER",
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

const address = (id: string, zipCode: string, street: string): AddressDto => ({
  id,
  zipCode,
  street,
});

const CHECKOUT_FAILURE = "Falha na comunicação com o Mercado Pago.";

type ApiScenario = {
  addresses?: AddressDto[];
  shippingConfig?: ShippingConfigDto;
  onCreateAddress?: () => Response | Promise<Response>;
  onCheckout?: () => Response | Promise<Response>;
  onQuote?: () => Response | Promise<Response>;
};

const quoteFor = (zipCode: string): ShippingQuoteDto => ({
  zipCode,
  cityName: "Maceió",
  state: "AL",
  available: true,
  feeCents: 700,
  message: null,
});

const mockApi = ({
  addresses = [],
  shippingConfig = { freeShippingEnabled: true, freeShippingMinCents: 19999 },
  onCreateAddress,
  onCheckout,
  onQuote,
}: ApiScenario = {}): void => {
  fetchMock.mockImplementation((input: unknown, init?: RequestInit) => {
    const url = String(input);
    const method = init?.method ?? "GET";

    if (url.endsWith("/shipping/config") && method === "GET") {
      return Promise.resolve(jsonResponse(shippingConfig));
    }

    if (url.endsWith("/customers/me/addresses") && method === "GET") {
      return Promise.resolve(jsonResponse(addresses));
    }

    if (url.endsWith("/customers/me/addresses") && method === "POST") {
      return Promise.resolve(
        onCreateAddress ? onCreateAddress() : jsonResponse({ addressId: "addr-new" }, 201)
      );
    }

    if (url.includes("/shipping/quote") && method === "GET") {
      if (onQuote) return Promise.resolve(onQuote());

      const zipCode = new URL(url).searchParams.get("zipCode") ?? "";
      return Promise.resolve(jsonResponse(quoteFor(zipCode)));
    }

    if (url.endsWith("/checkout") && method === "POST") {
      return Promise.resolve(
        onCheckout ? onCheckout() : jsonResponse({ message: CHECKOUT_FAILURE }, 502)
      );
    }

    return Promise.reject(new Error(`Chamada inesperada: ${method} ${url}`));
  });
};

const postCallsTo = (suffix: string): [string, RequestInit][] =>
  fetchMock.mock.calls.filter(
    ([url, config]) => config?.method === "POST" && String(url).endsWith(suffix)
  ) as [string, RequestInit][];

const bodyOf = (call: [string, RequestInit]): Record<string, unknown> =>
  JSON.parse(String(call[1].body)) as Record<string, unknown>;

beforeEach(() => {
  clearCartMock.mockReset();
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
});

describe("CheckoutPage — endereços de entrega", () => {
  it("usa o endereço já cadastrado selecionado sem criar um novo endereço", async () => {
    storeValidSession();
    mockApi({
      addresses: [
        address("addr-1", "01000-000", "Rua das Conchas, 10"),
        address("addr-2", "20040-020", "Av. Atlântica, 100"),
      ],
    });

    const user = userEvent.setup();
    render(createElement(CheckoutPage));

    expect(await screen.findByRole("radio", { name: /Rua das Conchas/ })).toBeChecked();

    await user.click(screen.getByRole("radio", { name: /Av. Atlântica/ }));
    await user.click(screen.getByRole("button", { name: /Ir para o pagamento/ }));

    expect(await screen.findByText(CHECKOUT_FAILURE)).toBeInTheDocument();
    expect(postCallsTo("/customers/me/addresses")).toHaveLength(0);

    const [checkoutCall] = postCallsTo("/checkout");

    if (!checkoutCall) throw new Error("POST de checkout não realizado");

    expect(bodyOf(checkoutCall)).toEqual({
      addressId: "addr-2",
      items: [{ sizeId: "size-1", quantity: 1 }],
    });
  });

  it("permite usar um novo endereço e envia o addressId recém-criado", async () => {
    storeValidSession();
    mockApi({
      addresses: [address("addr-1", "01000-000", "Rua das Conchas, 10")],
      onCreateAddress: () => jsonResponse({ addressId: "addr-new" }, 201),
    });

    const user = userEvent.setup();
    render(createElement(CheckoutPage));

    await screen.findByText("Rua das Conchas, 10");
    await user.click(screen.getByRole("radio", { name: /Usar novo endereço/ }));

    await user.type(screen.getByPlaceholderText("Quem irá receber?"), "Ana Souza");
    await user.type(screen.getByPlaceholderText("00000-000"), "20040-020");
    await user.type(screen.getByPlaceholderText("AL"), "RJ");
    await user.type(
      screen.getByPlaceholderText("Ex: Av. Silvio Carlos Viana, 123"),
      "Av. Atlântica, 100"
    );
    await user.type(screen.getByPlaceholderText("Maceió"), "Rio de Janeiro");
    await user.click(screen.getByRole("button", { name: /Ir para o pagamento/ }));

    expect(await screen.findByText(CHECKOUT_FAILURE)).toBeInTheDocument();

    const [addressCall] = postCallsTo("/customers/me/addresses");

    if (!addressCall) throw new Error("POST de endereço não realizado");

    expect(bodyOf(addressCall)).toEqual({
      zipCode: "20040-020",
      street: "Av. Atlântica, 100 - Rio de Janeiro, RJ",
    });

    const [checkoutCall] = postCallsTo("/checkout");

    if (!checkoutCall) throw new Error("POST de checkout não realizado");

    expect(bodyOf(checkoutCall)).toMatchObject({ addressId: "addr-new" });
  });

  it("exibe o alerta com a mensagem da API e mantém o formulário quando o checkout falha", async () => {
    storeValidSession();
    const apiMessage = "Não foi possível iniciar o pagamento no momento. Tente novamente.";

    mockApi({
      addresses: [],
      onCheckout: () => jsonResponse({ message: apiMessage }, 422),
    });

    const user = userEvent.setup();
    render(createElement(CheckoutPage));

    await screen.findByPlaceholderText("Quem irá receber?");
    await user.type(screen.getByPlaceholderText("Quem irá receber?"), "Ana Souza");
    await user.type(screen.getByPlaceholderText("00000-000"), "20040-020");
    await user.type(screen.getByPlaceholderText("AL"), "RJ");
    await user.type(
      screen.getByPlaceholderText("Ex: Av. Silvio Carlos Viana, 123"),
      "Av. Atlântica, 100"
    );
    await user.type(screen.getByPlaceholderText("Maceió"), "Rio de Janeiro");
    await user.click(screen.getByRole("button", { name: /Ir para o pagamento/ }));

    const alert = await screen.findByRole("alert");

    expect(alert).toHaveTextContent(apiMessage);
    expect(screen.queryByTestId("loading-overlay")).not.toBeInTheDocument();
    expect(screen.getByPlaceholderText("00000-000")).toHaveValue("20040-020");
    expect(screen.getByPlaceholderText("Ex: Av. Silvio Carlos Viana, 123")).toHaveValue(
      "Av. Atlântica, 100"
    );
  });

  it("exibe cidade/UF, taxa de frete e total somado para o endereço salvo", async () => {
    storeValidSession();
    mockApi({
      addresses: [address("addr-1", "57000-000", "Rua das Conchas, 10")],
    });

    render(createElement(CheckoutPage));

    expect(await screen.findByText("Entrega em Maceió - AL")).toBeInTheDocument();
    expect(screen.getByText("R$ 7,00")).toBeInTheDocument();
    expect(screen.getByText("R$ 107,00")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /Ir para o pagamento/ })).toBeEnabled();
    expect(
      await screen.findByText(/Frete grátis acima de R\$ 199,99\. Faltam R\$ 99,99\./)
    ).toBeInTheDocument();
  });

  it("aplica frete grátis no total quando o subtotal supera o mínimo configurado", async () => {
    storeValidSession();
    mockApi({
      addresses: [address("addr-1", "57000-000", "Rua das Conchas, 10")],
      shippingConfig: { freeShippingEnabled: true, freeShippingMinCents: 5000 },
    });

    render(createElement(CheckoutPage));

    expect(await screen.findByText("Entrega em Maceió - AL")).toBeInTheDocument();
    expect(await screen.findByText("Grátis")).toBeInTheDocument();
    expect(screen.getByText("Você ganhou frete grátis!")).toBeInTheDocument();
    expect(screen.getAllByText("R$ 100,00").length).toBeGreaterThanOrEqual(2);
    expect(screen.queryByText("R$ 107,00")).not.toBeInTheDocument();
  });

  it("exibe dinamicamente o valor configurado e quanto falta para frete grátis", async () => {
    storeValidSession();
    mockApi({
      addresses: [address("addr-1", "57000-000", "Rua das Conchas, 10")],
      shippingConfig: { freeShippingEnabled: true, freeShippingMinCents: 15000 },
    });

    render(createElement(CheckoutPage));

    expect(
      await screen.findByText(/Frete grátis acima de R\$ 150,00\. Faltam R\$ 50,00\./)
    ).toBeInTheDocument();
    expect(await screen.findByText("R$ 7,00")).toBeInTheDocument();
    expect(screen.getByText("R$ 107,00")).toBeInTheDocument();
  });

  it("alerta e desabilita o envio quando o CEP está fora da área de entrega", async () => {
    storeValidSession();
    mockApi({
      addresses: [],
      onQuote: () =>
        jsonResponse({
          zipCode: "99999-999",
          cityName: null,
          state: null,
          available: false,
          feeCents: null,
          message: "Ainda não entregamos nesta cidade.",
        }),
    });

    const user = userEvent.setup();
    render(createElement(CheckoutPage));

    await screen.findByPlaceholderText("Quem irá receber?");
    await user.type(screen.getByPlaceholderText("Quem irá receber?"), "Ana Souza");
    await user.type(screen.getByPlaceholderText("00000-000"), "99999-999");
    await user.type(screen.getByPlaceholderText("AL"), "SP");
    await user.type(
      screen.getByPlaceholderText("Ex: Av. Silvio Carlos Viana, 123"),
      "Av. Paulista, 100"
    );
    await user.type(screen.getByPlaceholderText("Maceió"), "São Paulo");

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Ainda não entregamos nesta cidade."
    );
    expect(screen.getByRole("button", { name: /Ir para o pagamento/ })).toBeDisabled();
    expect(postCallsTo("/checkout")).toHaveLength(0);
  });
});
