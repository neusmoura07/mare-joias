package br.com.marejoias.payment.service;

import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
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
    private OrderItemRepository orderItemRepository;

    @Mock
    private ProductSizeRepository productSizeRepository;

    @Mock
    private MercadoPagoWebhookVerifier webhookVerifier;

    @Mock
    private MercadoPagoPaymentService mercadoPagoPaymentService;

    @InjectMocks
    private PaymentService paymentService;

    private MercadoPagoPaymentDetails details(UUID orderId, String status) {
        return details(orderId, status, "100.00", "BRL");
    }

    private MercadoPagoPaymentDetails details(UUID orderId, String status, String amount, String currency) {
        BigDecimal transactionAmount = amount != null ? new BigDecimal(amount) : null;
        return new MercadoPagoPaymentDetails(
                String.valueOf(PAYMENT_ID), orderId, status, transactionAmount, currency);
    }

    private Order order(UUID orderId, OrderStatus status) {
        return Order.builder()
                .id(orderId)
                .status(status)
                .totalAmountCents(10000)
                .shippingFeeCents(0)
                .build();
    }

    private OrderItem itemFor(Order order, UUID productId, String size, int quantity) {
        Product product = Product.builder().id(productId).build();
        return OrderItem.builder()
                .order(order)
                .product(product)
                .size(size)
                .quantity(quantity)
                .productNameSnapshot("Produto")
                .unitPriceCentsSnapshot(5000)
                .build();
    }

    @Test
    void shouldMarkOrderAsPaidWhenPaymentStatusAndAmountAreValid() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "approved"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PAID, order.getStatus());
        assertEquals(String.valueOf(PAYMENT_ID), order.getPaymentGatewayId());
        verify(webhookVerifier, times(1)).verify(SIGNATURE, REQUEST_ID, DATA_ID);
        verify(orderRepository, times(1)).save(order);
        // Aprovação não deve estornar estoque
        verifyNoInteractions(orderItemRepository, productSizeRepository);
    }

    @Test
    void shouldIncludeShippingFeeWhenValidatingTransactionAmount() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        order.setTotalAmountCents(9000);
        order.setShippingFeeCents(1000);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "approved"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PAID, order.getStatus());
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldIgnoreTrailingZerosBeyondCentsWhenAmountMatches() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "100.000", "brl"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PAID, order.getStatus());
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldRejectApprovedPaymentWithDivergentAmount() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "99.99", "BRL"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Valor do pagamento divergente do valor do pedido", exception.getMessage());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectApprovedPaymentWithSubCentPrecision() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "100.001", "BRL"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Valor do pagamento divergente do valor do pedido", exception.getMessage());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectApprovedPaymentWithNullAmount() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", null, "BRL"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Valor do pagamento inválido", exception.getMessage());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectApprovedPaymentWithNegativeAmount() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "-100.00", "BRL"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Valor do pagamento inválido", exception.getMessage());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectApprovedPaymentWithNonBrlCurrency() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "100.00", "USD"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Moeda do pagamento incompatível com o pedido (esperado BRL)", exception.getMessage());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectApprovedPaymentWithNullCurrency() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "100.00", null));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Moeda do pagamento incompatível com o pedido (esperado BRL)", exception.getMessage());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldBlockApprovedPaymentForOrderAlreadyCancelled() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.CANCELLED);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "approved"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment"));

        assertEquals("Pedido cancelado não pode ser aprovado", exception.getMessage());
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        verify(orderRepository, never()).save(any(Order.class));
        verifyNoInteractions(orderItemRepository, productSizeRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"rejected", "cancelled", "refunded", "charged_back"})
    void shouldRestoreStockAndCancelOrderWhenPaymentStatusIsCancellationLike(String status) {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        OrderItem item = itemFor(order, productId, "18", 2);
        ProductSize productSize = ProductSize.builder()
                .id(UUID.randomUUID())
                .product(Product.builder().id(productId).build())
                .sizeName("18")
                .stockQuantity(5)
                .build();

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, status));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(orderId)).thenReturn(List.of(item));
        when(productSizeRepository.findByProductIdAndSizeNameForUpdate(productId, "18"))
                .thenReturn(Optional.of(productSize));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(String.valueOf(PAYMENT_ID), order.getPaymentGatewayId());
        assertEquals(7, productSize.getStockQuantity());
        verify(productSizeRepository, times(1))
                .findByProductIdAndSizeNameForUpdate(productId, "18");
        verify(productSizeRepository, times(1)).save(productSize);
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldNotRestoreStockTwiceWhenOrderIsAlreadyCancelled() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.CANCELLED);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "rejected"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        verifyNoInteractions(orderItemRepository, productSizeRepository);
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldKeepCurrentStatusWhenPaymentStatusIsIntermediate() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "in_process"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(String.valueOf(PAYMENT_ID), order.getPaymentGatewayId());
        verify(orderRepository, times(1)).save(order);
        verifyNoInteractions(orderItemRepository, productSizeRepository);
    }

    @Test
    void shouldThrowExceptionWhenOrderIsAlreadyPaid() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PAID);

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
        verifyNoInteractions(orderItemRepository, productSizeRepository);
    }

    @Test
    void shouldIgnoreNonPaymentEvents() {
        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "merchant_order");

        verify(webhookVerifier, times(1)).verify(SIGNATURE, REQUEST_ID, DATA_ID);
        verifyNoInteractions(mercadoPagoPaymentService);
        verifyNoInteractions(orderRepository);
        verifyNoInteractions(orderItemRepository, productSizeRepository);
    }
}
