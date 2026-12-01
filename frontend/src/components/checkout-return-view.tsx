import { useEffect, useState } from "react";
import { Link } from "@tanstack/react-router";
import { Check, CircleX, Clock, Mail, RefreshCw, type LucideIcon } from "lucide-react";

import { Button } from "@/components/ui/button";

export type MercadoPagoReturnSearch = {
  external_reference?: string | undefined;
  payment_id?: string | undefined;
  status?: string | undefined;
};

export type CheckoutReturnVariant = "success" | "pending" | "failure";

export type CheckoutReturnTarget = "/catalogo" | "/";

export type CheckoutReturnAction = {
  label: string;
  to: CheckoutReturnTarget;
};

export type CheckoutReturnViewProps = {
  variant: CheckoutReturnVariant;
  eyebrow: string;
  title: string;
  description: string;
  hint?: string | undefined;
  externalReference?: string | undefined;
  paymentId?: string | undefined;
  primaryAction: CheckoutReturnAction;
  secondaryAction?: CheckoutReturnAction | undefined;
};

const readSearchString = (search: Record<string, unknown>, key: string): string | undefined => {
  const value = search[key];

  // O TanStack Router converte parâmetros numéricos da query string (ex.: payment_id=999) em `number`.
  if (typeof value === "number") {
    return Number.isFinite(value) ? String(value) : undefined;
  }

  if (typeof value !== "string") return undefined;

  const trimmed = value.trim();

  return trimmed.length > 0 ? trimmed : undefined;
};

// Helper compartilhado pelas rotas de retorno: o export utilitário não afeta o Fast Refresh do componente.
// eslint-disable-next-line react-refresh/only-export-components
export function parseMercadoPagoReturnSearch(search: Record<string, unknown>): MercadoPagoReturnSearch {
  return {
    external_reference: readSearchString(search, "external_reference"),
    payment_id: readSearchString(search, "payment_id"),
    status: readSearchString(search, "status"),
  };
}

const VARIANT_PRESETS: Record<
  CheckoutReturnVariant,
  { icon: LucideIcon; iconClassName: string; hintIcon: LucideIcon }
> = {
  success: {
    icon: Check,
    iconClassName: "bg-primary text-primary-foreground",
    hintIcon: Mail,
  },
  pending: {
    icon: Clock,
    iconClassName: "bg-gold text-ink",
    hintIcon: Clock,
  },
  failure: {
    icon: CircleX,
    iconClassName: "border border-primary/20 bg-primary/5 text-primary",
    hintIcon: RefreshCw,
  },
};

export function CheckoutReturnView({
  variant,
  eyebrow,
  title,
  description,
  hint,
  externalReference,
  paymentId,
  primaryAction,
  secondaryAction,
}: CheckoutReturnViewProps) {
  const [storedOrderId, setStoredOrderId] = useState<string | null>(null);

  // Lido apenas após a hidratação para evitar mismatch de SSR com o localStorage.
  useEffect(() => {
    try {
      const stored = window.localStorage.getItem("mare_last_order_id");
      setStoredOrderId(stored && stored.trim().length > 0 ? stored : null);
    } catch {
      setStoredOrderId(null);
    }
  }, []);

  const preset = VARIANT_PRESETS[variant];
  const Icon = preset.icon;
  const HintIcon = preset.hintIcon;
  const orderReference = externalReference ?? storedOrderId ?? undefined;

  return (
    <main className="flex min-h-[70vh] items-center justify-center bg-ivory px-5 py-20">
      <div className="max-w-2xl text-center">
        <div className={`mx-auto flex size-20 items-center justify-center rounded-full ${preset.iconClassName}`}>
          <Icon className="size-9" />
        </div>
        <p className="mt-8 text-[11px] font-bold uppercase tracking-[0.25em] text-gold">{eyebrow}</p>
        <h1 className="mt-4 text-balance font-serif text-6xl leading-none sm:text-8xl">{title}</h1>
        <p className="mx-auto mt-6 max-w-md leading-7 text-muted-foreground">{description}</p>

        {(orderReference || paymentId) && (
          <dl className="mx-auto mt-8 max-w-md space-y-2 border-y py-5 text-left text-sm">
            {orderReference && (
              <div className="flex items-baseline justify-between gap-4">
                <dt className="text-muted-foreground">Pedido</dt>
                <dd className="font-semibold tracking-wide break-all">{orderReference}</dd>
              </div>
            )}
            {paymentId && (
              <div className="flex items-baseline justify-between gap-4">
                <dt className="text-muted-foreground">Pagamento</dt>
                <dd className="font-semibold tracking-wide break-all">{paymentId}</dd>
              </div>
            )}
          </dl>
        )}

        {hint && (
          <div className="mx-auto mt-8 flex max-w-md items-center gap-3 border-y py-5 text-left">
            <HintIcon className="size-5 shrink-0 text-gold" />
            <p className="text-sm">{hint}</p>
          </div>
        )}

        <div className="mt-9 flex flex-wrap items-center justify-center gap-3">
          <Button asChild>
            <Link to={primaryAction.to}>{primaryAction.label}</Link>
          </Button>
          {secondaryAction && (
            <Button asChild variant="outline">
              <Link to={secondaryAction.to}>{secondaryAction.label}</Link>
            </Button>
          )}
        </div>
      </div>
    </main>
  );
}
