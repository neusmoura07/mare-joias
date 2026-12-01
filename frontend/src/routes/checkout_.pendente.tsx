import { createFileRoute } from "@tanstack/react-router";

import { CheckoutReturnView, parseMercadoPagoReturnSearch } from "@/components/checkout-return-view";

export const Route = createFileRoute("/checkout_/pendente")({
  validateSearch: parseMercadoPagoReturnSearch,
  head: () => ({
    meta: [
      { title: "Pagamento em análise — MARÉ" },
      {
        name: "description",
        content: "Seu pagamento está em análise no Mercado Pago e será confirmado em breve.",
      },
      { property: "og:title", content: "Pagamento em análise — MARÉ" },
      {
        property: "og:description",
        content: "Seu pagamento está em análise no Mercado Pago e será confirmado em breve.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: CheckoutPendentePage,
});

function CheckoutPendentePage() {
  const { external_reference, payment_id } = Route.useSearch();

  return (
    <CheckoutReturnView
      variant="pending"
      eyebrow="Pagamento em análise"
      title="Quase lá."
      description="Seu pagamento está aguardando compensação. Assim que o Mercado Pago confirmar, preparamos seu pedido com todo o cuidado."
      hint="Pix e boleto podem levar alguns minutos para serem compensados. Você receberá a confirmação por e-mail."
      externalReference={external_reference}
      paymentId={payment_id}
      primaryAction={{ label: "Continuar explorando", to: "/catalogo" }}
      secondaryAction={{ label: "Voltar à loja", to: "/" }}
    />
  );
}
