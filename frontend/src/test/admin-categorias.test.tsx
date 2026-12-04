import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as CategoriasRoute } from "@/routes/admin.categorias";
import type { CategoryDto } from "@/services/categoryService";

const serviceMocks = vi.hoisted(() => ({
  getAdminCategories: vi.fn(),
  createCategory: vi.fn(),
  updateCategory: vi.fn(),
  activateCategory: vi.fn(),
  deactivateCategory: vi.fn(),
}));

vi.mock("@/services/categoryService", () => serviceMocks);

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

const AdminCategorias = CategoriasRoute.options.component as ComponentType;

const aneis: CategoryDto = { id: "cat-1", name: "Anéis", slug: "aneis", isActive: true };
const colares: CategoryDto = { id: "cat-2", name: "Colares", slug: "colares", isActive: false };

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

describe("AdminCategorias", () => {
  it("lista categorias ativas e inativas com badge de status", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCategories.mockResolvedValue([colares, aneis]);

    render(createElement(AdminCategorias));

    expect(await screen.findByText("Anéis")).toBeInTheDocument();
    expect(screen.getByText("Colares")).toBeInTheDocument();
    expect(screen.getByText("Ativa")).toBeInTheDocument();
    expect(screen.getByText("Inativa")).toBeInTheDocument();
    expect(serviceMocks.getAdminCategories).toHaveBeenCalledWith(token);
  });

  it("cria uma categoria gerando o slug automaticamente", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCategories.mockResolvedValue([aneis]);
    serviceMocks.createCategory.mockResolvedValue({
      id: "cat-3",
      name: "Broches Finos",
      slug: "broches-finos",
      isActive: true,
    });

    render(createElement(AdminCategorias));
    await screen.findByText("Anéis");

    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Nome da categoria"), "Broches Finos");

    expect(screen.getByLabelText("Slug (URL amigável)")).toHaveValue("broches-finos");

    await user.click(screen.getByRole("button", { name: "Criar categoria" }));

    await waitFor(() =>
      expect(serviceMocks.createCategory).toHaveBeenCalledWith(
        { name: "Broches Finos", slug: "broches-finos" },
        token
      )
    );
    expect(await screen.findByText(/Categoria "Broches Finos" criada com sucesso/)).toBeInTheDocument();
    expect(screen.getByText("Broches Finos")).toBeInTheDocument();
  });

  it("edita nome e slug de uma categoria", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCategories.mockResolvedValue([aneis]);
    serviceMocks.updateCategory.mockResolvedValue(undefined);

    render(createElement(AdminCategorias));
    await screen.findByText("Anéis");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Editar Anéis" }));

    const nameInput = screen.getByLabelText("Nome de Anéis");
    const slugInput = screen.getByLabelText("Slug de Anéis");

    await user.clear(nameInput);
    await user.type(nameInput, "Anéis Premium");
    await user.clear(slugInput);
    await user.type(slugInput, "aneis-premium");

    await user.click(screen.getByRole("button", { name: "Salvar" }));

    await waitFor(() =>
      expect(serviceMocks.updateCategory).toHaveBeenCalledWith(
        "cat-1",
        { name: "Anéis Premium", slug: "aneis-premium" },
        token
      )
    );
    expect(await screen.findByText("Anéis Premium")).toBeInTheDocument();
  });

  it("desativa uma categoria ativa", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCategories.mockResolvedValue([aneis]);
    serviceMocks.deactivateCategory.mockResolvedValue(undefined);

    render(createElement(AdminCategorias));
    await screen.findByText("Anéis");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Desativar Anéis" }));

    await waitFor(() =>
      expect(serviceMocks.deactivateCategory).toHaveBeenCalledWith("cat-1", token)
    );
    expect(await screen.findByText("Inativa")).toBeInTheDocument();
  });

  it("ativa uma categoria inativa", async () => {
    const token = storeValidSession();
    serviceMocks.getAdminCategories.mockResolvedValue([colares]);
    serviceMocks.activateCategory.mockResolvedValue(undefined);

    render(createElement(AdminCategorias));
    await screen.findByText("Colares");

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Ativar Colares" }));

    await waitFor(() => expect(serviceMocks.activateCategory).toHaveBeenCalledWith("cat-2", token));
    expect(await screen.findByText("Ativa")).toBeInTheDocument();
  });

  it("exibe erro amigável quando o carregamento falha", async () => {
    storeValidSession();
    serviceMocks.getAdminCategories.mockRejectedValue(new Error("Falha ao carregar categorias."));

    render(createElement(AdminCategorias));

    expect(await screen.findByRole("alert")).toHaveTextContent("Falha ao carregar categorias.");
  });
});
