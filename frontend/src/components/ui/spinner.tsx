import type { ComponentProps } from "react";
import { LoaderCircle } from "lucide-react";

import { cn } from "@/lib/utils";

const SPINNER_SIZE_CLASSES = {
  sm: "size-4",
  md: "size-6",
  lg: "size-8",
} as const;

export type SpinnerSize = keyof typeof SPINNER_SIZE_CLASSES;

export type SpinnerProps = Omit<ComponentProps<"span">, "children"> & {
  /** Tamanho visual do spinner. Padrão: `md`. */
  size?: SpinnerSize;
  /** Texto acessível anunciado por leitores de tela. Padrão: `Carregando...`. */
  label?: string;
};

/**
 * Indicador de carregamento padronizado (azul primário da marca).
 *
 * O `role="status"` faz leitores de tela anunciarem o estado sem roubar o foco.
 * Use `className` para ajustar o contraste em botões escuros/primários
 * (ex.: `className="text-primary-foreground"`).
 */
export function Spinner({
  size = "md",
  label = "Carregando...",
  className,
  ...props
}: SpinnerProps) {
  return (
    <span
      role="status"
      aria-label={label}
      className={cn("inline-flex items-center justify-center text-primary", className)}
      {...props}
    >
      <LoaderCircle
        aria-hidden="true"
        className={cn("animate-spin", SPINNER_SIZE_CLASSES[size])}
      />
    </span>
  );
}
