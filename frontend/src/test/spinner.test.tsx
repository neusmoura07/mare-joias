import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { LoadingOverlay, Spinner } from "@/components/ui/spinner";

const SPINNER_SIZES = [
  { size: "sm", expected: "size-4" },
  { size: "md", expected: "size-6" },
  { size: "lg", expected: "size-8" },
] as const;

const iconOf = (status: HTMLElement): SVGElement => {
  const icon = status.querySelector("svg");

  if (!(icon instanceof SVGElement)) throw new Error("Ícone do spinner não encontrado");

  return icon;
};

describe("Spinner", () => {
  it("renderiza com role status e aria-label acessível padrão", () => {
    render(<Spinner />);

    const status = screen.getByRole("status", { name: "Carregando..." });

    expect(status).toHaveAttribute("aria-label", "Carregando...");
    expect(iconOf(status)).toHaveAttribute("aria-hidden", "true");
  });

  it("usa a cor azul primária da marca por padrão", () => {
    render(<Spinner />);

    expect(screen.getByRole("status").className.split(/\s+/)).toContain("text-primary");
  });

  it("aplica animação de rotação no ícone", () => {
    render(<Spinner />);

    expect(iconOf(screen.getByRole("status")).getAttribute("class")).toContain("animate-spin");
  });

  it.each(SPINNER_SIZES)("aplica o tamanho $size ($expected)", ({ size, expected }) => {
    render(<Spinner size={size} />);

    expect(iconOf(screen.getByRole("status")).getAttribute("class")).toContain(expected);
  });

  it("permite um aria-label customizado", () => {
    render(<Spinner label="Enviando pedido" />);

    expect(screen.getByRole("status", { name: "Enviando pedido" })).toBeInTheDocument();
  });

  it("aceita className para ajuste de contraste em botões escuros", () => {
    render(<Spinner className="text-primary-foreground" />);

    const classes = screen.getByRole("status").className.split(/\s+/);

    expect(classes).toContain("text-primary-foreground");
    expect(classes).not.toContain("text-primary");
  });
});

describe("LoadingOverlay", () => {
  it("não renderiza nada quando show é falso", () => {
    render(<LoadingOverlay />);

    expect(screen.queryByTestId("loading-overlay")).not.toBeInTheDocument();
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });

  it("renderiza overlay em tela cheia com fundo meio escuro e apenas o spinner", () => {
    render(<LoadingOverlay show />);

    const overlay = screen.getByTestId("loading-overlay");
    const classes = overlay.className.split(/\s+/);

    expect(classes).toEqual(
      expect.arrayContaining(["fixed", "inset-0", "bg-black/50", "items-center", "justify-center"])
    );
    expect(overlay).toHaveAttribute("aria-busy", "true");

    const status = within(overlay).getByRole("status", { name: "Carregando..." });

    expect(overlay.children).toHaveLength(1);
    expect(iconOf(status).getAttribute("class")).toContain("size-8");
  });

  it("aceita um label acessível customizado", () => {
    render(<LoadingOverlay show label="Finalizando pedido" />);

    expect(screen.getByRole("status", { name: "Finalizando pedido" })).toBeInTheDocument();
  });
});
