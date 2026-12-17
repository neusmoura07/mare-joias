package br.com.marejoias.checkout.services;

import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.controller.dto.CheckoutItemDTO;
import br.com.marejoias.checkout.controller.dto.CheckoutRequestDTO;
import br.com.marejoias.checkout.controller.dto.CheckoutResponseDTO;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.checkout.service.CheckoutService;
import br.com.marejoias.coupon.service.CouponService;
import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.customer.repository.AddressRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.payment.service.MercadoPagoPaymentService;
import br.com.marejoias.shipping.service.ShippingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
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
    @Mock
    private ShippingService shippingService;

    @Mock
    private CouponService couponService;

    @InjectMocks
    private CheckoutService checkoutService;

    private static final String USER_EMAIL = "cliente@teste.com";

    private User userWithId(UUID id) {
        return User.builder().id(id).email(USER_EMAIL).build();
    }

    private Address addressOwnedBy(User user) {
        return Address.builder()
                .id(UUID.randomUUID())
                .street("Rua das Joias, 100")
                .zipCode("57000-000")
                .user(user)
                .build();
    }

    private void stubOrderIdOnSave() {
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order o = invocation.getArgument(0);
            o.setId(UUID.randomUUID());
            return o;
        });
    }

    @Test
    @DisplayName("Deve processar o checkout com sucesso, calcular o total, baixar estoque e retornar DTO com link de pagamento")
    void shouldProcessCheckoutSuccessfullyWhenStockIsSufficient() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();
        String fakePaymentUrl = "https://sandbox.mercadopago.com.br/checkout/v1/redirect?pref_id=123";

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Anel de Prata").priceCents(15000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("18").stockQuantity(10).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 2)) // 2 unidades x 15000 = 30000
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode())).thenReturn(700);
        when(shippingService.applyFreeShippingIfEligible(700, 30000)).thenReturn(700);
        stubOrderIdOnSave();
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn(fakePaymentUrl);

        CheckoutResponseDTO result = checkoutService.processCheckout(USER_EMAIL, requestDto);

        assertNotNull(result);
        assertNotNull(result.orderId());
        assertEquals(fakePaymentUrl, result.paymentUrl());

        // Verifica se o estoque foi deduzido em memória
        assertEquals(8, productSize.getStockQuantity());
        // A baixa usa o lock pessimista, nunca a leitura simples
        verify(productSizeRepository, times(1)).findByIdForUpdate(sizeId);
        verify(productSizeRepository, never()).findById(any());
        verify(productSizeRepository, times(1)).saveAll(any());
        verify(orderItemRepository, times(1)).saveAll(any());

        // O frete calculado no servidor é somado ao total do pedido
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(orderCaptor.capture());
        Order savedOrder = orderCaptor.getAllValues().get(0);
        assertEquals(700, savedOrder.getShippingFeeCents());
        assertEquals(30700, savedOrder.getTotalAmountCents());
        assertEquals("Rua das Joias, 100 — CEP 57000-000", savedOrder.getShippingAddress());

        verify(paymentService, times(1)).createPaymentPreference(any(Order.class), anyList());
    }

    @Test
    @DisplayName("Deve gravar o snapshot da cor da variação no OrderItem durante o checkout")
    void shouldSnapshotProductSizeColorInOrderItem() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Anel Dourado").priceCents(12000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("18").color("Dourado").stockQuantity(5).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1))
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode())).thenReturn(0);
        when(shippingService.applyFreeShippingIfEligible(0, 12000)).thenReturn(0);
        stubOrderIdOnSave();
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn("https://mp");

        checkoutService.processCheckout(USER_EMAIL, requestDto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OrderItem>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(orderItemRepository, times(1)).saveAll(itemsCaptor.capture());

        List<OrderItem> savedItems = itemsCaptor.getValue();
        assertEquals(1, savedItems.size());
        assertEquals("Dourado", savedItems.get(0).getColor());
        assertEquals("18", savedItems.get(0).getSize());
    }

    @Test
    @DisplayName("Deve impedir o checkout e não baixar estoque quando o CEP estiver fora da área de entrega")
    void shouldAbortCheckoutWhenZipCodeIsOutsideCoverage() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Anel de Prata").priceCents(15000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("18").stockQuantity(10).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1))
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode()))
                .thenThrow(new IllegalStateException(ShippingService.NOT_COVERED_MESSAGE));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> checkoutService.processCheckout(USER_EMAIL, requestDto));

        assertEquals(ShippingService.NOT_COVERED_MESSAGE, exception.getMessage());
        assertEquals(10, productSize.getStockQuantity());

        // A validação de cobertura acontece antes de qualquer efeito colateral
        verify(productSizeRepository, never()).findByIdForUpdate(any());
        verify(productSizeRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).saveAll(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve adquirir locks sempre em ordem crescente de sizeId para evitar deadlock")
    void shouldAcquireLocksInAscendingSizeIdOrder() {
        UUID addressId = UUID.randomUUID();
        UUID smallerSizeId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID largerSizeId = UUID.fromString("00000000-0000-0000-0000-000000000002");

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Colar").priceCents(1000).build();
        ProductSize smaller = ProductSize.builder()
                .id(smallerSizeId).product(product).sizeName("16").stockQuantity(10).build();
        ProductSize larger = ProductSize.builder()
                .id(largerSizeId).product(product).sizeName("18").stockQuantity(10).build();

        // Carrinho chega com a ordem inversa de propósito
        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(
                        new CheckoutItemDTO(largerSizeId, 1),
                        new CheckoutItemDTO(smallerSizeId, 1)
                )
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(smallerSizeId)).thenReturn(Optional.of(smaller));
        when(productSizeRepository.findByIdForUpdate(largerSizeId)).thenReturn(Optional.of(larger));
        stubOrderIdOnSave();
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn("https://mp");

        checkoutService.processCheckout(USER_EMAIL, requestDto);

        InOrder inOrder = inOrder(productSizeRepository);
        inOrder.verify(productSizeRepository).findByIdForUpdate(smallerSizeId);
        inOrder.verify(productSizeRepository).findByIdForUpdate(largerSizeId);
    }

    @Test
    @DisplayName("Deve reutilizar o mesmo lock e somar quantidades quando o sizeId aparece repetido no carrinho")
    void shouldReuseLockedSizeWhenSameSizeIdAppearsMoreThanOnce() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Anel de Ouro").priceCents(20000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("18").stockQuantity(10).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(
                        new CheckoutItemDTO(sizeId, 2),
                        new CheckoutItemDTO(sizeId, 3)
                )
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        stubOrderIdOnSave();
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn("https://mp");

        checkoutService.processCheckout(USER_EMAIL, requestDto);

        // 10 - 2 - 3 = 5, com apenas uma consulta com lock
        assertEquals(5, productSize.getStockQuantity());
        verify(productSizeRepository, times(1)).findByIdForUpdate(sizeId);
        verify(productSizeRepository, times(1)).saveAll(any());
        verify(orderItemRepository, times(1)).saveAll(any());
    }

    @Test
    @DisplayName("Deve lançar exceção quando o estoque combinado de linhas repetidas for insuficiente")
    void shouldThrowExceptionWhenRepeatedSizeExceedsStockCombined() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Brinco").priceCents(5000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("Único").stockQuantity(3).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(
                        new CheckoutItemDTO(sizeId, 2),
                        new CheckoutItemDTO(sizeId, 2) // total 4 > 3
                )
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> checkoutService.processCheckout(USER_EMAIL, requestDto));

        assertTrue(exception.getMessage().contains("Estoque insuficiente"));
        verify(productSizeRepository, times(1)).findByIdForUpdate(sizeId);
        verify(productSizeRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).saveAll(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve lançar exceção e impedir o checkout (sem chamar o Gateway) quando o estoque for insuficiente")
    void shouldThrowExceptionWhenStockIsInsufficient() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Brinco de Diamante").priceCents(50000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("Único").stockQuantity(1).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 2)) // Tentando comprar 2
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> checkoutService.processCheckout(USER_EMAIL, requestDto));

        assertTrue(exception.getMessage().contains("Estoque insuficiente"));

        // Verifica que o pedido NUNCA foi salvo e o Gateway NUNCA foi chamado
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).saveAll(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve lançar exceção quando o tamanho do produto informado não existir no catálogo")
    void shouldThrowExceptionWhenProductSizeNotFound() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1))
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.empty());

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> checkoutService.processCheckout(USER_EMAIL, requestDto));

        assertTrue(exception.getMessage().contains("Tamanho de produto não encontrado"));
        verify(orderRepository, never()).save(any(Order.class));
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve lançar AccessDeniedException quando o endereço pertence a outro utilizador")
    void shouldThrowAccessDeniedWhenAddressBelongsToAnotherUser() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        User otherUser = User.builder().id(UUID.randomUUID()).build();
        Address address = Address.builder()
                .id(addressId)
                .street("Endereço Alheio")
                .user(otherUser)
                .build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1))
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));

        assertThrows(AccessDeniedException.class,
                () -> checkoutService.processCheckout(USER_EMAIL, requestDto));

        // Nenhum efeito colateral deve ocorrer antes da validação de posse
        verify(productSizeRepository, never()).findByIdForUpdate(any());
        verify(productSizeRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).saveAll(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve aplicar cupom percentual com lock, calcular frete grátis sobre o subtotal descontado e salvar couponCode/discountCents")
    void shouldApplyPercentageCouponAndCalculateFreeShippingOnDiscountedSubtotal() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Anel de Prata").priceCents(15000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("18").stockQuantity(10).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 2)), // subtotal 30000
                "poupanca10"
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode())).thenReturn(700);
        when(couponService.consumeCoupon("poupanca10", 30000, user))
                .thenReturn(new CouponService.CouponApplication("POUPANCA10", 3000));
        when(shippingService.applyFreeShippingIfEligible(700, 27000)).thenReturn(700);
        stubOrderIdOnSave();
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn("https://mp");

        checkoutService.processCheckout(USER_EMAIL, requestDto);

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(orderCaptor.capture());
        Order savedOrder = orderCaptor.getAllValues().get(0);
        assertEquals("POUPANCA10", savedOrder.getCouponCode());
        assertEquals(3000, savedOrder.getDiscountCents());
        assertEquals(700, savedOrder.getShippingFeeCents());
        assertEquals(27700, savedOrder.getTotalAmountCents());

        verify(couponService, times(1)).consumeCoupon("poupanca10", 30000, user);
        verify(shippingService).applyFreeShippingIfEligible(700, 27000);
    }

    @Test
    @DisplayName("Deve aplicar cupom fixo e zerar o frete quando o subtotal após desconto atinge o frete grátis")
    void shouldApplyFixedCouponAndUseDiscountedSubtotalForFreeShipping() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Colar de Prata").priceCents(30000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("Único").stockQuantity(3).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1)),
                "FIXO5000"
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode())).thenReturn(700);
        when(couponService.consumeCoupon("FIXO5000", 30000, user))
                .thenReturn(new CouponService.CouponApplication("FIXO5000", 5000));
        when(shippingService.applyFreeShippingIfEligible(700, 25000)).thenReturn(0);
        stubOrderIdOnSave();
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn("https://mp");

        checkoutService.processCheckout(USER_EMAIL, requestDto);

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(orderCaptor.capture());
        Order savedOrder = orderCaptor.getAllValues().get(0);
        assertEquals("FIXO5000", savedOrder.getCouponCode());
        assertEquals(5000, savedOrder.getDiscountCents());
        assertEquals(0, savedOrder.getShippingFeeCents());
        assertEquals(25000, savedOrder.getTotalAmountCents());
        verify(shippingService).applyFreeShippingIfEligible(700, 25000);
    }

    @Test
    @DisplayName("Deve rejeitar cupom inválido sem baixar estoque nem salvar pedido")
    void shouldRejectInvalidCouponWithoutSideEffects() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Brincos").priceCents(10000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("Único").stockQuantity(5).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1)),
                "INVALIDO"
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode())).thenReturn(700);
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        when(couponService.consumeCoupon("INVALIDO", 10000, user))
                .thenThrow(new IllegalStateException(CouponService.INVALID_COUPON_MESSAGE));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> checkoutService.processCheckout(USER_EMAIL, requestDto));

        assertEquals(CouponService.INVALID_COUPON_MESSAGE, exception.getMessage());
        verify(productSizeRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).saveAll(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Deve lançar IllegalStateException quando o total do pedido após desconto for zero")
    void shouldRejectCheckoutWhenTotalAfterDiscountIsZero() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = addressOwnedBy(user);

        Product product = Product.builder().name("Pulseira").priceCents(10000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("Único").stockQuantity(5).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1)),
                "TUDOGRATIS"
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode())).thenReturn(0);
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        when(couponService.consumeCoupon("TUDOGRATIS", 10000, user))
                .thenReturn(new CouponService.CouponApplication("TUDOGRATIS", 10000));
        when(shippingService.applyFreeShippingIfEligible(0, 0)).thenReturn(0);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> checkoutService.processCheckout(USER_EMAIL, requestDto));

        assertEquals(CheckoutService.TOTAL_MUST_BE_POSITIVE_MESSAGE, exception.getMessage());
        verify(productSizeRepository, never()).saveAll(any());
        verify(orderRepository, never()).save(any(Order.class));
        verify(orderItemRepository, never()).saveAll(any());
        verify(paymentService, never()).createPaymentPreference(any(), any());
    }

    @Test
    @DisplayName("Não deve duplicar o CEP no shippingAddress quando ele já consta no texto do endereço")
    void shouldNotDuplicateZipCodeInShippingAddressWhenAlreadyPresent() {
        UUID addressId = UUID.randomUUID();
        UUID sizeId = UUID.randomUUID();

        User user = userWithId(UUID.randomUUID());
        Address address = Address.builder()
                .id(addressId)
                .street("Rua das Joias, 100 - CEP 57000-000")
                .zipCode("57000-000")
                .user(user)
                .build();

        Product product = Product.builder().name("Anel").priceCents(10000).build();
        ProductSize productSize = ProductSize.builder()
                .id(sizeId).product(product).sizeName("18").stockQuantity(2).build();

        CheckoutRequestDTO requestDto = new CheckoutRequestDTO(
                addressId,
                List.of(new CheckoutItemDTO(sizeId, 1))
        );

        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));
        when(shippingService.calculateRequiredFeeCents(address.getZipCode())).thenReturn(700);
        when(productSizeRepository.findByIdForUpdate(sizeId)).thenReturn(Optional.of(productSize));
        when(shippingService.applyFreeShippingIfEligible(700, 10000)).thenReturn(700);
        stubOrderIdOnSave();
        when(paymentService.createPaymentPreference(any(Order.class), anyList())).thenReturn("https://mp");

        checkoutService.processCheckout(USER_EMAIL, requestDto);

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository, atLeastOnce()).save(orderCaptor.capture());
        assertEquals("Rua das Joias, 100 - CEP 57000-000",
                orderCaptor.getAllValues().get(0).getShippingAddress());
    }
}
