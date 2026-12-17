package br.com.marejoias.payment.service;

import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.notification.service.OrderNotificationService;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import br.com.marejoias.payment.controller.dto.OrderPaymentSyncDTO;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    @Mock
    private OrderNotificationService orderNotificationService;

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
    void shouldNotDoubleCountShippingFeeWhenTotalAmountAlreadyIncludesFreight() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        // CheckoutService salva totalAmountCents = subtotal (10000) + shippingFeeCents (700)
        order.setTotalAmountCents(10700);
        order.setShippingFeeCents(700);

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "107.00", "BRL"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PAID, order.getStatus());
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldTreatRedeliveredWebhookForSamePaymentIdAsIdempotent() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PAID);
        order.setPaymentGatewayId(String.valueOf(PAYMENT_ID));

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "approved"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.PAID, order.getStatus());
        verify(orderRepository, never()).save(any(Order.class));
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
        verify(productSizeRepository, never())
                .findByProductIdAndSizeNameAndColorForUpdate(any(), any(), any());
        verify(productSizeRepository, times(1)).save(productSize);
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldRestoreStockByColorWhenOrderItemHasColorSnapshot() {
        UUID orderId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        OrderItem item = OrderItem.builder()
                .order(order)
                .product(Product.builder().id(productId).build())
                .size("18")
                .color("Dourado")
                .quantity(2)
                .productNameSnapshot("Anel")
                .unitPriceCentsSnapshot(5000)
                .build();
        ProductSize productSize = ProductSize.builder()
                .id(UUID.randomUUID())
                .product(Product.builder().id(productId).build())
                .sizeName("18")
                .color("Dourado")
                .stockQuantity(5)
                .build();

        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID)).thenReturn(details(orderId, "refunded"));
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrderId(orderId)).thenReturn(List.of(item));
        when(productSizeRepository.findByProductIdAndSizeNameAndColorForUpdate(productId, "18", "Dourado"))
                .thenReturn(Optional.of(productSize));

        paymentService.processWebhook(SIGNATURE, REQUEST_ID, DATA_ID, "payment");

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(7, productSize.getStockQuantity());
        verify(productSizeRepository, times(1))
                .findByProductIdAndSizeNameAndColorForUpdate(productId, "18", "Dourado");
        verify(productSizeRepository, never())
                .findByProductIdAndSizeNameForUpdate(any(), any());
        verify(productSizeRepository, times(1)).save(productSize);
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

    @Test
    void shouldSyncPendingOrderAsPaidForOwnerUsingPaymentId() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        order.setUser(User.builder().email("cliente@mare.com").build());
        order.setTotalAmountCents(10700);
        order.setShippingFeeCents(700);

        Authentication auth = new UsernamePasswordAuthenticationToken(
                "cliente@mare.com", null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(orderId, "approved", "107.00", "BRL"));

        OrderPaymentSyncDTO result = paymentService.syncOrderPayment(orderId, String.valueOf(PAYMENT_ID), auth);

        assertEquals(orderId, result.orderId());
        assertEquals("PAID", result.status());
        assertEquals(String.valueOf(PAYMENT_ID), result.paymentGatewayId());
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldSyncPendingOrderByExternalReferenceWhenPaymentIdIsOmitted() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        order.setUser(User.builder().email("cliente@mare.com").build());

        Authentication auth = new UsernamePasswordAuthenticationToken(
                "cliente@mare.com", null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(mercadoPagoPaymentService.findLatestPaymentByExternalReference(orderId))
                .thenReturn(Optional.of(details(orderId, "approved", "100.00", "BRL")));

        OrderPaymentSyncDTO result = paymentService.syncOrderPayment(orderId, null, auth);

        assertEquals("PAID", result.status());
        assertEquals(String.valueOf(PAYMENT_ID), result.paymentGatewayId());
        verify(orderRepository, times(1)).save(order);
    }

    @Test
    void shouldKeepPendingStatusWhenNoPaymentIsFoundInGateway() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        order.setUser(User.builder().email("cliente@mare.com").build());

        Authentication auth = new UsernamePasswordAuthenticationToken(
                "cliente@mare.com", null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(mercadoPagoPaymentService.findLatestPaymentByExternalReference(orderId)).thenReturn(Optional.empty());

        OrderPaymentSyncDTO result = paymentService.syncOrderPayment(orderId, null, auth);

        assertEquals("PENDING", result.status());
        assertNull(result.paymentGatewayId());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldBlockSyncForNonOwnerCustomer() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        order.setUser(User.builder().email("dono@mare.com").build());

        Authentication intruder = new UsernamePasswordAuthenticationToken(
                "intruso@mare.com", null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        assertThrows(AccessDeniedException.class,
                () -> paymentService.syncOrderPayment(orderId, null, intruder));

        verifyNoInteractions(mercadoPagoPaymentService);
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldBlockSyncWhenPaymentIdBelongsToAnotherOrder() {
        UUID orderId = UUID.randomUUID();
        UUID anotherOrderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PENDING);
        order.setUser(User.builder().email("cliente@mare.com").build());

        Authentication auth = new UsernamePasswordAuthenticationToken(
                "cliente@mare.com", null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
        when(mercadoPagoPaymentService.getPaymentDetails(PAYMENT_ID))
                .thenReturn(details(anotherOrderId, "approved", "100.00", "BRL"));

        assertThrows(AccessDeniedException.class,
                () -> paymentService.syncOrderPayment(orderId, String.valueOf(PAYMENT_ID), auth));

        assertEquals(OrderStatus.PENDING, order.getStatus());
        verify(orderRepository, never()).save(any(Order.class));
    }

    @Test
    void shouldAllowAdminToSyncAnyOrder() {
        UUID orderId = UUID.randomUUID();
        Order order = order(orderId, OrderStatus.PAID);
        order.setUser(User.builder().email("cliente@mare.com").build());
        order.setPaymentGatewayId("99999");

        Authentication admin = new UsernamePasswordAuthenticationToken(
                "admin@mare.com", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

        OrderPaymentSyncDTO result = paymentService.syncOrderPayment(orderId, null, admin);

        assertEquals("PAID", result.status());
        assertEquals("99999", result.paymentGatewayId());
        verifyNoInteractions(mercadoPagoPaymentService);
    }

    @Test
    void shouldThrowEntityNotFoundWhenSyncingUnknownOrder() {
        UUID orderId = UUID.randomUUID();
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "cliente@mare.com", null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> paymentService.syncOrderPayment(orderId, null, auth));
    }
}
