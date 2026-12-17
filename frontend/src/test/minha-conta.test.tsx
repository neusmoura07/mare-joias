import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as MinhaContaRoute } from "@/routes/minha-conta";
import type { AddressDto, OrderDto } from "@/services/api";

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

const MinhaContaPage = MinhaContaRoute.options.component as ComponentType;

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

type ApiScenario = {
  orders?: OrderDto[];
  addresses?: AddressDto[];
  onCreateAddress?: () => Response | Promise<Response>;
  onDeleteAddress?: (addressId: string) => Response | Promise<Response>;
  onSyncOrder?: (orderId: string) => Response | Promise<Response>;
};

const mockApi = ({
  orders = [],
  addresses = [],
  onCreateAddress,
  onDeleteAddress,
  onSyncOrder,
}: ApiScenario = {}): void => {
  fetchMock.mockImplementation((input: unknown, init?: RequestInit) => {
    const url = String(input);
    const method = init?.method ?? "GET";

    if (url.endsWith("/orders/my-orders") && method === "GET") {
      return Promise.resolve(jsonResponse(orders));
    }

    if (url.includes("/payments/orders/") && url.endsWith("/sync") && method === "POST") {
      const orderId = url.split("/payments/orders/")[1]?.replace(/\/sync$/, "") ?? "";

      return Promise.resolve(
        onSyncOrder
          ? onSyncOrder(orderId)
          : jsonResponse({ orderId, status: "PENDING", paymentGatewayId: null })
      );
    }

    if (url.includes("/customers/me/addresses/") && method === "DELETE") {
      const addressId = url.slice(url.lastIndexOf("/") + 1);

      return Promise.resolve(
        onDeleteAddress ? onDeleteAddress(addressId) : new Response(null, { status: 204 })
      );
    }

    if (url.endsWith("/customers/me/addresses")) {
      if (method === "POST") {
        return Promise.resolve(
          onCreateAddress ? onCreateAddress() : jsonResponse({ addressId: "addr-new" }, 201)
        );
      }

      return Promise.resolve(jsonResponse(addresses));
    }

    return Promise.reject(new Error(`Chamada inesperada: ${method} ${url}`));
  });
};

beforeEach(() => {
  navigateMock.mockReset();
  fetchMock.mockReset();
  window.localStorage.clear();
  vi.stubGlobal("fetch", fetchMock);
});

describe("MinhaContaPage — meus endereços", () => {
  it("lista os endereços do cliente autenticado", async () => {
    storeValidSession();
    mockApi({
      addresses: [
        address("addr-1", "01000-000", "Rua das Conchas, 10"),
        address("addr-2", "20040-020", "Av. Atlântica, 100"),
      ],
    });

    render(createElement(MinhaContaPage));

    expect(await screen.findByRole("heading", { name: "Meus endereços" })).toBeInTheDocument();
    expect(await screen.findByText("Rua das Conchas, 10")).toBeInTheDocument();
    expect(screen.getByText("Av. Atlântica, 100")).toBeInTheDocument();
    expect(screen.getByText("CEP 01000-000")).toBeInTheDocument();
    expect(screen.getByText("CEP 20040-020")).toBeInTheDocument();
  });

  it("cadastra um novo endereço e limpa o formulário", async () => {
    storeValidSession();
    mockApi({ addresses: [] });

    const user = userEvent.setup();
    render(createElement(MinhaContaPage));

    expect(await screen.findByText("Você ainda não cadastrou nenhum endereço.")).toBeInTheDocument();

    await user.type(screen.getByLabelText("CEP"), "20040-020");
    await user.type(screen.getByLabelText("Endereço"), "Av. Atlântica, 100");
    await user.click(screen.getByRole("button", { name: "Adicionar endereço" }));

    expect(await screen.findByText("Av. Atlântica, 100")).toBeInTheDocument();
    expect(screen.getByText("CEP 20040-020")).toBeInTheDocument();
    expect(screen.getByLabelText("CEP")).toHaveValue("");
    expect(screen.getByLabelText("Endereço")).toHaveValue("");

    const postCall = fetchMock.mock.calls.find(([, config]) => config?.method === "POST");

    if (!postCall) throw new Error("POST de endereço não realizado");

    expect(String(postCall[0])).toMatch(/\/customers\/me\/addresses$/);
    expect(postCall[1]?.body).toBe(
      JSON.stringify({ zipCode: "20040-020", street: "Av. Atlântica, 100" })
    );
  });

  it("bloqueia o cadastro com aviso claro ao atingir 3 endereços", async () => {
    storeValidSession();
    mockApi({
      addresses: [
        address("addr-1", "01000-000", "Rua A"),
        address("addr-2", "02000-000", "Rua B"),
        address("addr-3", "03000-000", "Rua C"),
      ],
    });

    render(createElement(MinhaContaPage));

    expect(await screen.findByText(/Limite de 3 endereços atingido/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Adicionar endereço" })).toBeDisabled();
    expect(screen.getByLabelText("CEP")).toBeDisabled();
    expect(screen.getByLabelText("Endereço")).toBeDisabled();

    const createCalls = fetchMock.mock.calls.filter(([, config]) => config?.method === "POST");

    expect(createCalls).toHaveLength(0);
  });

  it("remove um endereço e libera novo cadastro quando fica abaixo do limite", async () => {
    storeValidSession();
    mockApi({
      addresses: [
        address("addr-1", "01000-000", "Rua A"),
        address("addr-2", "02000-000", "Rua B"),
        address("addr-3", "03000-000", "Rua C"),
      ],
    });

    const user = userEvent.setup();
    render(createElement(MinhaContaPage));

    expect(await screen.findByText(/Limite de 3 endereços atingido/)).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Remover endereço Rua A" }));

    await waitFor(() => expect(screen.queryByText("Rua A")).not.toBeInTheDocument());
    expect(screen.queryByText(/Limite de 3 endereços atingido/)).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Adicionar endereço" })).toBeEnabled();
    expect(screen.getByLabelText("CEP")).toBeEnabled();
    expect(screen.getByLabelText("Endereço")).toBeEnabled();

    const deleteCall = fetchMock.mock.calls.find(([, config]) => config?.method === "DELETE");

    if (!deleteCall) throw new Error("DELETE de endereço não realizado");

    expect(String(deleteCall[0])).toMatch(/\/customers\/me\/addresses\/addr-1$/);
    expect(deleteCall[1]?.headers).toMatchObject({
      Authorization: expect.stringContaining("Bearer "),
    });
  });

  it("trata o erro 422 do backend com mensagem amigável", async () => {
    storeValidSession();
    mockApi({
      addresses: [],
      onCreateAddress: () =>
        jsonResponse({ message: "Limite máximo de endereços atingido." }, 422),
    });

    const user = userEvent.setup();
    render(createElement(MinhaContaPage));

    await screen.findByText("Você ainda não cadastrou nenhum endereço.");
    await user.type(screen.getByLabelText("CEP"), "01000-000");
    await user.type(screen.getByLabelText("Endereço"), "Rua das Conchas");
    await user.click(screen.getByRole("button", { name: "Adicionar endereço" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Você já atingiu o limite de 3 endereços."
    );
    expect(screen.queryByText("Rua das Conchas")).not.toBeInTheDocument();
  });
});

describe("MinhaContaPage — pagamentos", () => {
  const pendingOrder: OrderDto = {
    id: "order-pending-1",
    status: "PENDING",
    totalAmountCents: 15000,
    shippingFeeCents: 2000,
    shippingAddress: "Rua das Conchas, 10",
    createdAt: "2026-12-17T10:00:00.000Z",
    items: [
      {
        id: "item-1",
        productNameSnapshot: "Anel Maré",
        unitPriceCentsSnapshot: 13000,
        size: "16",
        quantity: 1,
      },
    ],
  };

  it("exibe Verificar pagamento em pedido pendente e atualiza para pago", async () => {
    storeValidSession();
    mockApi({
      orders: [pendingOrder],
      onSyncOrder: (orderId) =>
        jsonResponse({ orderId, status: "PAID", paymentGatewayId: "pay-123" }),
    });

    const user = userEvent.setup();
    render(createElement(MinhaContaPage));

    expect(await screen.findByText("Pendente")).toBeInTheDocument();

    const verifyButton = screen.getByRole("button", { name: "Verificar pagamento" });
    await user.click(verifyButton);

    expect(await screen.findByText("Pago")).toBeInTheDocument();
    expect(screen.queryByText("Pendente")).not.toBeInTheDocument();

    const syncCall = fetchMock.mock.calls.find(
      ([input, config]) =>
        String(input).endsWith("/payments/orders/order-pending-1/sync") &&
        config?.method === "POST"
    );

    if (!syncCall) throw new Error("POST de sincronização não realizado");

    expect(syncCall[1]?.headers).toMatchObject({
      Authorization: expect.stringContaining("Bearer "),
    });
  });
});
