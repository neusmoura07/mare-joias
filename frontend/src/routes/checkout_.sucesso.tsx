import { createFileRoute } from "@tanstack/react-router";

import { CheckoutReturnView, parseMercadoPagoReturnSearch } from "@/components/checkout-return-view";

export const Route = createFileRoute("/checkout_/sucesso")({
  validateSearch: parseMercadoPagoReturnSearch,
  head: () => ({
    meta: [
      { title: "Pagamento aprovado — MARÉ" },
      {
        name: "description",
        content: "Seu pagamento foi aprovado e o pedido de joias MARÉ já está em preparação.",
      },
      { property: "og:title", content: "Pagamento aprovado — MARÉ" },
      {
        property: "og:description",
        content: "Seu pagamento foi aprovado e o pedido de joias MARÉ já está em preparação.",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: CheckoutSucessoPage,
});

function CheckoutSucessoPage() {
  const { external_reference, payment_id } = Route.useSearch();

  return (
    <CheckoutReturnView
      variant="success"
      eyebrow="Pagamento aprovado"
      title="Agora é só brilhar."
      description="Recebemos seu pagamento e seu pedido já está sendo preparado com todo o cuidado."
      hint="Você receberá as atualizações da entrega por e-mail."
      externalReference={external_reference}
      paymentId={payment_id}
      primaryAction={{ label: "Continuar explorando", to: "/catalogo" }}
      secondaryAction={{ label: "Voltar à loja", to: "/" }}
    />
  );
}
