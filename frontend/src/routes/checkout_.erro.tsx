import { createFileRoute } from "@tanstack/react-router";

import { CheckoutReturnView, parseMercadoPagoReturnSearch } from "@/components/checkout-return-view";

export const Route = createFileRoute("/checkout_/erro")({
  validateSearch: parseMercadoPagoReturnSearch,
  head: () => ({
    meta: [
      { title: "Pagamento não concluído — MARÉ" },
      {
        name: "description",
        content: "Seu pagamento não foi concluído ou foi cancelado. Nenhum valor foi cobrado.",
      },
      { property: "og:title", content: "Pagamento não concluído — MARÉ" },
      {
        property: "og:description",
        content: "Seu pagamento não foi concluído ou foi cancelado. Nenhum valor foi cobrado.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: CheckoutErroPage,
});

function CheckoutErroPage() {
  const { external_reference, payment_id } = Route.useSearch();

  return (
    <CheckoutReturnView
      variant="failure"
      eyebrow="Pagamento não concluído"
      title="Algo saiu do ritmo."
      description="O pagamento não foi concluído ou foi cancelado. Nenhum valor foi cobrado. Você pode refazer o pedido quando quiser."
      hint="É só escolher novamente suas peças no catálogo e finalizar o pedido com outra forma de pagamento."
      externalReference={external_reference}
      paymentId={payment_id}
      primaryAction={{ label: "Voltar ao catálogo", to: "/catalogo" }}
      secondaryAction={{ label: "Ir para a loja", to: "/" }}
    />
  );
}
