package br.com.marejoias.payment.service;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.preference.PreferenceBackUrlsRequest;
import com.mercadopago.client.preference.PreferenceClient;
import com.mercadopago.client.preference.PreferenceItemRequest;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.net.MPResultsResourcesPage;
import com.mercadopago.net.MPSearchRequest;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class MercadoPagoPaymentService {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoPaymentService.class);

    static final String DEV_PLACEHOLDER_ACCESS_TOKEN = "TEST-token-de-desenvolvimento";
    static final String PAYMENT_UNAVAILABLE_MESSAGE =
            "Não foi possível iniciar o pagamento no momento. Tente novamente.";

    @Value("${mercadopago.back-urls.success}")
    private String successUrl;

    @Value("${mercadopago.back-urls.pending}")
    private String pendingUrl;

    @Value("${mercadopago.back-urls.failure}")
    private String failureUrl;

    @Value("${mercadopago.access-token:}")
    private String accessToken;

    @Value("${mercadopago.simulated:false}")
    private boolean simulated;

    @Value("${mercadopago.notification-url:}")
    private String notificationUrl;

    public String createPaymentPreference(Order order, List<OrderItem> items) {
        if (isDevSimulationEnabled()) {
            order.setPaymentGatewayId("DEV-PREF-" + order.getId());
            return successUrl + "?external_reference=" + order.getId()
                    + "&status=approved&payment_id=DEV-" + System.currentTimeMillis();
        }

        int shippingFeeCents = order.getShippingFeeCents() != null ? order.getShippingFeeCents() : 0;
        boolean hasDiscount = order.getDiscountCents() != null && order.getDiscountCents() > 0;
        List<PreferenceItemRequest> preferenceItems = new ArrayList<>();

        if (hasDiscount) {
            // A API do Mercado Pago não aceita unitPrice negativo. Com desconto,
            // consolidamos os produtos em um único item já com o valor descontado
            // para que a soma dos itens bata exatamente com totalAmountCents.
            int totalAmountCents = order.getTotalAmountCents() != null ? order.getTotalAmountCents() : 0;
            int discountedProductsCents = Math.max(0, totalAmountCents - shippingFeeCents);

            if (discountedProductsCents > 0) {
                BigDecimal precoConsolidado = BigDecimal.valueOf(discountedProductsCents)
                        .movePointLeft(2);

                preferenceItems.add(PreferenceItemRequest.builder()
                        .id("pedido-" + order.getId())
                        .title(buildDiscountedItemsTitle(order))
                        .quantity(1)
                        .unitPrice(precoConsolidado)
                        .currencyId("BRL")
                        .build());
            }
        } else {
            items.stream().map(item -> {
                BigDecimal precoUnitario = new BigDecimal(item.getUnitPriceCentsSnapshot())
                        .divide(new BigDecimal(100));

                String title = buildItemTitle(item);

                return PreferenceItemRequest.builder()
                        .id(item.getId().toString())
                        .title(title)
                        .quantity(item.getQuantity())
                        .unitPrice(precoUnitario)
                        .currencyId("BRL")
                        .build();
            }).forEach(preferenceItems::add);
        }

        // O total do pedido já inclui o frete; o item precisa existir na preferência
        // para que a soma dos itens bata com totalAmountCents no Mercado Pago.
        if (shippingFeeCents > 0) {
            BigDecimal freteUnitario = BigDecimal.valueOf(shippingFeeCents).movePointLeft(2);

            preferenceItems.add(PreferenceItemRequest.builder()
                    .id("frete")
                    .title("Frete")
                    .quantity(1)
                    .unitPrice(freteUnitario)
                    .currencyId("BRL")
                    .build());
        }

        PreferenceBackUrlsRequest backUrls = PreferenceBackUrlsRequest.builder()
                .success(successUrl)
                .pending(pendingUrl)
                .failure(failureUrl)
                .build();

        PreferenceRequest.PreferenceRequestBuilder preferenceBuilder = PreferenceRequest.builder()
                .items(preferenceItems)
                .backUrls(backUrls)
                .autoReturn("approved")
                .externalReference(order.getId().toString());

        if (notificationUrl != null && !notificationUrl.isBlank()) {
            preferenceBuilder.notificationUrl(notificationUrl.trim());
        }

        PreferenceRequest preferenceRequest = preferenceBuilder.build();

        try {
            Preference preference = createPreference(preferenceRequest);
            order.setPaymentGatewayId(preference.getId());
            return preference.getInitPoint();

        } catch (MPApiException e) {
            // Nunca logar o conteúdo bruto da resposta nem o access-token: pode conter PII.
            log.error("Falha ao criar preferência de pagamento no Mercado Pago. orderId={} statusCode={} message={}",
                    order.getId(), e.getStatusCode(), e.getMessage());
            throw new IllegalStateException(PAYMENT_UNAVAILABLE_MESSAGE, e);

        } catch (Exception e) {
            log.error("Erro inesperado ao criar preferência de pagamento no Mercado Pago. orderId={}",
                    order.getId(), e);
            throw new IllegalStateException(PAYMENT_UNAVAILABLE_MESSAGE, e);
        }
    }

    private String buildItemTitle(OrderItem item) {
        String color = item.getColor();
        String colorSuffix = (color != null && !color.isBlank()) ? " (Cor: " + color.trim() + ")" : "";
        return item.getProductNameSnapshot() + colorSuffix + " (Tam: " + item.getSize() + ")";
    }

    private String buildDiscountedItemsTitle(Order order) {
        String title = "Pedido " + order.getId();
        if (order.getCouponCode() != null && !order.getCouponCode().isBlank()) {
            title += " - Cupom " + order.getCouponCode().trim();
        }
        return title;
    }

    /**
     * Simulação permitida apenas em desenvolvimento: exige a flag explícita e o
     * token placeholder, evitando ativar o modo simulado com credenciais reais.
     */
    private boolean isDevSimulationEnabled() {
        return simulated && DEV_PLACEHOLDER_ACCESS_TOKEN.equals(accessToken);
    }

    public MercadoPagoPaymentDetails getPaymentDetails(Long paymentId) {
        try {
            Payment payment = fetchPayment(paymentId);

            String externalReference = payment.getExternalReference();
            if (externalReference == null || externalReference.isBlank()) {
                throw new IllegalArgumentException("Referência externa do pagamento inválida");
            }

            UUID orderId;
            try {
                orderId = UUID.fromString(externalReference);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Referência externa do pagamento inválida");
            }

            return new MercadoPagoPaymentDetails(
                    String.valueOf(payment.getId()),
                    orderId,
                    payment.getStatus(),
                    payment.getTransactionAmount(),
                    payment.getCurrencyId()
            );

        } catch (MPApiException e) {
            log.error("Falha ao consultar pagamento no Mercado Pago. paymentId={} statusCode={} message={}",
                    paymentId, e.getStatusCode(), e.getMessage());
            throw new RuntimeException("Erro ao consultar o pagamento no Mercado Pago", e);

        } catch (MPException e) {
            log.error("Erro de comunicação ao consultar pagamento no Mercado Pago. paymentId={}", paymentId, e);
            throw new RuntimeException("Erro ao consultar o pagamento no Mercado Pago", e);
        }
    }

    public Optional<MercadoPagoPaymentDetails> findLatestPaymentByExternalReference(UUID orderId) {
        if (isDevSimulationEnabled()) {
            return Optional.empty();
        }

        try {
            List<Payment> payments = searchPaymentsByExternalReference(orderId.toString());
            if (payments == null || payments.isEmpty()) {
                return Optional.empty();
            }

            List<Payment> matchingPayments = payments.stream()
                    .filter(payment -> payment != null
                            && payment.getId() != null
                            && orderId.toString().equals(payment.getExternalReference()))
                    .toList();

            if (matchingPayments.isEmpty()) {
                return Optional.empty();
            }

            Payment selected = matchingPayments.stream()
                    .filter(payment -> "approved".equalsIgnoreCase(payment.getStatus()))
                    .findFirst()
                    .orElse(matchingPayments.get(0));

            return Optional.of(new MercadoPagoPaymentDetails(
                    String.valueOf(selected.getId()),
                    orderId,
                    selected.getStatus(),
                    selected.getTransactionAmount(),
                    selected.getCurrencyId()
            ));

        } catch (MPApiException e) {
            log.error("Falha ao buscar pagamentos por referência externa no Mercado Pago. orderId={} statusCode={} message={}",
                    orderId, e.getStatusCode(), e.getMessage());
            throw new RuntimeException("Erro ao consultar o pagamento no Mercado Pago", e);

        } catch (MPException e) {
            log.error("Erro de comunicação ao buscar pagamentos por referência externa no Mercado Pago. orderId={}",
                    orderId, e);
            throw new RuntimeException("Erro ao consultar o pagamento no Mercado Pago", e);
        }
    }

    /**
     * Ponto de extensão para testes: criação da preferência no SDK.
     */
    protected Preference createPreference(PreferenceRequest preferenceRequest) throws MPException, MPApiException {
        return new PreferenceClient().create(preferenceRequest);
    }

    /**
     * Ponto de extensão para testes: consulta do pagamento no SDK.
     */
    protected Payment fetchPayment(Long paymentId) throws MPException, MPApiException {
        return new PaymentClient().get(paymentId);
    }

    /**
     * Ponto de extensão para testes: busca de pagamentos por referência externa no SDK.
     */
    protected List<Payment> searchPaymentsByExternalReference(String externalReference)
            throws MPException, MPApiException {
        MPSearchRequest searchRequest = MPSearchRequest.builder()
                .limit(10)
                .offset(0)
                .filters(Map.of(
                        "external_reference", externalReference,
                        "sort", "date_created",
                        "criteria", "desc"
                ))
                .build();

        MPResultsResourcesPage<Payment> page = new PaymentClient().search(searchRequest);
        return page != null && page.getResults() != null ? page.getResults() : List.of();
    }
}
