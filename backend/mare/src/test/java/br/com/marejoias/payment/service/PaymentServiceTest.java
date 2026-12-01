package br.com.marejoias.payment.service;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class PaymentServiceTest {

    private static final String SIGNATURE = "ts=1704908010,v1=assinatura-valida";
    private static final String REQUEST_ID = "req-123";
    private static final String DATA_ID = "12345";
    private static final Long PAYMENT_ID = 12345L;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private MercadoPagoWebhookVerifier webhookVerifier;

    @Mock
    private MercadoPagoPaymentService mercadoPagoPaymentService;

    @InjectMocks
    private PaymentService paymentService;

    private MercadoPagoPaymentDetails details(UUID orderId, String status) {
        return new MercadoPagoPaymentDetails(String.valueOf(PAYMENT_ID), orderId, status);
    }

    @Test
    void shouldMarkOrderAsPaidWhenPaymentStatusIsApproved() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.builder().id(orderId).status(OrderStatus.PENDING).build();

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "approved"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PAID, order.getStatus());
        assertEquals(String.valueOf(PAYMENT_ID), order.getPaymentGatewayId());
        verify(webhookVerifier, times(1)).verify(SIGNATURE, REQUEST_ID, DATA_ID);
        verify(orderRepository, times(1)).save(order);
    }

    @ParameterizedTest
    @ValueSource(strings = {"rejected", "cancelled", "refunded", "charged_back"})
    void shouldCancelOrderWhenPaymentStatusIsCancellationLike(String status) {
        UUID orderId = UUID.randomUUID();
        Order order = Order.builder().id(orderId).status(OrderStatus.PENDING).build();

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, status));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(String.valueOf(PAYMENT_ID), order.getPaymentGatewayId());
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldKeepCurrentStatusWhenPaymentStatusIsIntermediate() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.builder().id(orderId).status(OrderStatus.PENDING).build();

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "in_process"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(String.valueOf(PAYMENT_ID), order.getPaymentGatewayId());
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldThrowExceptionWhenOrderIsAlreadyPaid() {
        UUID orderId = UUID.randomUUID();
        Order order = Order.builder().id(orderId).status(OrderStatus.PAID).build();

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "approved"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Este pedido já foi pago anteriormente", exception.getMessage());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldThrowExceptionWhenOrderNotFound() {
        UUID orderId = UUID.randomUUID();

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "approved"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Pedido não encontrado", exception.getMessage());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldAbortBeforeConsultingGatewayWhenSignatureIsInvalid() {
        doThrow(new SecurityException("Assinatura do webhook inválida"))
                .when(webhookVerifier).verify(any(), any(), any());

        assertThrows(SecurityException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        verifyNoInteractions(mercadoPagoPaymentService);
        verifyNoInteractions(orderRepository);
    }

    @Test
    void shouldIgnoreNonPaymentEvents() {
        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "merchant_order");

        verify(webhookVerifier, times(1)).verify(SIGNATURE, REQUEST_ID, DATA_ID);
        verifyNoInteractions(mercadoPagoPaymentService);
        verifyNoInteractions(orderRepository);
    }
}
