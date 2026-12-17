import { createElement, type ComponentType, type ReactNode } from "react";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as CuponsRoute } from "@/routes/admin.cupons";
import type { CouponDto } from "@/services/couponService";

const serviceMocks = vi.hoisted(() => ({
  getAdminCoupons: vi.fn(),
  createAdminCoupon: vi.fn(),
  updateAdminCoupon: vi.fn(),
  activateAdminCoupon: vi.fn(),
  deactivateAdminCoupon: vi.fn(),
}));

vi.mock("@/services/couponService", () => serviceMocks);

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
    } & Record<string, unknown>) =>
      React.createElement("a", { href: typeof to === "string" ? to : "#", ...rest }, children),
  };
});

const AdminCupons = CuponsRoute.options.component as ComponentType;

const bemVindo: CouponDto = {
  id: "coupon-1",
  code: "BEMVINDO10",
  discountType: "PERCENTAGE",
  discountValue: 10,
  firstPurchaseOnly: true,
  minOrderCents: 10000,
  maxUses: 50,
  currentUses: 3,
  expiresAt: "2026-12-31T23:59:00",
  isActive: true,
  createdAt: "2026-12-17T10:00:00",
};

const fixo: CouponDto = {
  id: "coupon-2",
  code: "FIXO20",
  discountType: "FIXED",
  discountValue: 2000,
  firstPurchaseOnly: false,
  minOrderCents: 0,
  maxUses: null,
  currentUses: 0,
  expiresAt: null,
  isActive: false,
  createdAt: "2026-12-16T10:00:00",
};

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

beforeEach(() => {
  Object.values(serviceMocks).forEach((mock) => mock.mockReset());
});

describe("AdminCupons", () => {
  it("lista cupons com desconto formatado, regras, validade e status", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCoupons.mockResolvedValue([bemVindo, fixo]);

    render(createElement(AdminCupons));

    const table = await screen.findByRole("table", { name: "Cupons cadastrados" });
    const tableQueries = within(table);

    expect(tableQueries.getByText("BEMVINDO10")).toBeInTheDocument();
    expect(tableQueries.getByText("FIXO20")).toBeInTheDocument();
    expect(tableQueries.getByText("10%")).toBeInTheDocument();
    expect(tableQueries.getByText("R$ 20,00")).toBeInTheDocument();
    expect(tableQueries.getByText("Ativo")).toBeInTheDocument();
    expect(tableQueries.getByText("Inativo")).toBeInTheDocument();
    expect(tableQueries.getByText("Somente primeira compra")).toBeInTheDocument();
    expect(tableQueries.getByText("Mínimo R$ 100,00")).toBeInTheDocument();
    expect(tableQueries.getByText("Sem validade")).toBeInTheDocument();
    expect(serviceMocks.getAdminCoupons).toHaveBeenCalledWith(token);
  });

  it("cria um cupom percentual com código em maiúsculas e regras completas", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCoupons.mockResolvedValue([]);
    serviceMocks.createAdminCoupon.mockResolvedValue({
      ...bemVindo,
      id: "coupon-3",
      code: "PROMO15",
      discountValue: 15,
    });

    render(createElement(AdminCupons));
    await screen.findByText(/Nenhum cupom cadastrado/);

    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Código"), "promo15");
    await user.type(screen.getByLabelText("Valor do desconto (%)"), "15");
    await user.type(screen.getByLabelText("Valor mínimo do pedido (R$)"), "150,00");
    await user.type(screen.getByLabelText("Limite máximo de usos"), "20");
    await user.click(screen.getByLabelText("Somente primeira compra"));
    fireEvent.change(screen.getByLabelText("Validade (opcional)"), {
      target: { value: "2026-12-31T23:59" },
    });
    await user.click(screen.getByRole("button", { name: "Criar cupom" }));

    await waitFor(() =>
      expect(serviceMocks.createAdminCoupon).toHaveBeenCalledWith(
        {
          code: "PROMO15",
          discountType: "PERCENTAGE",
          discountValue: 15,
          firstPurchaseOnly: true,
          minOrderCents: 15000,
          maxUses: 20,
          expiresAt: "2026-12-31T23:59:00",
          isActive: true,
        },
        token
      )
    );

    expect(await screen.findByText(/Cupom "PROMO15" criado com sucesso/)).toBeInTheDocument();
    expect(screen.getByText("PROMO15")).toBeInTheDocument();
  });

  it("cria um cupom de valor fixo convertendo reais para centavos", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCoupons.mockResolvedValue([]);
    serviceMocks.createAdminCoupon.mockResolvedValue({
      ...fixo,
      id: "coupon-4",
      code: "DEZREAIS",
      discountValue: 1000,
      isActive: true,
    });

    render(createElement(AdminCupons));
    await screen.findByText(/Nenhum cupom cadastrado/);

    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Código"), "dezreais");
    await user.selectOptions(screen.getByLabelText("Tipo de desconto"), "FIXED");
    await user.type(screen.getByLabelText("Valor do desconto (R$)"), "10,00");
    await user.click(screen.getByRole("button", { name: "Criar cupom" }));

    await waitFor(() =>
      expect(serviceMocks.createAdminCoupon).toHaveBeenCalledWith(
        {
          code: "DEZREAIS",
          discountType: "FIXED",
          discountValue: 1000,
          firstPurchaseOnly: false,
          minOrderCents: 0,
          maxUses: null,
          expiresAt: null,
          isActive: true,
        },
        token
      )
    );
  });

  it("edita código, valor e regras de um cupom existente", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCoupons.mockResolvedValue([bemVindo]);
    serviceMocks.updateAdminCoupon.mockResolvedValue({
      ...bemVindo,
      code: "BEMVINDO20",
      discountValue: 20,
      maxUses: 100,
      firstPurchaseOnly: false,
    });

    render(createElement(AdminCupons));
    await screen.findByText("BEMVINDO10");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Editar BEMVINDO10" }));

    const codeInput = screen.getByLabelText("Código de BEMVINDO10");
    const valueInput = screen.getByLabelText("Valor de BEMVINDO10");
    const maxUsesInput = screen.getByLabelText("Limite de usos de BEMVINDO10");

    expect(codeInput).toHaveValue("BEMVINDO10");
    expect(valueInput).toHaveValue("10");

    await user.clear(codeInput);
    await user.type(codeInput, "bemvindo20");
    await user.clear(valueInput);
    await user.type(valueInput, "20");
    await user.clear(maxUsesInput);
    await user.type(maxUsesInput, "100");
    await user.click(screen.getByLabelText("Somente primeira compra de BEMVINDO10"));
    await user.click(screen.getByRole("button", { name: "Salvar" }));

    await waitFor(() =>
      expect(serviceMocks.updateAdminCoupon).toHaveBeenCalledWith(
        "coupon-1",
        {
          code: "BEMVINDO20",
          discountType: "PERCENTAGE",
          discountValue: 20,
          firstPurchaseOnly: false,
          minOrderCents: 10000,
          maxUses: 100,
          expiresAt: "2026-12-31T23:59:00",
          isActive: true,
        },
        token
      )
    );

    expect(await screen.findByText(/Cupom "BEMVINDO20" atualizado com sucesso/)).toBeInTheDocument();
    expect(screen.getByText("BEMVINDO20")).toBeInTheDocument();
    expect(screen.getByText("20%")).toBeInTheDocument();
  });

  it("desativa um cupom ativo e ativa um cupom inativo", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCoupons.mockResolvedValue([bemVindo, fixo]);
    serviceMocks.deactivateAdminCoupon.mockResolvedValue(undefined);
    serviceMocks.activateAdminCoupon.mockResolvedValue(undefined);

    render(createElement(AdminCupons));
    await screen.findByText("BEMVINDO10");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Desativar BEMVINDO10" }));

    await waitFor(() =>
      expect(serviceMocks.deactivateAdminCoupon).toHaveBeenCalledWith("coupon-1", token)
    );

    await user.click(screen.getByRole("button", { name: "Ativar FIXO20" }));

    await waitFor(() =>
      expect(serviceMocks.activateAdminCoupon).toHaveBeenCalledWith("coupon-2", token)
    );
  });

  it("valida dados obrigatórios antes de enviar", async () => {
    storeValidSession();
    serviceMocks.getAdminCoupons.mockResolvedValue([]);

    render(createElement(AdminCupons));
    await screen.findByText(/Nenhum cupom cadastrado/);

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Criar cupom" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("Informe o código do cupom.");
    expect(serviceMocks.createAdminCoupon).not.toHaveBeenCalled();
  });

  it("exibe erro amigável quando o carregamento falha", async () => {
    storeValidSession();
    serviceMocks.getAdminCoupons.mockRejectedValue(new Error("Falha ao carregar cupons."));

    render(createElement(AdminCupons));

    expect(await screen.findByRole("alert")).toHaveTextContent("Falha ao carregar cupons.");
  });
});
