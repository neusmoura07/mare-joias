import { type ReactNode } from "react";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  CheckoutReturnView,
  parseMercadoPagoReturnSearch,
} from "@/components/checkout-return-view";
import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import {
  createCustomerAddress,
  createCheckoutSession,
  syncOrderPayment,
} from "@/services/api";
import { API_BASE_URL } from "@/lib/http";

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

const jsonResponse = (body: unknown, status = 200): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });

const fetchMock = vi.fn();

const firstCall = (): [string, RequestInit] => {
  const call = fetchMock.mock.calls[0];

  if (!call) throw new Error("fetch não foi chamado");

  return call as [string, RequestInit];
};

const headersOf = (init: RequestInit): Record<string, string> =>
  (init.headers ?? {}) as Record<string, string>;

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

beforeEach(() => {
  fetchMock.mockReset();
  window.localStorage.clear();
  vi.stubGlobal("fetch", fetchMock);
});

describe("parseMercadoPagoReturnSearch", () => {
  it("normaliza strings, apara espaços e converte payment_id numérico", () => {
    expect(
      parseMercadoPagoReturnSearch({
        external_reference: "  pedido-1  ",
        payment_id: 999,
        status: " approved ",
      })
    ).toEqual({
      external_reference: "pedido-1",
      payment_id: "999",
      status: "approved",
    });
  });

  it("ignora valores ausentes ou inválidos", () => {
    expect(parseMercadoPagoReturnSearch({})).toEqual({
      external_reference: undefined,
      payment_id: undefined,
      status: undefined,
    });

    expect(
      parseMercadoPagoReturnSearch({
        external_reference: "   ",
        payment_id: Number.NaN,
        status: null,
      })
    ).toEqual({
      external_reference: undefined,
      payment_id: undefined,
      status: undefined,
    });
  });
});

describe("createCustomerAddress", () => {
  it("envia o endereço autenticado e devolve addressId", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ addressId: "addr-1" }, 201));

    const id = await createCustomerAddress(
      { zipCode: "01000-000", street: "Rua das Conchas" },
      "token-abc"
    );
    const [url, init] = firstCall();
    const headers = headersOf(init);

    expect(id).toBe("addr-1");
    expect(url).toBe(`${API_BASE_URL}/customers/me/addresses`);
    expect(init.method).toBe("POST");
    expect(init.body).toBe(JSON.stringify({ zipCode: "01000-000", street: "Rua das Conchas" }));
    expect(headers["Authorization"]).toBe("Bearer token-abc");
    expect(headers["Content-Type"]).toBe("application/json");
  });

  it("aceita a variação { id } e falha quando nenhum id é retornado", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ id: "addr-2" }, 201));
    await expect(
      createCustomerAddress({ zipCode: "01000-000", street: "Rua A" }, "token")
    ).resolves.toBe("addr-2");

    fetchMock.mockResolvedValueOnce(jsonResponse({}, 201));
    await expect(
      createCustomerAddress({ zipCode: "01000-000", street: "Rua A" }, "token")
    ).rejects.toThrow("ID do endereço não retornado pelo servidor.");
  });
});

describe("createCheckoutSession", () => {
  it("cria a sessão de checkout autenticada", async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ orderId: "order-1", paymentUrl: "https://mp.example/checkout" })
    );

    const data = await createCheckoutSession(
      { addressId: "addr-1", items: [{ sizeId: "size-1", quantity: 2 }] },
      "token-abc"
    );
    const [url, init] = firstCall();

    expect(data).toEqual({ orderId: "order-1", paymentUrl: "https://mp.example/checkout" });
    expect(url).toBe(`${API_BASE_URL}/checkout`);
    expect(init.method).toBe("POST");
    expect(headersOf(init)["Authorization"]).toBe("Bearer token-abc");
  });
});

describe("syncOrderPayment", () => {
  it("sincroniza o pagamento do pedido com autenticação e paymentId opcional", async () => {
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ orderId: "order-1", status: "PAID", paymentGatewayId: "pay-1" })
    );

    const data = await syncOrderPayment("order-1", "token-abc", "pay-1");
    const [url, init] = firstCall();

    expect(data).toEqual({ orderId: "order-1", status: "PAID", paymentGatewayId: "pay-1" });
    expect(url).toBe(`${API_BASE_URL}/payments/orders/order-1/sync`);
    expect(init.method).toBe("POST");
    expect(headersOf(init)["Authorization"]).toBe("Bearer token-abc");
    expect(init.body).toBe(JSON.stringify({ paymentId: "pay-1" }));
  });
});

describe("CheckoutReturnView", () => {
  it("renderiza o retorno de sucesso com referências e ações", () => {
    render(
      <CheckoutReturnView
        variant="success"
        eyebrow="Pagamento aprovado"
        title="Agora é só brilhar."
        description="Recebemos seu pagamento e seu pedido já está sendo preparado."
        hint="Você receberá as atualizações da entrega por e-mail."
        externalReference="pedido-123"
        paymentId="pay-999"
        primaryAction={{ label: "Continuar explorando", to: "/catalogo" }}
        secondaryAction={{ label: "Voltar à loja", to: "/" }}
      />
    );

    expect(screen.getByRole("heading", { name: "Agora é só brilhar." })).toBeInTheDocument();
    expect(screen.getByText("Pagamento aprovado")).toBeInTheDocument();
    expect(screen.getByText("pedido-123")).toBeInTheDocument();
    expect(screen.getByText("pay-999")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Continuar explorando" })).toHaveAttribute(
      "href",
      "/catalogo"
    );
    expect(screen.getByRole("link", { name: "Voltar à loja" })).toHaveAttribute("href", "/");
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("renderiza o retorno pendente", () => {
    render(
      <CheckoutReturnView
        variant="pending"
        eyebrow="Pagamento em análise"
        title="Estamos quase lá."
        description="Assim que o Mercado Pago confirmar, seu pedido seguirá para preparação."
        hint="Você pode acompanhar o status na sua conta."
        primaryAction={{ label: "Acompanhar pedido", to: "/catalogo" }}
      />
    );

    expect(screen.getByRole("heading", { name: "Estamos quase lá." })).toBeInTheDocument();
    expect(screen.getByText("Pagamento em análise")).toBeInTheDocument();
    expect(screen.getByText("Você pode acompanhar o status na sua conta.")).toBeInTheDocument();
  });

  it("renderiza o retorno de falha sem prometer itens no carrinho", () => {
    render(
      <CheckoutReturnView
        variant="failure"
        eyebrow="Pagamento não concluído"
        title="Algo saiu do ritmo."
        description="O pagamento não foi concluído ou foi cancelado. Nenhum valor foi cobrado."
        hint="É só escolher novamente suas peças no catálogo."
        primaryAction={{ label: "Voltar ao catálogo", to: "/catalogo" }}
      />
    );

    expect(screen.getByRole("heading", { name: "Algo saiu do ritmo." })).toBeInTheDocument();
    expect(screen.getByText("Pagamento não concluído")).toBeInTheDocument();
    expect(screen.getByText(/Nenhum valor foi cobrado/)).toBeInTheDocument();
    expect(screen.queryByText(/carrinho/i)).not.toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("usa o último pedido salvo no localStorage como fallback", async () => {
    window.localStorage.setItem("mare_last_order_id", "pedido-local");

    render(
      <CheckoutReturnView
        variant="success"
        eyebrow="Pagamento aprovado"
        title="Agora é só brilhar."
        description="Recebemos seu pagamento."
        primaryAction={{ label: "Continuar explorando", to: "/catalogo" }}
      />
    );

    expect(await screen.findByText("pedido-local")).toBeInTheDocument();
  });

  it("sincroniza automaticamente o pagamento autenticado e exibe status confirmado", async () => {
    storeValidSession();
    fetchMock.mockResolvedValueOnce(
      jsonResponse({ orderId: "pedido-123", status: "PAID", paymentGatewayId: "pay-999" })
    );

    render(
      <CheckoutReturnView
        variant="success"
        eyebrow="Pagamento aprovado"
        title="Agora é só brilhar."
        description="Recebemos seu pagamento."
        externalReference="pedido-123"
        paymentId="pay-999"
        primaryAction={{ label: "Continuar explorando", to: "/catalogo" }}
      />
    );

    expect(await screen.findByText("Pagamento confirmado")).toBeInTheDocument();

    const [url, init] = firstCall();

    expect(url).toBe(`${API_BASE_URL}/payments/orders/pedido-123/sync`);
    expect(init.method).toBe("POST");
    expect(headersOf(init)["Authorization"]).toMatch(/^Bearer /);
    expect(init.body).toBe(JSON.stringify({ paymentId: "pay-999" }));
    expect(screen.queryByRole("button", { name: "Verificar pagamento" })).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Ver meus pedidos" })).toHaveAttribute(
      "href",
      "/minha-conta"
    );
  });

  it("exibe status pendente e permite verificar o pagamento novamente", async () => {
    storeValidSession();
    fetchMock
      .mockResolvedValueOnce(
        jsonResponse({ orderId: "pedido-456", status: "PENDING", paymentGatewayId: null })
      )
      .mockResolvedValueOnce(
        jsonResponse({ orderId: "pedido-456", status: "PAID", paymentGatewayId: "pay-456" })
      );

    const user = userEvent.setup();

    render(
      <CheckoutReturnView
        variant="pending"
        eyebrow="Pagamento em análise"
        title="Quase lá."
        description="Seu pagamento está aguardando compensação."
        externalReference="pedido-456"
        primaryAction={{ label: "Continuar explorando", to: "/catalogo" }}
      />
    );

    expect(await screen.findByText("Aguardando confirmação")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Verificar pagamento" }));

    expect(await screen.findByText("Pagamento confirmado")).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it("não sincroniza automaticamente na variante de falha", async () => {
    storeValidSession();

    render(
      <CheckoutReturnView
        variant="failure"
        eyebrow="Pagamento não concluído"
        title="Algo saiu do ritmo."
        description="O pagamento não foi concluído."
        externalReference="pedido-789"
        primaryAction={{ label: "Voltar ao catálogo", to: "/catalogo" }}
      />
    );

    expect(screen.getByText("pedido-789")).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
