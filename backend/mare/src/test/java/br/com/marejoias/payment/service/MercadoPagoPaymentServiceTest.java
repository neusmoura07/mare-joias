package br.com.marejoias.payment.service;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mercadopago.client.preference.PreferenceItemRequest;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.net.MPResponse;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MercadoPagoPaymentServiceTest {

    private static final UUID ORDER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Long PAYMENT_ID = 987654321L;
    private static final String PREFERENCE_URL = "https://www.mercadopago.com.br/checkout/v1/redirect?pref_id=1";

    private TestableMercadoPagoPaymentService service;

    @BeforeEach
    void setUp() {
        service = new TestableMercadoPagoPaymentService();
        ReflectionTestUtils.setField(service, "successUrl", "https://loja/sucesso");
        ReflectionTestUtils.setField(service, "pendingUrl", "https://loja/pendente");
        ReflectionTestUtils.setField(service, "failureUrl", "https://loja/erro");
        ReflectionTestUtils.setField(service, "accessToken", "APP_USR-real-token");
        ReflectionTestUtils.setField(service, "simulated", false);
    }

    private Order order() {
        return Order.builder()
                .id(ORDER_ID)
                .status(OrderStatus.PENDING)
                .totalAmountCents(10000)
                .shippingFeeCents(0)
                .build();
    }

    private List<OrderItem> items() {
        return List.of(OrderItem.builder()
                .id(UUID.randomUUID())
                .productNameSnapshot("Anel de Prata")
                .size("18")
                .quantity(2)
                .unitPriceCentsSnapshot(5000)
                .build());
    }

    private ListAppender<ILoggingEvent> attachAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger(MercadoPagoPaymentService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private void detachAppender(ListAppender<ILoggingEvent> appender) {
        Logger logger = (Logger) LoggerFactory.getLogger(MercadoPagoPaymentService.class);
        logger.detachAppender(appender);
    }

    @Test
    @DisplayName("Não deve usar System.out, System.err ou printStackTrace no serviço")
    void shouldNotUseSystemOutOrPrintStackTrace() throws Exception {
        String source = Files.readString(
                Path.of("src/main/java/br/com/marejoias/payment/service/MercadoPagoPaymentService.java"));

        assertFalse(source.contains("System.out"), "O serviço não deve usar System.out");
        assertFalse(source.contains("System.err"), "O serviço não deve usar System.err");
        assertFalse(source.contains("printStackTrace"), "O serviço não deve usar printStackTrace");
        assertTrue(source.contains("LoggerFactory.getLogger(MercadoPagoPaymentService.class)"),
                "O serviço deve usar logger SLF4J estruturado");
    }

    @Test
    @DisplayName("Deve criar preferência com sucesso e preencher o paymentGatewayId do pedido")
    void shouldCreatePaymentPreferenceSuccessfully() {
        Order order = order();
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        String url = service.createPaymentPreference(order, items());

        assertEquals(PREFERENCE_URL, url);
        assertEquals("pref-123", order.getPaymentGatewayId());
    }

    @Test
    @DisplayName("Deve adicionar o item Frete quando shippingFeeCents for maior que zero")
    void shouldAddFreightItemWhenShippingFeeIsPositive() {
        Order order = order();
        order.setShippingFeeCents(700);
        order.setTotalAmountCents(10700);
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        service.createPaymentPreference(order, items());

        assertNotNull(service.lastPreferenceRequest);
        List<PreferenceItemRequest> requestItems = service.lastPreferenceRequest.getItems();
        assertEquals(2, requestItems.size());

        PreferenceItemRequest freight = requestItems.get(1);
        assertEquals("Frete", freight.getTitle());
        assertEquals(1, freight.getQuantity());
        assertEquals(0, freight.getUnitPrice().compareTo(new BigDecimal("7.00")));
        assertEquals("BRL", freight.getCurrencyId());
    }

    @Test
    @DisplayName("Deve incluir a cor no título do item quando o OrderItem possuir color")
    void shouldIncludeColorInItemTitleWhenPresent() {
        Order order = order();
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        List<OrderItem> coloredItems = List.of(OrderItem.builder()
                .id(UUID.randomUUID())
                .productNameSnapshot("Anel de Prata")
                .size("18")
                .color("Dourado")
                .quantity(2)
                .unitPriceCentsSnapshot(5000)
                .build());

        service.createPaymentPreference(order, coloredItems);

        assertEquals("Anel de Prata (Cor: Dourado) (Tam: 18)",
                service.lastPreferenceRequest.getItems().get(0).getTitle());
    }

    @Test
    @DisplayName("Não deve incluir cor no título do item quando o OrderItem não possuir color")
    void shouldNotIncludeColorInItemTitleWhenAbsent() {
        Order order = order();
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        service.createPaymentPreference(order, items());

        assertEquals("Anel de Prata (Tam: 18)",
                service.lastPreferenceRequest.getItems().get(0).getTitle());
    }

    @Test
    @DisplayName("Não deve adicionar o item Frete quando shippingFeeCents for zero ou nulo")
    void shouldNotAddFreightItemWhenShippingFeeIsNotPositive() {
        Order order = order();
        order.setShippingFeeCents(0);
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        service.createPaymentPreference(order, items());

        assertEquals(1, service.lastPreferenceRequest.getItems().size());
        assertEquals("Anel de Prata (Tam: 18)", service.lastPreferenceRequest.getItems().get(0).getTitle());

        Order nullFeeOrder = order();
        nullFeeOrder.setShippingFeeCents(null);
        service.createPaymentPreference(nullFeeOrder, items());

        assertEquals(1, service.lastPreferenceRequest.getItems().size());
    }

    @Test
    @DisplayName("Deve simular a preferência no modo dev com token placeholder, sem chamar o SDK")
    void shouldSimulatePaymentInDevMode() {
        ReflectionTestUtils.setField(service, "simulated", true);
        ReflectionTestUtils.setField(service, "accessToken",
                MercadoPagoPaymentService.DEV_PLACEHOLDER_ACCESS_TOKEN);
        Order order = order();

        String url = service.createPaymentPreference(order, items());

        assertEquals("DEV-PREF-" + ORDER_ID, order.getPaymentGatewayId());
        assertTrue(url.startsWith("https://loja/sucesso?external_reference=" + ORDER_ID));
        assertTrue(url.contains("&status=approved"));
        assertTrue(url.contains("&payment_id=DEV-"));
        assertFalse(service.createPreferenceCalled,
                "O SDK do Mercado Pago não deve ser chamado no modo simulado");
    }

    @Test
    @DisplayName("Não deve simular quando simulated=true mas o token for real")
    void shouldNotSimulateWithRealToken() {
        ReflectionTestUtils.setField(service, "simulated", true);
        ReflectionTestUtils.setField(service, "accessToken", "APP_USR-real-token");
        service.preferenceApiException = new MPApiException("erro da api",
                new MPResponse(502, Map.of(), "corpo-com-segredo"));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createPaymentPreference(order(), items()));

        assertEquals(MercadoPagoPaymentService.PAYMENT_UNAVAILABLE_MESSAGE, exception.getMessage());
        assertTrue(service.createPreferenceCalled, "Com token real o SDK deve ser chamado");
    }

    @Test
    @DisplayName("Não deve simular quando simulated=false mesmo com token placeholder")
    void shouldNotSimulateWhenSimulationDisabled() {
        ReflectionTestUtils.setField(service, "simulated", false);
        ReflectionTestUtils.setField(service, "accessToken",
                MercadoPagoPaymentService.DEV_PLACEHOLDER_ACCESS_TOKEN);
        service.preferenceApiException = new MPApiException("erro da api",
                new MPResponse(502, Map.of(), "corpo-com-segredo"));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.createPaymentPreference(order(), items()));

        assertEquals(MercadoPagoPaymentService.PAYMENT_UNAVAILABLE_MESSAGE, exception.getMessage());
        assertTrue(service.createPreferenceCalled, "Com simulação desligada o SDK deve ser chamado");
    }

    @Test
    @DisplayName("Deve logar erro estruturado e lançar IllegalStateException quando o Mercado Pago retornar MPApiException na criação")
    void shouldLogStructuredErrorWhenCreatePreferenceFailsWithApiException() {
        ListAppender<ILoggingEvent> appender = attachAppender();
        try {
            MPApiException apiException = new MPApiException("erro da api",
                    new MPResponse(502, Map.of(), "corpo-com-segredo"));
            service.preferenceApiException = apiException;

            IllegalStateException exception = assertThrows(IllegalStateException.class,
                    () -> service.createPaymentPreference(order(), items()));

            assertEquals(MercadoPagoPaymentService.PAYMENT_UNAVAILABLE_MESSAGE, exception.getMessage());
            assertSame(apiException, exception.getCause());

            assertEquals(1, appender.list.size());
            ILoggingEvent event = appender.list.get(0);
            assertEquals(Level.ERROR, event.getLevel());
            assertTrue(event.getFormattedMessage().contains(ORDER_ID.toString()));
            assertTrue(event.getFormattedMessage().contains("502"));
            assertFalse(event.getFormattedMessage().contains("corpo-com-segredo"),
                    "O conteúdo bruto da resposta não deve ser logado");
        } finally {
            detachAppender(appender);
        }
    }

    @Test
    @DisplayName("Deve logar e lançar IllegalStateException em falha genérica de comunicação na criação")
    void shouldLogErrorWhenCreatePreferenceFailsWithGenericException() {
        ListAppender<ILoggingEvent> appender = attachAppender();
        try {
            service.genericException = new MPException("falha de rede");

            IllegalStateException exception = assertThrows(IllegalStateException.class,
                    () -> service.createPaymentPreference(order(), items()));

            assertEquals(MercadoPagoPaymentService.PAYMENT_UNAVAILABLE_MESSAGE, exception.getMessage());
            assertEquals(1, appender.list.size());
            assertTrue(appender.list.get(0).getFormattedMessage().contains(ORDER_ID.toString()));
        } finally {
            detachAppender(appender);
        }
    }

    @Test
    @DisplayName("Deve consultar detalhes do pagamento com sucesso")
    void shouldGetPaymentDetailsSuccessfully() {
        Payment payment = mock(Payment.class);
        when(payment.getId()).thenReturn(PAYMENT_ID);
        when(payment.getExternalReference()).thenReturn(ORDER_ID.toString());
        when(payment.getStatus()).thenReturn("approved");
        when(payment.getTransactionAmount()).thenReturn(new BigDecimal("100.00"));
        when(payment.getCurrencyId()).thenReturn("BRL");
        service.payment = payment;

        MercadoPagoPaymentDetails details = service.getPaymentDetails(PAYMENT_ID);

        assertEquals(String.valueOf(PAYMENT_ID), details.paymentId());
        assertEquals(ORDER_ID, details.orderId());
        assertEquals("approved", details.status());
        assertEquals(new BigDecimal("100.00"), details.transactionAmount());
        assertEquals("BRL", details.currencyId());
    }

    @Test
    @DisplayName("Deve logar erro estruturado e lançar RuntimeException quando a consulta retornar MPApiException")
    void shouldLogStructuredErrorWhenGetPaymentDetailsFailsWithApiException() {
        ListAppender<ILoggingEvent> appender = attachAppender();
        try {
            MPApiException apiException = new MPApiException("erro da api",
                    new MPResponse(500, Map.of(), "corpo-com-segredo"));
            service.paymentApiException = apiException;

            RuntimeException exception = assertThrows(RuntimeException.class,
                    () -> service.getPaymentDetails(PAYMENT_ID));

            assertEquals("Erro ao consultar o pagamento no Mercado Pago", exception.getMessage());
            assertSame(apiException, exception.getCause());

            assertEquals(1, appender.list.size());
            ILoggingEvent event = appender.list.get(0);
            assertEquals(Level.ERROR, event.getLevel());
            assertTrue(event.getFormattedMessage().contains(String.valueOf(PAYMENT_ID)));
            assertTrue(event.getFormattedMessage().contains("500"));
            assertFalse(event.getFormattedMessage().contains("corpo-com-segredo"));
        } finally {
            detachAppender(appender);
        }
    }

    @Test
    @DisplayName("Deve rejeitar referência externa ausente ou malformada")
    void shouldRejectInvalidExternalReference() {
        Payment payment = mock(Payment.class);
        when(payment.getExternalReference()).thenReturn(null);
        service.payment = payment;

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.getPaymentDetails(PAYMENT_ID));

        assertEquals("Referência externa do pagamento inválida", exception.getMessage());
    }

    @Test
    @DisplayName("Deve incluir notificationUrl na preferência apenas quando configurada")
    void shouldSetNotificationUrlOnlyWhenConfigured() {
        Order order = order();
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        ReflectionTestUtils.setField(service, "notificationUrl", "");
        service.createPaymentPreference(order, items());
        assertNull(service.lastPreferenceRequest.getNotificationUrl());

        ReflectionTestUtils.setField(service, "notificationUrl", "  https://api.mare.com/api/v1/payments/webhook?source_news=webhooks  ");
        service.createPaymentPreference(order, items());
        assertEquals("https://api.mare.com/api/v1/payments/webhook?source_news=webhooks",
                service.lastPreferenceRequest.getNotificationUrl());
    }

    @Test
    @DisplayName("Deve priorizar pagamento aprovado ao buscar por referência externa")
    void shouldPrioritizeApprovedPaymentWhenSearchingByExternalReference() {
        Payment rejected = mock(Payment.class);
        when(rejected.getId()).thenReturn(111L);
        when(rejected.getExternalReference()).thenReturn(ORDER_ID.toString());
        when(rejected.getStatus()).thenReturn("rejected");

        Payment approved = mock(Payment.class);
        when(approved.getId()).thenReturn(PAYMENT_ID);
        when(approved.getExternalReference()).thenReturn(ORDER_ID.toString());
        when(approved.getStatus()).thenReturn("approved");
        when(approved.getTransactionAmount()).thenReturn(new BigDecimal("107.00"));
        when(approved.getCurrencyId()).thenReturn("BRL");

        service.searchResults = List.of(rejected, approved);

        var details = service.findLatestPaymentByExternalReference(ORDER_ID).orElseThrow();
        assertEquals(String.valueOf(PAYMENT_ID), details.paymentId());
        assertEquals("approved", details.status());
        assertEquals(new BigDecimal("107.00"), details.transactionAmount());
    }

    @Test
    @DisplayName("Deve rejeitar referência externa que não é UUID")
    void shouldRejectMalformedExternalReference() {
        Payment payment = mock(Payment.class);
        when(payment.getExternalReference()).thenReturn("nao-e-um-uuid");
        service.payment = payment;

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.getPaymentDetails(PAYMENT_ID));

        assertEquals("Referência externa do pagamento inválida", exception.getMessage());
    }

    @Test
    @DisplayName("Deve enviar item consolidado com desconto e frete batendo exatamente com totalAmountCents")
    void shouldSendConsolidatedDiscountedItemPlusFreightMatchingOrderTotal() {
        Order order = order();
        order.setCouponCode("POUPANCA10");
        order.setDiscountCents(1000);
        order.setShippingFeeCents(700);
        order.setTotalAmountCents(9700); // 10000 - 1000 + 700
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        service.createPaymentPreference(order, items());

        List<PreferenceItemRequest> requestItems = service.lastPreferenceRequest.getItems();
        assertEquals(2, requestItems.size());

        PreferenceItemRequest consolidated = requestItems.get(0);
        assertEquals(1, consolidated.getQuantity());
        assertEquals(0, consolidated.getUnitPrice().compareTo(new BigDecimal("90.00")));
        assertTrue(consolidated.getTitle().contains(ORDER_ID.toString()));
        assertTrue(consolidated.getTitle().contains("POUPANCA10"));
        assertTrue(consolidated.getUnitPrice().signum() >= 0);

        PreferenceItemRequest freight = requestItems.get(1);
        assertEquals("Frete", freight.getTitle());
        assertEquals(0, freight.getUnitPrice().compareTo(new BigDecimal("7.00")));

        BigDecimal itemsTotal = requestItems.stream()
                .map(item -> item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, itemsTotal.compareTo(new BigDecimal("97.00")));
        assertEquals(0, itemsTotal.movePointRight(2).compareTo(
                BigDecimal.valueOf(order.getTotalAmountCents())));
    }

    @Test
    @DisplayName("Deve enviar apenas item consolidado quando há desconto e frete grátis")
    void shouldSendOnlyConsolidatedItemWhenFreeShippingWithDiscount() {
        Order order = order();
        order.setCouponCode("FIXO20");
        order.setDiscountCents(2000);
        order.setShippingFeeCents(0);
        order.setTotalAmountCents(8000);
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        service.createPaymentPreference(order, items());

        List<PreferenceItemRequest> requestItems = service.lastPreferenceRequest.getItems();
        assertEquals(1, requestItems.size());
        assertEquals("Pedido " + ORDER_ID + " - Cupom FIXO20", requestItems.get(0).getTitle());
        assertEquals(0, requestItems.get(0).getUnitPrice().compareTo(new BigDecimal("80.00")));
        assertTrue(requestItems.get(0).getUnitPrice().signum() > 0);
    }

    @Test
    @DisplayName("Deve manter itens individuais quando discountCents é zero ou nulo")
    void shouldKeepIndividualItemsWhenNoDiscount() {
        Order order = order();
        order.setDiscountCents(0);
        Preference preference = mock(Preference.class);
        when(preference.getId()).thenReturn("pref-123");
        when(preference.getInitPoint()).thenReturn(PREFERENCE_URL);
        service.preference = preference;

        service.createPaymentPreference(order, items());

        List<PreferenceItemRequest> requestItems = service.lastPreferenceRequest.getItems();
        assertEquals(1, requestItems.size());
        assertEquals("Anel de Prata (Tam: 18)", requestItems.get(0).getTitle());
    }

    private static final class TestableMercadoPagoPaymentService extends MercadoPagoPaymentService {

        private Preference preference;
        private Payment payment;
        private List<Payment> searchResults = List.of();
        private MPApiException preferenceApiException;
        private MPApiException paymentApiException;
        private MPException genericException;
        private boolean createPreferenceCalled;
        private PreferenceRequest lastPreferenceRequest;

        @Override
        protected Preference createPreference(PreferenceRequest preferenceRequest) throws MPException, MPApiException {
            createPreferenceCalled = true;
            lastPreferenceRequest = preferenceRequest;
            if (preferenceApiException != null) {
                throw preferenceApiException;
            }
            if (genericException != null) {
                throw genericException;
            }
            return preference;
        }

        @Override
        protected Payment fetchPayment(Long paymentId) throws MPException, MPApiException {
            if (paymentApiException != null) {
                throw paymentApiException;
            }
            if (genericException != null) {
                throw genericException;
            }
            return payment;
        }

        @Override
        protected List<Payment> searchPaymentsByExternalReference(String externalReference)
                throws MPException, MPApiException {
            if (paymentApiException != null) {
                throw paymentApiException;
            }
            if (genericException != null) {
                throw genericException;
            }
            return searchResults;
        }
    }
}
