import { createElement, type ComponentType, type ReactNode } from "react";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { Route as LoginRoute } from "@/routes/login";

const { pushMock, searchState } = vi.hoisted(() => ({
  pushMock: vi.fn(),
  searchState: { current: {} as { redirect?: string; cadastrado?: string } },
}));

vi.mock("@tanstack/react-router", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@tanstack/react-router")>();
  const React = await import("react");

  return {
    ...actual,
    useRouter: () => ({ history: { push: pushMock } }),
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

const LoginPage = LoginRoute.options.component as ComponentType;

const INVALID_CREDENTIALS_MESSAGE =
  "E-mail ou senha inválidos. Verifique seus dados e tente novamente.";

const jsonResponse = (body: unknown, status = 200): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });

const fetchMock = vi.fn();

const submitLogin = async (): Promise<void> => {
  const user = userEvent.setup();

  await user.type(screen.getByLabelText("E-mail"), "admin@marejoias.com");
  await user.type(screen.getByLabelText("Senha"), "senha123");
  await user.click(screen.getByRole("button", { name: "Entrar" }));
};

beforeEach(() => {
  pushMock.mockReset();
  searchState.current = {};
  fetchMock.mockReset();
  vi.stubGlobal("fetch", fetchMock);
  vi.spyOn(LoginRoute, "useSearch").mockImplementation(() => searchState.current as never);
});

describe("LoginPage — feedback de erro de autenticação", () => {
  it.each([401, 403, 400])(
    "exibe modal amigável para status %i sem vazar a mensagem técnica",
    async (status) => {
      fetchMock.mockResolvedValueOnce(jsonResponse({ message: "Access Denied" }, status));

      render(createElement(LoginPage));
      await submitLogin();

      const dialog = await screen.findByRole("dialog");

      expect(within(dialog).getByText("Não foi possível entrar")).toBeInTheDocument();
      expect(within(dialog).getByText(INVALID_CREDENTIALS_MESSAGE)).toBeInTheDocument();
      expect(screen.queryByText(/Access Denied/i)).not.toBeInTheDocument();
      expect(screen.queryByRole("alert")).not.toBeInTheDocument();
    }
  );

  it("fecha o modal e devolve o foco ao campo de e-mail", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ message: "Forbidden" }, 403));

    render(createElement(LoginPage));
    await submitLogin();

    const dialog = await screen.findByRole("dialog");
    const user = userEvent.setup();
    await user.click(within(dialog).getByRole("button", { name: "Tentar novamente" }));

    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    await waitFor(() => expect(screen.getByLabelText("E-mail")).toHaveFocus());
    expect(pushMock).not.toHaveBeenCalled();
  });

  it("exibe mensagem amigável e genérica para falhas não previstas", async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ message: "Internal Server Error" }, 500));

    render(createElement(LoginPage));
    await submitLogin();

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Não foi possível entrar. Tente novamente."
    );
    expect(screen.queryByText(/Internal Server Error/i)).not.toBeInTheDocument();
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });
});
