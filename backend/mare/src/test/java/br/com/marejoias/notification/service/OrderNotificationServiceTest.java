package br.com.marejoias.notification.service;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.identity.domain.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderNotificationServiceTest {

    @Mock
    private EmailSender emailSender;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Test
    void shouldNotifyCustomerAndAdminOnOrderPaidAndEscapeHtml() {
        UUID orderId = UUID.randomUUID();
        User user = User.builder()
                .name("Maria <script>alert(1)</script>")
                .email("maria@teste.com")
                .build();
        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .status(OrderStatus.PAID)
                .totalAmountCents(15700)
                .shippingFeeCents(700)
                .discountCents(1000)
                .couponCode("BEMVINDA10")
                .shippingAddress("Rua das Flores, 10 — CEP 57000-000")
                .build();

        OrderItem item = OrderItem.builder()
                .order(order)
                .productNameSnapshot("Anel Solitário")
                .size("18")
                .color("Dourado")
                .quantity(1)
                .unitPriceCentsSnapshot(16000)
                .build();

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(List.of(item));

        OrderNotificationService service = new OrderNotificationService(
                emailSender, orderItemRepository, "admin@marejoias.com");

        service.notifyOrderPaid(order);

        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender, times(1)).sendHtmlEmail(
                eq("maria@teste.com"), anyString(), anyString(), htmlCaptor.capture());
        verify(emailSender, times(1)).sendHtmlEmail(
                eq("admin@marejoias.com"), eq("Admin Maré Joias"), anyString(), anyString());

        String customerHtml = htmlCaptor.getValue();
        assertFalse(customerHtml.contains("<script>"), "HTML dinâmico deve ser escapado contra XSS");
        assertTrue(customerHtml.contains("&lt;script&gt;"));
        assertTrue(customerHtml.contains("Anel Solitário"));
        assertTrue(customerHtml.contains("Dourado"));
        assertTrue(customerHtml.contains("BEMVINDA10"));
    }

    @Test
    void shouldNotifyCustomerOnOrderShipped() {
        UUID orderId = UUID.randomUUID();
        User user = User.builder().name("Ana").email("ana@teste.com").build();
        Order order = Order.builder()
                .id(orderId)
                .user(user)
                .status(OrderStatus.SHIPPED)
                .shippingAddress("Av. Beira Mar, 50")
                .build();

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(List.of());

        OrderNotificationService service = new OrderNotificationService(
                emailSender, orderItemRepository, "");

        service.notifyOrderShipped(order);

        verify(emailSender, times(1)).sendHtmlEmail(
                eq("ana@teste.com"), eq("Ana"), anyString(), anyString());
    }

    @Test
    void shouldSwallowEmailFailuresToProtectPaymentAndAdminFlows() {
        UUID orderId = UUID.randomUUID();
        User user = User.builder().name("João").email("joao@teste.com").build();
        Order order = Order.builder().id(orderId).user(user).status(OrderStatus.PAID).build();

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(List.of());
        doThrow(new RuntimeException("Brevo fora do ar"))
                .when(emailSender).sendHtmlEmail(anyString(), anyString(), anyString(), anyString());

        OrderNotificationService service = new OrderNotificationService(
                emailSender, orderItemRepository, "admin@marejoias.com");

        assertDoesNotThrow(() -> service.notifyOrderPaid(order));
    }
}
