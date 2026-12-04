import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as MateriaisRoute } from "@/routes/admin.materiais";
import type { MaterialDto } from "@/services/materialService";

const serviceMocks = vi.hoisted(() => ({
  getAdminMaterials: vi.fn(),
  createMaterial: vi.fn(),
  updateMaterial: vi.fn(),
  activateMaterial: vi.fn(),
  deactivateMaterial: vi.fn(),
}));

vi.mock("@/services/materialService", () => serviceMocks);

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

const AdminMateriais = MateriaisRoute.options.component as ComponentType;

const prata: MaterialDto = { id: "mat-1", name: "Prata 925", slug: "prata-925", isActive: true };
const ouro: MaterialDto = { id: "mat-2", name: "Ouro 18k", slug: "ouro-18k", isActive: false };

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

describe("AdminMateriais", () => {
  it("lista materiais ativos e inativos com badge de status", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminMaterials.mockResolvedValue([ouro, prata]);

    render(createElement(AdminMateriais));

    expect(await screen.findByText("Prata 925")).toBeInTheDocument();
    expect(screen.getByText("Ouro 18k")).toBeInTheDocument();
    expect(screen.getByText("Ativo")).toBeInTheDocument();
    expect(screen.getByText("Inativo")).toBeInTheDocument();
    expect(serviceMocks.getAdminMaterials).toHaveBeenCalledWith(token);
  });

  it("cria um material gerando o slug automaticamente", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminMaterials.mockResolvedValue([prata]);
    serviceMocks.createMaterial.mockResolvedValue({
      id: "mat-3",
      name: "Aço Inox",
      slug: "aco-inox",
      isActive: true,
    });

    render(createElement(AdminMateriais));
    await screen.findByText("Prata 925");

    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Nome do material"), "Aço Inox");

    expect(screen.getByLabelText("Slug (URL amigável)")).toHaveValue("aco-inox");

    await user.click(screen.getByRole("button", { name: "Criar material" }));

    await waitFor(() =>
      expect(serviceMocks.createMaterial).toHaveBeenCalledWith(
        { name: "Aço Inox", slug: "aco-inox" },
        token
      )
    );
    expect(await screen.findByText(/Material "Aço Inox" criado com sucesso/)).toBeInTheDocument();
    expect(screen.getByText("Aço Inox")).toBeInTheDocument();
  });

  it("edita nome e slug de um material", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminMaterials.mockResolvedValue([prata]);
    serviceMocks.updateMaterial.mockResolvedValue(undefined);

    render(createElement(AdminMateriais));
    await screen.findByText("Prata 925");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Editar Prata 925" }));

    const nameInput = screen.getByLabelText("Nome de Prata 925");
    const slugInput = screen.getByLabelText("Slug de Prata 925");

    await user.clear(nameInput);
    await user.type(nameInput, "Prata 950");
    await user.clear(slugInput);
    await user.type(slugInput, "prata-950");

    await user.click(screen.getByRole("button", { name: "Salvar" }));

    await waitFor(() =>
      expect(serviceMocks.updateMaterial).toHaveBeenCalledWith(
        "mat-1",
        { name: "Prata 950", slug: "prata-950" },
        token
      )
    );
    expect(await screen.findByText("Prata 950")).toBeInTheDocument();
  });

  it("desativa um material ativo", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminMaterials.mockResolvedValue([prata]);
    serviceMocks.deactivateMaterial.mockResolvedValue(undefined);

    render(createElement(AdminMateriais));
    await screen.findByText("Prata 925");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Desativar Prata 925" }));

    await waitFor(() =>
      expect(serviceMocks.deactivateMaterial).toHaveBeenCalledWith("mat-1", token)
    );
    expect(await screen.findByText("Inativo")).toBeInTheDocument();
  });

  it("ativa um material inativo", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminMaterials.mockResolvedValue([ouro]);
    serviceMocks.activateMaterial.mockResolvedValue(undefined);

    render(createElement(AdminMateriais));
    await screen.findByText("Ouro 18k");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Ativar Ouro 18k" }));

    await waitFor(() => expect(serviceMocks.activateMaterial).toHaveBeenCalledWith("mat-2", token));
    expect(await screen.findByText("Ativo")).toBeInTheDocument();
  });

  it("exibe erro amigável quando o carregamento falha", async () => {
    storeValidSession();
    serviceMocks.getAdminMaterials.mockRejectedValue(new Error("Falha ao carregar materiais."));

    render(createElement(AdminMateriais));

    expect(await screen.findByRole("alert")).toHaveTextContent("Falha ao carregar materiais.");
  });
});
