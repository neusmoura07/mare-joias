import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { TOKEN_STORAGE_KEY } from "@/lib/auth";
import { Route as VitrineRoute } from "@/routes/admin.vitrine";
import type { HeroConfigDto } from "@/services/heroService";

const serviceMocks = vi.hoisted(() => ({
  getHeroConfig: vi.fn(),
  updateHeroConfig: vi.fn(),
  uploadHeroImage: vi.fn(),
}));

vi.mock("@/services/heroService", () => serviceMocks);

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

const AdminVitrine = VitrineRoute.options.component as ComponentType;

const heroConfig: HeroConfigDto = {
  collectionLabel: "Coleção 02 · Maré alta",
  title: "Brilho de verão.",
  subtitle: "Peças leves para dias longos e noites que pedem presença.",
  imageUrl: "https://cdn.example.com/hero-banner.jpg",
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

describe("AdminVitrine", () => {
  it("carrega o banner atual e preenche o formulário", async () => {
    storeValidSession();
    serviceMocks.getHeroConfig.mockResolvedValue(heroConfig);

    render(createElement(AdminVitrine));

    expect(await screen.findByDisplayValue(heroConfig.collectionLabel)).toBeInTheDocument();
    expect(screen.getByLabelText("Título do banner")).toHaveValue(heroConfig.title);
    expect(screen.getByLabelText("Subtítulo do banner")).toHaveValue(heroConfig.subtitle);
    expect(screen.getByAltText("Prévia do banner da home")).toHaveAttribute(
      "src",
      heroConfig.imageUrl
    );
  });

  it("salva os textos do banner com o token do administrador", async () => {
    const token = storeValidSession();
    serviceMocks.getHeroConfig.mockResolvedValue(heroConfig);
    serviceMocks.updateHeroConfig.mockResolvedValue({
      ...heroConfig,
      title: "Prata que atravessa o tempo.",
    });

    render(createElement(AdminVitrine));
    await screen.findByDisplayValue(heroConfig.collectionLabel);

    const user = userEvent.setup();
    const titleInput = screen.getByLabelText("Título do banner");
    await user.clear(titleInput);
    await user.type(titleInput, "Prata que atravessa o tempo.");

    await user.click(screen.getByRole("button", { name: "Salvar banner" }));

    await waitFor(() =>
      expect(serviceMocks.updateHeroConfig).toHaveBeenCalledWith(
        {
          collectionLabel: heroConfig.collectionLabel,
          title: "Prata que atravessa o tempo.",
          subtitle: heroConfig.subtitle,
          imageUrl: heroConfig.imageUrl,
        },
        token
      )
    );
    expect(
      await screen.findByText("Banner da home atualizado com sucesso.")
    ).toBeInTheDocument();
    expect(screen.getByLabelText("Título do banner")).toHaveValue(
      "Prata que atravessa o tempo."
    );
  });

  it("envia uma nova imagem de fundo para o banner", async () => {
    const token = storeValidSession();
    serviceMocks.getHeroConfig.mockResolvedValue(heroConfig);
    serviceMocks.uploadHeroImage.mockResolvedValue({
      ...heroConfig,
      imageUrl: "https://cdn.example.com/hero-nova.jpg",
    });

    render(createElement(AdminVitrine));
    await screen.findByDisplayValue(heroConfig.collectionLabel);

    const user = userEvent.setup();
    const file = new File(["(binary)"], "banner.jpg", { type: "image/jpeg" });
    await user.upload(screen.getByLabelText("Enviar nova imagem"), file);

    await waitFor(() =>
      expect(serviceMocks.uploadHeroImage).toHaveBeenCalledWith(file, token)
    );
    expect(
      await screen.findByText("Imagem do banner atualizada com sucesso.")
    ).toBeInTheDocument();
    expect(screen.getByAltText("Prévia do banner da home")).toHaveAttribute(
      "src",
      "https://cdn.example.com/hero-nova.jpg"
    );
  });

  it("exibe erro amigável quando o carregamento falha", async () => {
    storeValidSession();
    serviceMocks.getHeroConfig.mockRejectedValue(new Error("Falha ao carregar banner."));

    render(createElement(AdminVitrine));

    expect(await screen.findByRole("alert")).toHaveTextContent("Falha ao carregar banner.");
  });

  it("bloqueia o salvamento sem sessão autenticada", async () => {
    serviceMocks.getHeroConfig.mockResolvedValue(heroConfig);

    render(createElement(AdminVitrine));
    await screen.findByDisplayValue(heroConfig.collectionLabel);

    const user = userEvent.setup();
    await user.click(screen.getByRole("button", { name: "Salvar banner" }));

    expect(serviceMocks.updateHeroConfig).not.toHaveBeenCalled();
    expect(await screen.findByRole("alert")).toHaveTextContent("Sua sessão expirou");
  });

  it("valida campos obrigatórios antes de chamar a API", async () => {
    storeValidSession();
    serviceMocks.getHeroConfig.mockResolvedValue(heroConfig);

    render(createElement(AdminVitrine));
    await screen.findByDisplayValue(heroConfig.collectionLabel);

    const user = userEvent.setup();
    await user.clear(screen.getByLabelText("Título do banner"));
    await user.click(screen.getByRole("button", { name: "Salvar banner" }));

    expect(serviceMocks.updateHeroConfig).not.toHaveBeenCalled();
    expect(await screen.findByRole("alert")).toHaveTextContent("Informe o título do banner.");
  });
});
