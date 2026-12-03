import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { Spinner } from "@/components/ui/spinner";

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
