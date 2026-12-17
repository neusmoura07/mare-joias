import { useCallback, useEffect, useRef, useState } from "react";
import { Link } from "@tanstack/react-router";
import { Check, CircleX, Clock, Mail, RefreshCw, type LucideIcon } from "lucide-react";

import { Button } from "@/components/ui/button";
import { getAuthSession } from "@/lib/auth";
import { syncOrderPayment } from "@/services/api";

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

const PAYMENT_STATUS_LABELS: Record<string, string> = {
  PAID: "Pagamento confirmado",
  PENDING: "Aguardando confirmação",
  CANCELLED: "Pagamento cancelado",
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
  const [isAuthenticated, setIsAuthenticated] = useState(false);
  const [paymentStatus, setPaymentStatus] = useState<string | null>(null);
  const [syncingPayment, setSyncingPayment] = useState(false);
  const [syncError, setSyncError] = useState<string | null>(null);
  const requestSequence = useRef(0);

  // Lido apenas após a hidratação para evitar mismatch de SSR com o localStorage.
  useEffect(() => {
    try {
      const stored = window.localStorage.getItem("mare_last_order_id");
      setStoredOrderId(stored && stored.trim().length > 0 ? stored : null);
    } catch {
      setStoredOrderId(null);
    }

    setIsAuthenticated(Boolean(getAuthSession()));
  }, []);

  useEffect(
    () => () => {
      requestSequence.current += 1;
    },
    []
  );

  const preset = VARIANT_PRESETS[variant];
  const Icon = preset.icon;
  const HintIcon = preset.hintIcon;
  const orderReference = externalReference ?? storedOrderId ?? undefined;

  const performSync = useCallback(async () => {
    if (!orderReference || variant === "failure") return;

    const session = getAuthSession();

    if (!session) return;

    const sequence = ++requestSequence.current;

    setSyncingPayment(true);
    setSyncError(null);

    try {
      const result = await syncOrderPayment(orderReference, session.token, paymentId);

      if (requestSequence.current === sequence) {
        setPaymentStatus(result.status);
      }
    } catch (err: unknown) {
      if (requestSequence.current === sequence) {
        setSyncError(
          err instanceof Error ? err.message : "Não foi possível verificar o pagamento."
        );
      }
    } finally {
      if (requestSequence.current === sequence) {
        setSyncingPayment(false);
      }
    }
  }, [orderReference, paymentId, variant]);

  useEffect(() => {
    if (variant === "failure" || !orderReference) return;
    if (!getAuthSession()) return;

    void performSync();
  }, [variant, orderReference, performSync]);

  const normalizedStatus = paymentStatus ? paymentStatus.toUpperCase() : null;
  const paymentStatusLabel = normalizedStatus
    ? (PAYMENT_STATUS_LABELS[normalizedStatus] ?? paymentStatus)
    : null;
  const canSyncPayment = variant !== "failure" && isAuthenticated && Boolean(orderReference);
  const showVerifyButton =
    canSyncPayment &&
    (normalizedStatus === "PENDING" || (normalizedStatus === null && syncError !== null));

  return (
    <main className="flex min-h-[70vh] items-center justify-center bg-ivory px-5 py-20">
      <div className="max-w-2xl text-center">
        <div className={`mx-auto flex size-20 items-center justify-center rounded-full ${preset.iconClassName}`}>
          <Icon className="size-9" />
        </div>
        <p className="mt-8 text-[11px] font-bold uppercase tracking-[0.25em] text-gold">{eyebrow}</p>
        <h1 className="mt-4 text-balance font-serif text-6xl leading-none sm:text-8xl">{title}</h1>
        <p className="mx-auto mt-6 max-w-md leading-7 text-muted-foreground">{description}</p>

        {canSyncPayment && (
          <div className="mx-auto mt-6 max-w-md border-y py-4 text-sm" role="status" aria-live="polite">
            {syncingPayment && !paymentStatusLabel && (
              <p className="text-muted-foreground">Verificando pagamento...</p>
            )}
            {paymentStatusLabel && (
              <p className="font-semibold text-foreground">{paymentStatusLabel}</p>
            )}
            {syncError && (
              <p role="alert" className="mt-2 font-medium text-red-600">
                {syncError}
              </p>
            )}
          </div>
        )}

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
          {showVerifyButton && (
            <Button
              type="button"
              variant="outline"
              onClick={() => void performSync()}
              disabled={syncingPayment}
            >
              Verificar pagamento
            </Button>
          )}
          {canSyncPayment && (
            <Button asChild variant="outline">
              <Link to="/minha-conta">Ver meus pedidos</Link>
            </Button>
          )}
        </div>
      </div>
    </main>
  );
}
