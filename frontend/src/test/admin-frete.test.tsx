import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as FreteRoute } from "@/routes/admin.frete";
import type { ShippingCityDto } from "@/services/shippingService";

const serviceMocks = vi.hoisted(() => ({
  getAdminShippingCities: vi.fn(),
  createShippingCity: vi.fn(),
  updateShippingCity: vi.fn(),
  activateShippingCity: vi.fn(),
  deactivateShippingCity: vi.fn(),
  getShippingConfig: vi.fn(),
  updateAdminShippingConfig: vi.fn(),
}));

vi.mock("@/services/shippingService", () => serviceMocks);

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

const AdminFrete = FreteRoute.options.component as ComponentType;

const maceio: ShippingCityDto = {
  id: "city-1",
  cityName: "Maceió",
  state: "AL",
  feeCents: 700,
  isActive: true,
};

const recife: ShippingCityDto = {
  id: "city-2",
  cityName: "Recife",
  state: "PE",
  feeCents: 1200,
  isActive: false,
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
  serviceMocks.getShippingConfig.mockResolvedValue({
    freeShippingEnabled: true,
    freeShippingMinCents: 19999,
  });
  serviceMocks.updateAdminShippingConfig.mockImplementation(
    (payload: { freeShippingEnabled: boolean; freeShippingMinCents: number }) =>
      Promise.resolve(payload)
  );
});

describe("AdminFrete", () => {
  it("lista cidades com UF, taxa formatada e status", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminShippingCities.mockResolvedValue([recife, maceio]);

    render(createElement(AdminFrete));

    expect(await screen.findByText("Maceió")).toBeInTheDocument();
    expect(screen.getByText("Recife")).toBeInTheDocument();
    expect(screen.getByText("R$ 7,00")).toBeInTheDocument();
    expect(screen.getByText("R$ 12,00")).toBeInTheDocument();
    expect(screen.getByText("Ativa")).toBeInTheDocument();
    expect(screen.getByText("Inativa")).toBeInTheDocument();
    expect(serviceMocks.getAdminShippingCities).toHaveBeenCalledWith(token);
  });

  it("adiciona uma cidade convertendo a taxa em reais para centavos", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminShippingCities.mockResolvedValue([maceio]);
    serviceMocks.createShippingCity.mockResolvedValue({
      id: "city-3",
      cityName: "Arapiraca",
      state: "AL",
      feeCents: 950,
      isActive: true,
    });

    render(createElement(AdminFrete));
    await screen.findByText("Maceió");

    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Cidade"), "Arapiraca");
    await user.type(screen.getByLabelText("UF"), "al");
    await user.type(screen.getByLabelText("Taxa (R$)"), "9,50");
    await user.click(screen.getByRole("button", { name: "Adicionar cidade" }));

    await waitFor(() =>
      expect(serviceMocks.createShippingCity).toHaveBeenCalledWith(
        { cityName: "Arapiraca", state: "AL", feeCents: 950 },
        token
      )
    );
    expect(
      await screen.findByText(/Cidade "Arapiraca - AL" adicionada com sucesso/)
    ).toBeInTheDocument();
    expect(screen.getByText("Arapiraca")).toBeInTheDocument();
  });

  it("edita cidade, UF e taxa fixa de uma cidade atendida", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminShippingCities.mockResolvedValue([maceio]);
    serviceMocks.updateShippingCity.mockResolvedValue({
      ...maceio,
      cityName: "Maceió Centro",
      feeCents: 800,
    });

    render(createElement(AdminFrete));
    await screen.findByText("Maceió");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Editar Maceió" }));

    const cityInput = screen.getByLabelText("Cidade de Maceió");
    const feeInput = screen.getByLabelText("Taxa de Maceió");

    await user.clear(cityInput);
    await user.type(cityInput, "Maceió Centro");
    await user.clear(feeInput);
    await user.type(feeInput, "8,00");
    await user.click(screen.getByRole("button", { name: "Salvar" }));

    await waitFor(() =>
      expect(serviceMocks.updateShippingCity).toHaveBeenCalledWith(
        "city-1",
        { cityName: "Maceió Centro", state: "AL", feeCents: 800 },
        token
      )
    );
    expect(
      await screen.findByText(/Cidade "Maceió Centro - AL" atualizada com sucesso/)
    ).toBeInTheDocument();
    expect(screen.getByText("Maceió Centro")).toBeInTheDocument();
  });

  it("desativa uma cidade ativa e ativa uma cidade inativa", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminShippingCities.mockResolvedValue([maceio, recife]);
    serviceMocks.deactivateShippingCity.mockResolvedValue(undefined);
    serviceMocks.activateShippingCity.mockResolvedValue(undefined);

    render(createElement(AdminFrete));
    await screen.findByText("Maceió");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Desativar Maceió" }));

    await waitFor(() =>
      expect(serviceMocks.deactivateShippingCity).toHaveBeenCalledWith("city-1", token)
    );

    await user.click(screen.getByRole("button", { name: "Ativar Recife" }));

    await waitFor(() =>
      expect(serviceMocks.activateShippingCity).toHaveBeenCalledWith("city-2", token)
    );
  });

  it("exibe erro amigável quando o carregamento falha", async () => {
    storeValidSession();
    serviceMocks.getAdminShippingCities.mockRejectedValue(
      new Error("Falha ao carregar cidades.")
    );

    render(createElement(AdminFrete));

    expect(await screen.findByRole("alert")).toHaveTextContent("Falha ao carregar cidades.");
  });

  it("carrega e salva a configuração de frete grátis", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminShippingCities.mockResolvedValue([maceio]);
    serviceMocks.getShippingConfig.mockResolvedValue({
      freeShippingEnabled: true,
      freeShippingMinCents: 19999,
    });
    serviceMocks.updateAdminShippingConfig.mockResolvedValue({
      freeShippingEnabled: false,
      freeShippingMinCents: 25000,
    });

    render(createElement(AdminFrete));

    const enabledInput = (await screen.findByLabelText(
      "Ativar frete grátis automático"
    )) as HTMLInputElement;
    const minInput = screen.getByLabelText("Valor mínimo (R$)");

    expect(enabledInput).toBeChecked();
    expect(minInput).toHaveValue("199,99");

    const user = userEvent.setup();
    await user.click(enabledInput);
    await user.clear(minInput);
    await user.type(minInput, "250,00");
    await user.click(screen.getByRole("button", { name: "Salvar frete grátis" }));

    await waitFor(() =>
      expect(serviceMocks.updateAdminShippingConfig).toHaveBeenCalledWith(
        { freeShippingEnabled: false, freeShippingMinCents: 25000 },
        token
      )
    );
    expect(
      await screen.findByText("Configuração de frete grátis salva com sucesso.")
    ).toBeInTheDocument();
    expect(enabledInput).not.toBeChecked();
    expect(minInput).toHaveValue("250,00");
  });
});
