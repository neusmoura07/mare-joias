import { useEffect, useState, type ComponentProps, type FormEvent } from "react";
import { createFileRoute, Link } from "@tanstack/react-router";
import { ShieldCheck, LockKeyhole, ExternalLink } from "lucide-react";
import { useCart } from "@/contexts/cart-context";
import { formatCurrency } from "@/lib/format";
import { clearStoredToken, getAuthSession } from "@/lib/auth";
import {
  ApiHttpError,
  createCustomerAddress,
  createCheckoutSession,
  getCustomerAddresses,
  type AddressDto,
  type CheckoutRequestPayload,
} from "@/services/api";
import {
  validateCoupon,
  type CouponValidationResponseDto,
} from "@/services/couponService";
import { getShippingConfig, getShippingQuote, type ShippingConfigDto, type ShippingQuoteDto } from "@/services/shippingService";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Spinner, LoadingOverlay } from "@/components/ui/spinner";

export const Route = createFileRoute("/checkout")({
  head: () => ({
    meta: [
      { title: "Checkout seguro — MARÉ" },
      { name: "description", content: "Finalize seu pedido de joias com segurança." },
    ],
  }),
  component: CheckoutPage,
});

const Field = ({ label, ...props }: { label: string } & ComponentProps<typeof Input>) => (
  <div className="space-y-2">
    <Label>{label}</Label>
    <Input required className="h-12" {...props} />
  </div>
);

const NEW_ADDRESS_OPTION = "new-address";

const CHECKOUT_ERROR_FALLBACK = "Não foi possível iniciar o pagamento. Tente novamente.";

const DEFAULT_SHIPPING_CONFIG: ShippingConfigDto = {
  freeShippingEnabled: true,
  freeShippingMinCents: 19999,
};

function CheckoutPage() {
  const { items, subtotal, clearCart } = useCart();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [needsLogin, setNeedsLogin] = useState(false);

  const [savedAddresses, setSavedAddresses] = useState<AddressDto[]>([]);
  const [addressesLoading, setAddressesLoading] = useState(true);
  const [selectedAddressId, setSelectedAddressId] = useState<string>(NEW_ADDRESS_OPTION);
  const [newZipCode, setNewZipCode] = useState("");
  const [shippingQuote, setShippingQuote] = useState<ShippingQuoteDto | null>(null);
  const [shippingLoading, setShippingLoading] = useState(false);
  const [shippingError, setShippingError] = useState<string | null>(null);
  const [shippingConfig, setShippingConfig] = useState<ShippingConfigDto>(DEFAULT_SHIPPING_CONFIG);

  const [couponInput, setCouponInput] = useState("");
  const [appliedCoupon, setAppliedCoupon] = useState<CouponValidationResponseDto | null>(null);
  const [couponError, setCouponError] = useState<string | null>(null);
  const [couponLoading, setCouponLoading] = useState(false);

  useEffect(() => {
    let active = true;

    getShippingConfig()
      .then((config) => {
        if (active) setShippingConfig(config);
      })
      .catch(() => {
        if (active) setShippingConfig(DEFAULT_SHIPPING_CONFIG);
      });

    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    const session = getAuthSession();

    if (!session) {
      setAddressesLoading(false);
      return;
    }

    let active = true;

    getCustomerAddresses(session.token)
      .then((data) => {
        if (!active) return;

        setSavedAddresses(data);
        setSelectedAddressId(data[0]?.id ?? NEW_ADDRESS_OPTION);
      })
      .catch((err: unknown) => {
        if (!active) return;

        if (err instanceof ApiHttpError && err.status === 401) {
          clearStoredToken();
          setNeedsLogin(true);
          setError("Sua sessão expirou ou você não está logado. Faça login para continuar.");
        }

        // Falha ao listar endereços não impede preencher um novo endereço manualmente.
        setSelectedAddressId(NEW_ADDRESS_OPTION);
      })
      .finally(() => {
        if (active) setAddressesLoading(false);
      });

    return () => {
      active = false;
    };
  }, []);

  const usingSavedAddress = selectedAddressId !== NEW_ADDRESS_OPTION;

  const selectedSavedAddress = savedAddresses.find((address) => address.id === selectedAddressId);
  const quoteZipCode = usingSavedAddress ? (selectedSavedAddress?.zipCode ?? "") : newZipCode;
  const quoteZipDigits = quoteZipCode.replace(/\D/g, "");

  // Consulta o frete no servidor sempre que houver um CEP completo (endereço salvo ou digitado).
  useEffect(() => {
    if (quoteZipDigits.length !== 8) {
      setShippingQuote(null);
      setShippingError(null);
      setShippingLoading(false);
      return;
    }

    let active = true;
    setShippingLoading(true);
    setShippingError(null);

    getShippingQuote(quoteZipDigits)
      .then((quote) => {
        if (active) setShippingQuote(quote);
      })
      .catch((err: unknown) => {
        if (!active) return;

        setShippingQuote(null);
        setShippingError(
          err instanceof Error
            ? err.message
            : "Não foi possível calcular o frete para este CEP."
        );
      })
      .finally(() => {
        if (active) setShippingLoading(false);
      });

    return () => {
      active = false;
    };
  }, [quoteZipDigits]);

  const shippingAvailable = shippingQuote?.available === true && shippingQuote.feeCents != null;
  const shippingUnavailable = shippingQuote !== null && !shippingQuote.available;
  const subtotalCents = Math.round(subtotal * 100);
  const couponDiscountCents = appliedCoupon?.discountCents ?? 0;
  const subtotalAfterDiscountCents = Math.max(0, subtotalCents - couponDiscountCents);
  const freeShippingEligible =
    shippingConfig.freeShippingEnabled &&
    subtotalAfterDiscountCents > shippingConfig.freeShippingMinCents;
  const missingForFreeShippingCents = Math.max(
    0,
    shippingConfig.freeShippingMinCents - subtotalAfterDiscountCents
  );
  const shippingFeeCents = shippingAvailable
    ? freeShippingEligible
      ? 0
      : (shippingQuote?.feeCents ?? 0)
    : 0;
  const checkoutTotal = (subtotalAfterDiscountCents + shippingFeeCents) / 100;

  const handleApplyCoupon = async () => {
    setError(null);
    setNeedsLogin(false);
    setCouponError(null);

    const code = couponInput.trim().toUpperCase();

    if (code.length === 0) {
      setCouponError("Informe o código do cupom.");
      return;
    }

    const session = getAuthSession();

    if (!session) {
      setNeedsLogin(true);
      setCouponError("Sua sessão expirou ou você não está logado. Faça login para aplicar o cupom.");
      return;
    }

    setCouponLoading(true);

    try {
      const result = await validateCoupon(code, subtotalCents, session.token);

      if (!result.valid) {
        setAppliedCoupon(null);
        setCouponError(result.message || "Cupom inválido.");
        return;
      }

      setAppliedCoupon(result);
      setCouponInput(result.code || code);
    } catch (err: unknown) {
      if (err instanceof ApiHttpError && err.status === 401) {
        setNeedsLogin(true);
      }

      setAppliedCoupon(null);
      setCouponError(
        err instanceof Error && err.message.trim().length > 0
          ? err.message
          : "Não foi possível validar o cupom."
      );
    } finally {
      setCouponLoading(false);
    }
  };

  const handleRemoveCoupon = () => {
    setAppliedCoupon(null);
    setCouponError(null);
    setCouponInput("");
  };

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!items.length) return;

    if (shippingUnavailable) {
      setError("O CEP informado está fora da área de entrega. Altere o endereço para continuar.");
      return;
    }

    setLoading(true);
    setError(null);
    setNeedsLogin(false);

    const session = getAuthSession();

    if (!session) {
      setNeedsLogin(true);
      setError("Sua sessão expirou ou você não está logado. Faça login para continuar.");
      setLoading(false);
      return;
    }

    const token = session.token;

    let addressId = selectedAddressId;

    try {
      if (!usingSavedAddress) {
        // 1. Cria o endereço de entrega apenas quando o cliente escolhe um novo
        const form = new FormData(event.currentTarget);

        addressId = await createCustomerAddress(
          {
            zipCode: String(form.get("zip")).trim(),
            street: `${form.get("address")} - ${form.get("city")}, ${form.get("state")}`,
          },
          token
        );
      }

      // 2. Cria o pedido e gera a preferência no Mercado Pago
      const checkoutPayload: CheckoutRequestPayload = {
        addressId,
        items: items.map((item) => ({
          sizeId: item.sizeId,
          quantity: item.quantity,
        })),
        ...(appliedCoupon ? { couponCode: appliedCoupon.code } : {}),
      };

      const { orderId, paymentUrl } = await createCheckoutSession(checkoutPayload, token);

      // Guarda o ID do pedido para referência nas telas de retorno e limpa o carrinho
      localStorage.setItem("mare_last_order_id", orderId);
      clearCart();

      // 3. Redireciona o cliente para o Checkout Pro do Mercado Pago
      window.location.href = paymentUrl;
    } catch (err: unknown) {
      // `ApiHttpError` estende `Error`, então a mensagem devolvida pela API é preservada.
      const message = err instanceof Error ? err.message.trim() : "";

      setError(message.length > 0 ? message : CHECKOUT_ERROR_FALLBACK);
      setLoading(false); // Só desativa o loading se der erro (evita clique duplo durante o redirect)
    }
  };

  if (!items.length) {
    return (
      <main className="mx-auto flex min-h-[60vh] max-w-xl flex-col items-center justify-center px-6 text-center">
        <h1 className="text-5xl">Seu carrinho está vazio</h1>
        <p className="mt-4 text-muted-foreground">Escolha suas peças antes de seguir para o checkout.</p>
        <Button asChild className="mt-8">
          <Link to="/catalogo">Explorar coleção</Link>
        </Button>
      </main>
    );
  }

  return (
    <main className="bg-ivory">
      <form
        onSubmit={submit}
        className="mx-auto grid max-w-[1240px] gap-12 px-5 py-12 sm:px-8 lg:grid-cols-[1fr_400px] lg:px-12 lg:py-20"
      >
        <div>
          <div className="mb-10">
            <p className="text-[11px] font-bold uppercase tracking-[0.25em] text-gold">Checkout seguro</p>
            <h1 className="mt-3 text-5xl sm:text-7xl">Finalizar pedido</h1>
          </div>

          {error && (
            <div
              role="alert"
              className="mb-6 rounded-md border border-red-200 bg-red-50 p-4 font-medium text-red-600"
            >
              <p>{error}</p>
              {needsLogin && (
                <Link
                  to="/login"
                  search={{ redirect: "/checkout" }}
                  className="mt-2 inline-block font-semibold underline underline-offset-4"
                >
                  Fazer login
                </Link>
              )}
            </div>
          )}

          <section className="bg-background p-5 sm:p-8">
            <h2 className="mb-6 text-3xl">Entrega</h2>

            {addressesLoading ? (
              <p className="text-sm text-muted-foreground">A carregar seus endereços...</p>
            ) : (
              <>
                {savedAddresses.length > 0 && (
                  <fieldset className="mb-6 space-y-3">
                    <legend className="mb-3 text-sm font-medium">
                      Escolha o endereço de entrega
                    </legend>

                    {savedAddresses.map((address) => {
                      const selected = selectedAddressId === address.id;

                      return (
                        <label
                          key={address.id}
                          htmlFor={`checkout-address-${address.id}`}
                          className={`flex cursor-pointer items-start gap-3 rounded-md border p-4 transition-colors ${
                            selected ? "border-primary bg-primary/5" : "border-input"
                          }`}
                        >
                          <input
                            id={`checkout-address-${address.id}`}
                            type="radio"
                            name="savedAddress"
                            value={address.id}
                            checked={selected}
                            onChange={() => setSelectedAddressId(address.id)}
                            className="mt-1"
                          />
                          <span>
                            <span className="block font-medium">{address.street}</span>
                            <span className="mt-1 block text-sm text-muted-foreground">
                              CEP {address.zipCode}
                            </span>
                          </span>
                        </label>
                      );
                    })}

                    <label
                      htmlFor="checkout-new-address"
                      className={`flex cursor-pointer items-start gap-3 rounded-md border p-4 transition-colors ${
                        usingSavedAddress ? "border-input" : "border-primary bg-primary/5"
                      }`}
                    >
                      <input
                        id="checkout-new-address"
                        type="radio"
                        name="savedAddress"
                        value={NEW_ADDRESS_OPTION}
                        checked={!usingSavedAddress}
                        onChange={() => setSelectedAddressId(NEW_ADDRESS_OPTION)}
                        className="mt-1"
                      />
                      <span>
                        <span className="block font-medium">Usar novo endereço</span>
                        <span className="mt-1 block text-sm text-muted-foreground">
                          Informe um endereço de entrega diferente.
                        </span>
                      </span>
                    </label>
                  </fieldset>
                )}

                {usingSavedAddress ? (
                  <p className="text-sm text-muted-foreground">
                    O pedido será entregue no endereço selecionado acima.
                  </p>
                ) : (
                  <div className="grid gap-5 sm:grid-cols-2">
                    <div className="sm:col-span-2">
                      <Field label="Nome completo" name="name" placeholder="Quem irá receber?" />
                    </div>
                    <Field
                      label="CEP"
                      name="zip"
                      placeholder="00000-000"
                      onChange={(event) => setNewZipCode(event.target.value)}
                    />
                    <Field label="Estado" name="state" placeholder="AL" maxLength={2} />
                    <div className="sm:col-span-2">
                      <Field
                        label="Endereço (Rua e número)"
                        name="address"
                        placeholder="Ex: Av. Silvio Carlos Viana, 123"
                      />
                    </div>
                    <div className="sm:col-span-2">
                      <Field label="Cidade" name="city" placeholder="Maceió" />
                    </div>
                  </div>
                )}
              </>
            )}
          </section>

          <section className="mt-5 bg-background p-5 sm:p-8">
            <div className="mb-4 flex items-center justify-between">
              <h2 className="text-3xl">Pagamento via Mercado Pago</h2>
              <ShieldCheck className="size-6 text-gold" />
            </div>
            <p className="text-sm leading-relaxed text-muted-foreground">
              Ao clicar em <strong>Ir para o pagamento</strong>, você será redirecionado para o ambiente seguro do{" "}
              <strong>Mercado Pago</strong>, onde poderá escolher pagar com <strong>Pix</strong>,{" "}
              <strong>Cartão de Crédito</strong> (em até 12x) ou <strong>Boleto</strong>.
            </p>
          </section>
        </div>

        <aside className="lg:sticky lg:top-32 lg:self-start">
          <div className="rounded-lg bg-primary p-6 text-primary-foreground sm:p-8">
            <h2 className="mb-6 text-3xl">Seu pedido</h2>
            <div className="space-y-5">
              {items.map((item) => (
                <div key={`${item.product.id}-${item.sizeId}-${item.color ?? "sem-cor"}`} className="flex gap-4">
                  <img src={item.product.imageUrl} alt="" className="size-20 rounded bg-white/10 object-cover" />
                  <div className="min-w-0 flex-1">
                    <p className="font-serif text-lg">{item.product.name}</p>
                    <p className="mt-1 text-xs text-primary-foreground/55">
                      Tam. {item.size}
                      {item.color ? ` · Cor ${item.color}` : ""} · Qtd. {item.quantity}
                    </p>
                    <p className="mt-2 text-xs font-semibold">
                      {formatCurrency((item.product.priceCents / 100) * item.quantity)}
                    </p>
                  </div>
                </div>
              ))}
            </div>
            <div className="mt-7 border-t border-primary-foreground/15 pt-5">
              <div className="flex flex-col gap-2">
                <label htmlFor="checkout-coupon-code" className="text-sm font-medium">
                  Cupom de desconto
                </label>
                <div className="flex gap-2">
                  <input
                    id="checkout-coupon-code"
                    type="text"
                    value={couponInput}
                    onChange={(event) => setCouponInput(event.target.value.toUpperCase())}
                    placeholder="Digite o código"
                    disabled={appliedCoupon !== null || couponLoading}
                    className="min-w-0 flex-1 rounded-md border border-primary-foreground/25 bg-transparent px-3 py-2 text-sm uppercase text-primary-foreground placeholder:text-primary-foreground/40 disabled:opacity-60"
                  />
                  {appliedCoupon ? (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={handleRemoveCoupon}
                      className="border-primary-foreground/30 bg-transparent text-primary-foreground hover:bg-primary-foreground/10 hover:text-primary-foreground"
                    >
                      Remover
                    </Button>
                  ) : (
                    <Button
                      type="button"
                      variant="gold"
                      size="sm"
                      onClick={() => void handleApplyCoupon()}
                      disabled={couponLoading || subtotalCents <= 0}
                      className="text-black hover:bg-gold/90"
                    >
                      {couponLoading ? "Validando..." : "Aplicar cupom"}
                    </Button>
                  )}
                </div>
                {couponError && (
                  <p role="alert" className="text-xs font-medium text-red-200">
                    {couponError}
                  </p>
                )}
                {appliedCoupon && (
                  <p role="status" className="text-xs font-medium text-gold">
                    Cupom {appliedCoupon.code} aplicado:{" "}
                    {appliedCoupon.message || "desconto calculado no servidor."}
                  </p>
                )}
              </div>
              <div className="mt-5 flex justify-between text-sm">
                <span>Subtotal</span>
                <span>{formatCurrency(subtotal)}</span>
              </div>
              {appliedCoupon && couponDiscountCents > 0 && (
                <div className="mt-3 flex justify-between text-sm text-gold">
                  <span>Desconto ({appliedCoupon.code})</span>
                  <span>-{formatCurrency(couponDiscountCents / 100)}</span>
                </div>
              )}
              <div className="mt-3 flex justify-between text-sm">
                <span>Frete</span>
                {shippingLoading ? (
                  <span className="inline-flex items-center gap-2 text-primary-foreground/70">
                    <Spinner size="sm" className="text-gold" /> A calcular...
                  </span>
                ) : shippingAvailable ? (
                  freeShippingEligible ? (
                    <span className="text-gold">Grátis</span>
                  ) : (
                    <span className="text-gold">{formatCurrency(shippingFeeCents / 100)}</span>
                  )
                ) : shippingUnavailable ? (
                  <span className="text-red-300">Indisponível</span>
                ) : (
                  <span className="text-primary-foreground/60">Informe o CEP</span>
                )}
              </div>
              {shippingAvailable && shippingQuote && (
                <p className="mt-2 text-xs text-primary-foreground/60">
                  Entrega em {shippingQuote.cityName} - {shippingQuote.state}
                </p>
              )}
              {shippingConfig.freeShippingEnabled &&
                !shippingUnavailable &&
                (freeShippingEligible ? (
                  shippingAvailable ? (
                    <p className="mt-2 text-xs font-semibold text-gold">
                      Você ganhou frete grátis!
                    </p>
                  ) : null
                ) : (
                  <p className="mt-2 text-xs text-primary-foreground/60">
                    Frete grátis acima de{" "}
                    {formatCurrency(shippingConfig.freeShippingMinCents / 100)}. Faltam{" "}
                    {formatCurrency(missingForFreeShippingCents / 100)}.
                  </p>
                ))}
              {shippingUnavailable && (
                <p
                  role="alert"
                  className="mt-3 rounded-md border border-red-300/60 bg-red-500/15 px-3 py-2 text-xs font-medium text-red-100"
                >
                  {shippingQuote?.message ?? "Este CEP está fora da área de entrega."}
                </p>
              )}
              {shippingError && <p className="mt-3 text-xs text-red-200">{shippingError}</p>}
              <div className="mt-5 flex justify-between border-t border-primary-foreground/15 pt-5 text-lg font-bold">
                <span>Total</span>
                <span>{formatCurrency(checkoutTotal)}</span>
              </div>
            </div>
            <Button
              type="submit"
              variant="gold"
              size="lg"
              className="mt-7 w-full text-black hover:bg-gold/90"
              disabled={loading || shippingUnavailable}
            >
              {loading ? (
                "Redirecionando..."
              ) : (
                <>
                  Ir para o pagamento <ExternalLink className="ml-2 size-4" />
                </>
              )}
            </Button>
            <p className="mt-4 flex items-center justify-center gap-2 text-[10px] uppercase tracking-widest text-primary-foreground/50">
              <LockKeyhole className="size-3" /> Ambiente protegido · Mercado Pago
            </p>
          </div>
        </aside>
      </form>
      <LoadingOverlay show={loading || addressesLoading || couponLoading} />
    </main>
  );
}