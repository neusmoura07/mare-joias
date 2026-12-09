import type { ReactNode } from "react";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { SiteHeader } from "@/components/site-header";
import { clearStoredToken, setStoredToken, TOKEN_STORAGE_KEY } from "@/lib/auth";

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

vi.mock("@/contexts/cart-context", () => ({
  useCart: () => ({ itemCount: 0, setIsOpen: vi.fn() }),
}));

vi.mock("@/components/ui/avatar", async () => {
  const React = await import("react");

  return {
    Avatar: ({ children }: { children?: ReactNode }) =>
      React.createElement("span", null, children),
    AvatarImage: () => null,
    AvatarFallback: ({ children }: { children?: ReactNode }) =>
      React.createElement("span", null, children),
  };
});

vi.mock("@/components/ui/sheet", async () => {
  const React = await import("react");
  const Fragment = ({ children }: { children?: ReactNode }) =>
    React.createElement(React.Fragment, null, children);

  return {
    Sheet: Fragment,
    SheetTrigger: Fragment,
    SheetContent: ({ children }: { children?: ReactNode }) =>
      React.createElement("div", { "data-testid": "mobile-menu" }, children),
    SheetHeader: Fragment,
    SheetTitle: Fragment,
  };
});

vi.mock("@/components/ui/dropdown-menu", async () => {
  const React = await import("react");
  const Fragment = ({ children }: { children?: ReactNode }) =>
    React.createElement(React.Fragment, null, children);

  return {
    DropdownMenu: Fragment,
    DropdownMenuTrigger: Fragment,
    DropdownMenuContent: ({ children }: { children?: ReactNode }) =>
      React.createElement("div", { "data-testid": "account-menu" }, children),
    DropdownMenuLabel: Fragment,
    DropdownMenuSeparator: () => null,
    DropdownMenuItem: ({
      children,
      onSelect,
      asChild: _asChild,
      className: _className,
    }: {
      children?: ReactNode;
      onSelect?: () => void;
      asChild?: boolean;
      className?: string;
    }) => {
      void _asChild;
      void _className;

      return React.createElement("button", { type: "button", onClick: onSelect }, children);
    },
  };
});

const encodePayload = (payload: Record<string, unknown>): string =>
  btoa(JSON.stringify(payload)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

const makeToken = (payload: Record<string, unknown>): string =>
  `header.${encodePayload(payload)}.signature`;

const futureExp = (): number => Math.floor(Date.now() / 1000) + 3600;

const renderHeader = () => render(<SiteHeader />);

beforeEach(() => {
  navigateMock.mockReset();
});

describe("SiteHeader — indicador de usuário", () => {
  it("não renderiza a faixa superior de frete grátis", async () => {
    renderHeader();

    await screen.findAllByRole("link", { name: "Entrar" });

    expect(screen.queryByText(/Frete grátis/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/R\$ 399/)).not.toBeInTheDocument();
  });

  it("exibe Entrar (e não Sair) quando deslogado", async () => {
    renderHeader();

    const loginLinks = await screen.findAllByRole("link", { name: "Entrar" });

    expect(loginLinks.length).toBeGreaterThan(0);
    expect(loginLinks[0]).toHaveAttribute("href", "/login");
    expect(screen.queryByText("Sair")).not.toBeInTheDocument();
    expect(screen.queryByLabelText(/Menu da conta/)).not.toBeInTheDocument();
  });

  it("exibe nome derivado do e-mail, badge e menu rápido quando logado", async () => {
    setStoredToken(makeToken({ sub: "ana.silva@mare.com", role: "CUSTOMER", exp: futureExp() }));

    renderHeader();

    expect((await screen.findAllByText("Ana")).length).toBeGreaterThan(0);
    expect(screen.getByLabelText("Menu da conta de Ana")).toBeInTheDocument();
    expect(screen.getAllByText("A").length).toBeGreaterThan(0);
    expect(screen.queryByRole("link", { name: "Entrar" })).not.toBeInTheDocument();
    expect(screen.getAllByRole("link", { name: "Minha conta" }).length).toBeGreaterThan(0);
    expect(screen.getAllByText("Sair").length).toBeGreaterThan(0);
  });

  it("exibe Painel Admin apenas para role ADMIN", async () => {
    setStoredToken(makeToken({ sub: "admin@marejoias.com", role: "ADMIN", exp: futureExp() }));

    renderHeader();

    expect((await screen.findAllByRole("link", { name: /Painel Admin/ })).length).toBeGreaterThan(0);
  });

  it("não exibe Painel Admin para customer", async () => {
    setStoredToken(makeToken({ sub: "ana@mare.com", role: "CUSTOMER", exp: futureExp() }));

    renderHeader();

    await screen.findByLabelText("Menu da conta de Ana");

    expect(screen.queryByRole("link", { name: /Painel Admin/ })).not.toBeInTheDocument();
  });

  it("atualiza o menu mobile conforme o estado de autenticação", async () => {
    renderHeader();

    const mobileMenu = await screen.findByTestId("mobile-menu");

    expect(within(mobileMenu).getByRole("link", { name: "Entrar" })).toBeInTheDocument();

    act(() =>
      setStoredToken(makeToken({ sub: "ana@mare.com", role: "CUSTOMER", exp: futureExp() }))
    );

    await waitFor(() =>
      expect(within(mobileMenu).queryByRole("link", { name: "Entrar" })).not.toBeInTheDocument()
    );
    expect(within(mobileMenu).getByRole("link", { name: "Minha conta" })).toBeInTheDocument();
    expect(within(mobileMenu).getByRole("button", { name: "Sair" })).toBeInTheDocument();
  });

  it("reage a login e logout via evento mare-auth-change", async () => {
    renderHeader();

    await screen.findAllByRole("link", { name: "Entrar" });

    act(() =>
      setStoredToken(makeToken({ sub: "ana@mare.com", role: "CUSTOMER", exp: futureExp() }))
    );
    expect((await screen.findAllByText("Ana")).length).toBeGreaterThan(0);
    expect(screen.queryByRole("link", { name: "Entrar" })).not.toBeInTheDocument();

    act(() => clearStoredToken());

    expect((await screen.findAllByRole("link", { name: "Entrar" })).length).toBeGreaterThan(0);
    expect(screen.queryByText("Sair")).not.toBeInTheDocument();
  });

  it("exibe apenas o link Comprar na navegação, sem Novidades, Anéis e Colares", async () => {
    renderHeader();

    const buyLinks = await screen.findAllByRole("link", { name: "Comprar" });

    expect(buyLinks.length).toBeGreaterThan(0);
    buyLinks.forEach((link) => expect(link).toHaveAttribute("href", "/catalogo"));
    expect(screen.queryByRole("link", { name: "Novidades" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Anéis" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Colares" })).not.toBeInTheDocument();
  });

  it("mantém apenas Comprar no menu mobile", async () => {
    renderHeader();

    const mobileMenu = await screen.findByTestId("mobile-menu");

    expect(within(mobileMenu).getAllByRole("link", { name: "Comprar" })).toHaveLength(1);
    expect(within(mobileMenu).queryByRole("link", { name: "Novidades" })).not.toBeInTheDocument();
    expect(within(mobileMenu).queryByRole("link", { name: "Anéis" })).not.toBeInTheDocument();
    expect(within(mobileMenu).queryByRole("link", { name: "Colares" })).not.toBeInTheDocument();
  });

  it("Sair limpa o token e redireciona para a home", async () => {
    setStoredToken(makeToken({ sub: "ana@mare.com", role: "CUSTOMER", exp: futureExp() }));

    renderHeader();
    await screen.findByLabelText("Menu da conta de Ana");

    const [logoutButton] = screen.getAllByRole("button", { name: "Sair" });

    if (!logoutButton) throw new Error("Botão Sair não encontrado");

    const user = userEvent.setup();
    await user.click(logoutButton);

    expect(window.localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull();
    expect(navigateMock).toHaveBeenCalledWith({ to: "/" });
    expect((await screen.findAllByRole("link", { name: "Entrar" })).length).toBeGreaterThan(0);
  });
});
