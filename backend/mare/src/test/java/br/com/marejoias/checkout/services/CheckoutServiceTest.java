package br.com.marejoias.checkout.services;

import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.controller.dto.CheckoutItemDTO;
import br.com.marejoias.checkout.controller.dto.CheckoutRequestDTO;
import br.com.marejoias.checkout.controller.dto.CheckoutResponseDTO;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.checkout.service.CheckoutService;
import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.customer.domain.entity.Customer;
import br.com.marejoias.customer.repository.AddressRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.payment.service.MercadoPagoPaymentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CheckoutServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ProductSizeRepository productSizeRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AddressRepository addressRepository;
    @Mock
    private MercadoPagoPaymentService paymentService;

    @InjectMocks
    private CheckoutService checkoutService;

    @Test
    @DisplayName("Deve processar o checkout com sucesso, calcular o total, baixar estoque e retornar DTO com link de pagamento")
    void shouldProcessCheckoutSuccessfullyWhenStockIsSufficient() {
        // 1. Preparação
        String userEmail = "cliente@teste.com";
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();
        String fakePaymentUrl = "https://sandbox.mercadopago.com.br/checkout/v1/redirect?pref_id=123";

        User mockUser = User.builder().id(UUID.randomUUID()).email(userEmail).build();
        Address mockAddress = Address.builder().id(addressId).street("Rua das Joias, 100")
                .customer(Customer.builder().id(mockUser.getId()).build()).build();

        Product mockProduct = Product.builder().name("Anel de Prata").priceCents(15000).build();
        ProductSize mockProductSize = ProductSize.builder().id(sizeId).product(mockProduct).sizeName("18").stockQuantity(10).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 2)) // 2 unidades x 15000 = 30000
        );

        // 2. Mocks
        when(userRepository.findByEmail(userEmail)).thenReturn(Optional.of(mockUser));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(mockAddress));
        when(productSizeRepository.findById(sizeId)).thenReturn(Optional.of(mockProductSize));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order o = invocation.getArgument(0);
            o.setId(UUID.randomUUID()); // Injeta um ID falso para simular o banco
            return o;
        });

        // Simula o Mercado Pago a devolver um link
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn(fakePaymentUrl);

        // 3. Ação
        // AGORA RETORNA CheckoutResponseDTO E NÃO MAIS A ENTIDADE Order
        CheckoutResponseDTO result = checkoutService.processCheckout(userEmail, requestDto);

        // 4. Verificações (Asserts)
        assertNotNull(result);
        assertNotNull(result.orderId());
        assertEquals(fakePaymentUrl, result.paymentUrl());

        // Verifica se o estoque foi deduzido em memória
        assertEquals(8, mockProductSize.getStockQuantity());
        verify(productSizeRepository, times(1)).saveAll(any());
        verify(orderItemRepository, times(1)).saveAll(any());
        verify(orderRepository, atLeastOnce()).save(any(Order.class));
        // Garante que o MercadoPagoPaymentService foi chamado
        verify(paymentService, times(1)).createPaymentPreference(any(Order.class), anyList());
    }

    @Test
    @DisplayName("Deve lançar exceção e impedir o checkout (sem chamar o Gateway) quando o estoque for insuficiente")
    void shouldThrowExceptionWhenStockIsInsufficient() {
        String userEmail = "cliente@teste.com";
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User mockUser = User.builder().id(UUID.randomUUID()).email(userEmail).build();
        Address mockAddress = Address.builder().id(addressId).street("Endereço Teste")
                .customer(Customer.builder().id(mockUser.getId()).build()).build();

        Product mockProduct = Product.builder().name("Brinco de Diamante").priceCents(50000).build();
        ProductSize mockProductSize = ProductSize.builder().id(sizeId).product(mockProduct).sizeName("Único").stockQuantity(1).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 2)) // Tentando comprar 2
        );

        when(userRepository.findByEmail(userEmail)).thenReturn(Optional.of(mockUser));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(mockAddress));
        when(productSizeRepository.findById(sizeId)).thenReturn(Optional.of(mockProductSize));

        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> {
            checkoutService.processCheckout(userEmail, requestDto);
        });

        assertTrue(exception.getMessage().contains("Estoque insuficiente"));

        // Verifica que o pedido NUNCA foi salvo e o Gateway NUNCA foi chamado
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).save(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve lançar exceção quando o tamanho do produto informado não existir no catálogo")
    void shouldThrowExceptionWhenProductSizeNotFound() {
        String userEmail = "cliente@teste.com";
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User mockUser = User.builder().id(UUID.randomUUID()).email(userEmail).build();
        Address mockAddress = Address.builder().id(addressId).street("Endereço Teste")
                .customer(Customer.builder().id(mockUser.getId()).build()).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1))
        );

        when(userRepository.findByEmail(userEmail)).thenReturn(Optional.of(mockUser));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(mockAddress));
        when(productSizeRepository.findById(sizeId)).thenReturn(Optional.empty());

        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            checkoutService.processCheckout(userEmail, requestDto);
        });

        assertTrue(exception.getMessage().contains("Tamanho de produto não encontrado"));
        verify(orderRepository, never()).save(any(Order.class));
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve lançar AccessDeniedException quando o endereço pertence a outro utilizador")
    void shouldThrowAccessDeniedWhenAddressBelongsToAnotherUser() {
        String userEmail = "cliente@teste.com";
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User mockUser = User.builder().id(UUID.randomUUID()).email(userEmail).build();
        Customer otherCustomer = Customer.builder().id(UUID.randomUUID()).build();
        Address mockAddress = Address.builder().id(addressId).street("Endereço Alheio")
                .customer(otherCustomer).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1))
        );

        when(userRepository.findByEmail(userEmail)).thenReturn(Optional.of(mockUser));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(mockAddress));

        assertThrows(AccessDeniedException.class, () -> checkoutService.processCheckout(userEmail, requestDto));

        // Nenhum efeito colateral deve ocorrer antes da validação de posse
        verify(productSizeRepository, never()).findById(any());
        verify(productSizeRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).saveAll(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }
}