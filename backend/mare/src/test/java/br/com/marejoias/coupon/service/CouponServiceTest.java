package br.com.marejoias.coupon.service;

import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.coupon.controller.dto.CouponCreateDTO;
import br.com.marejoias.coupon.controller.dto.CouponDTO;
import br.com.marejoias.coupon.controller.dto.CouponUpdateDTO;
import br.com.marejoias.coupon.controller.dto.CouponValidationResponseDTO;
import br.com.marejoias.coupon.domain.entity.Coupon;
import br.com.marejoias.coupon.domain.entity.DiscountType;
import br.com.marejoias.coupon.repository.CouponRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    @Mock
    private CouponRepository couponRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CouponService couponService;

    private static final String USER_EMAIL = "cliente@teste.com";

    private User user() {
        return User.builder().id(UUID.randomUUID()).email(USER_EMAIL).build();
    }

    private Coupon coupon(DiscountType type, int value) {
        return Coupon.builder()
                .id(UUID.randomUUID())
                .code("TESTE10")
                .discountType(type)
                .discountValue(value)
                .firstPurchaseOnly(false)
                .minOrderCents(0)
                .maxUses(null)
                .currentUses(0)
                .isActive(true)
                .build();
    }

    private void stubSave() {
        when(couponRepository.save(any(Coupon.class))).thenAnswer(invocation -> {
            Coupon c = invocation.getArgument(0);
            if (c.getId() == null) {
                c.setId(UUID.randomUUID());
            }
            return c;
        });
    }

    @Test
    @DisplayName("Deve criar cupom normalizando o código para maiúsculas e aplicar defaults")
    void shouldCreateCouponWithUppercaseCodeAndDefaults() {
        when(couponRepository.existsByCodeIgnoreCase("BEMVINDO10")).thenReturn(false);
        stubSave();

        CouponCreateDTO dto = new CouponCreateDTO(
                "  bemvindo10 ", DiscountType.PERCENTAGE, 10, null, null, null, null, null);

        CouponDTO result = couponService.createCoupon(dto);

        assertEquals("BEMVINDO10", result.code());
        assertEquals(DiscountType.PERCENTAGE, result.discountType());
        assertEquals(10, result.discountValue());
        assertEquals(false, result.firstPurchaseOnly());
        assertEquals(0, result.minOrderCents());
        assertEquals(0, result.currentUses());
        assertEquals(true, result.isActive());
        assertNotNull(result.id());
    }

    @Test
    @DisplayName("Deve rejeitar cadastro de cupom com código duplicado ignorando maiúsculas/minúsculas")
    void shouldRejectDuplicateCouponCode() {
        when(couponRepository.existsByCodeIgnoreCase("DUPLICADO")).thenReturn(true);

        CouponCreateDTO dto = new CouponCreateDTO(
                "duplicado", DiscountType.FIXED, 1000, false, 0, null, null, true);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> couponService.createCoupon(dto));
        assertEquals(CouponService.DUPLICATE_CODE_MESSAGE, ex.getMessage());
        verify(couponRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve validar percentual entre 1 e 100 e valor fixo maior que zero")
    void shouldValidateDiscountTypeBounds() {
        CouponCreateDTO tooHigh = new CouponCreateDTO(
                "X", DiscountType.PERCENTAGE, 101, false, 0, null, null, true);
        IllegalStateException ex1 = assertThrows(IllegalStateException.class,
                () -> couponService.createCoupon(tooHigh));
        assertEquals(CouponService.INVALID_PERCENTAGE_MESSAGE, ex1.getMessage());

        CouponCreateDTO zeroFixed = new CouponCreateDTO(
                "Y", DiscountType.FIXED, 0, false, 0, null, null, true);
        assertThrows(IllegalStateException.class, () -> couponService.createCoupon(zeroFixed));
    }

    @Test
    @DisplayName("Deve calcular percentual com BigDecimal e arredondamento HALF_UP em centavos")
    void shouldCalculatePercentageDiscountWithBigDecimalHalfUp() {
        Coupon coupon = coupon(DiscountType.PERCENTAGE, 15);
        coupon.setCode("P15");
        User user = user();

        when(couponRepository.findByCodeIgnoreCase("P15")).thenReturn(Optional.of(coupon));
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));

        // 9999 * 15% = 1499.85 -> 1500
        CouponValidationResponseDTO result = couponService.validateCoupon("p15", 9999, USER_EMAIL);

        assertTrue(result.valid());
        assertEquals("P15", result.code());
        assertEquals(1500, result.discountCents());
        assertEquals(8499, result.finalTotalCents());
        verify(couponRepository, never()).findByCodeIgnoreCaseForUpdate(any());
    }

    @Test
    @DisplayName("Deve limitar desconto fixo ao subtotal do pedido")
    void shouldCapFixedDiscountAtSubtotal() {
        Coupon coupon = coupon(DiscountType.FIXED, 5000);
        User user = user();

        when(couponRepository.findByCodeIgnoreCase("TESTE10")).thenReturn(Optional.of(coupon));
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));

        CouponValidationResponseDTO result = couponService.validateCoupon("teste10", 3000, USER_EMAIL);

        assertEquals(3000, result.discountCents());
        assertEquals(0, result.finalTotalCents());
    }

    @Test
    @DisplayName("Deve rejeitar cupom inativo, expirado, abaixo do mínimo e sem usos disponíveis")
    void shouldRejectCouponByActiveExpiryMinOrderAndMaxUses() {
        User user = user();
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));

        Coupon inactive = coupon(DiscountType.FIXED, 1000);
        inactive.setIsActive(false);
        when(couponRepository.findByCodeIgnoreCase("INATIVO")).thenReturn(Optional.of(inactive));
        IllegalStateException ex1 = assertThrows(IllegalStateException.class,
                () -> couponService.validateCoupon("inativo", 5000, USER_EMAIL));
        assertEquals(CouponService.INACTIVE_COUPON_MESSAGE, ex1.getMessage());

        Coupon expired = coupon(DiscountType.FIXED, 1000);
        expired.setExpiresAt(LocalDateTime.now().minusDays(1));
        when(couponRepository.findByCodeIgnoreCase("EXPIRADO")).thenReturn(Optional.of(expired));
        IllegalStateException ex2 = assertThrows(IllegalStateException.class,
                () -> couponService.validateCoupon("expirado", 5000, USER_EMAIL));
        assertEquals(CouponService.EXPIRED_COUPON_MESSAGE, ex2.getMessage());

        Coupon minOrder = coupon(DiscountType.FIXED, 1000);
        minOrder.setMinOrderCents(10000);
        when(couponRepository.findByCodeIgnoreCase("MINIMO")).thenReturn(Optional.of(minOrder));
        IllegalStateException ex3 = assertThrows(IllegalStateException.class,
                () -> couponService.validateCoupon("minimo", 5000, USER_EMAIL));
        assertEquals(CouponService.MIN_ORDER_MESSAGE, ex3.getMessage());

        Coupon maxUses = coupon(DiscountType.FIXED, 1000);
        maxUses.setMaxUses(2);
        maxUses.setCurrentUses(2);
        when(couponRepository.findByCodeIgnoreCase("LIMITE")).thenReturn(Optional.of(maxUses));
        IllegalStateException ex4 = assertThrows(IllegalStateException.class,
                () -> couponService.validateCoupon("limite", 5000, USER_EMAIL));
        assertEquals(CouponService.MAX_USES_MESSAGE, ex4.getMessage());

        when(couponRepository.findByCodeIgnoreCase("NAOEXISTE")).thenReturn(Optional.empty());
        IllegalStateException ex5 = assertThrows(IllegalStateException.class,
                () -> couponService.validateCoupon("naoexiste", 5000, USER_EMAIL));
        assertEquals(CouponService.INVALID_COUPON_MESSAGE, ex5.getMessage());
    }

    @Test
    @DisplayName("Deve validar cupom de primeira compra apenas quando não existe pedido não cancelado")
    void shouldValidateFirstPurchaseOnlyUsingOrderRepository() {
        Coupon coupon = coupon(DiscountType.PERCENTAGE, 10);
        coupon.setFirstPurchaseOnly(true);
        User user = user();

        when(couponRepository.findByCodeIgnoreCase("TESTE10")).thenReturn(Optional.of(coupon));
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        when(orderRepository.existsByUserIdAndStatusNot(user.getId(), OrderStatus.CANCELLED)).thenReturn(false);

        CouponValidationResponseDTO ok = couponService.validateCoupon("teste10", 10000, USER_EMAIL);
        assertEquals(1000, ok.discountCents());

        when(orderRepository.existsByUserIdAndStatusNot(user.getId(), OrderStatus.CANCELLED)).thenReturn(true);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> couponService.validateCoupon("teste10", 10000, USER_EMAIL));
        assertEquals(CouponService.FIRST_PURCHASE_MESSAGE, ex.getMessage());
    }

    @Test
    @DisplayName("Deve consumir cupom no checkout com lock pessimista e incrementar currentUses")
    void shouldConsumeCouponWithPessimisticLockAndIncrementUses() {
        Coupon coupon = coupon(DiscountType.PERCENTAGE, 10);
        coupon.setMaxUses(5);
        coupon.setCurrentUses(2);
        User user = user();

        when(couponRepository.findByCodeIgnoreCaseForUpdate("TESTE10")).thenReturn(Optional.of(coupon));
        when(couponRepository.save(any(Coupon.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CouponService.CouponApplication app =
                couponService.consumeCoupon(" teste10 ", 10000, user);

        assertEquals("TESTE10", app.code());
        assertEquals(1000, app.discountCents());
        assertEquals(3, coupon.getCurrentUses());
        verify(couponRepository).findByCodeIgnoreCaseForUpdate("TESTE10");
        verify(couponRepository, never()).findByCodeIgnoreCase(any());
        verify(couponRepository).save(coupon);
    }

    @Test
    @DisplayName("Deve impedir consumo quando maxUses já foi atingido sem incrementar usos")
    void shouldRejectConsumptionWhenMaxUsesReached() {
        Coupon coupon = coupon(DiscountType.FIXED, 1000);
        coupon.setMaxUses(1);
        coupon.setCurrentUses(1);
        User user = user();

        when(couponRepository.findByCodeIgnoreCaseForUpdate("TESTE10")).thenReturn(Optional.of(coupon));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> couponService.consumeCoupon("teste10", 10000, user));

        assertEquals(CouponService.MAX_USES_MESSAGE, ex.getMessage());
        assertEquals(1, coupon.getCurrentUses());
        verify(couponRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve listar, atualizar, ativar/desativar e excluir cupons retornando DTO")
    void shouldManageCouponsCrud() {
        UUID id = UUID.randomUUID();
        Coupon coupon = coupon(DiscountType.FIXED, 1000);
        coupon.setId(id);
        when(couponRepository.findById(id)).thenReturn(Optional.of(coupon));
        when(couponRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(coupon));
        stubSave();

        List<CouponDTO> list = couponService.listCoupons();
        assertEquals(1, list.size());
        assertEquals("TESTE10", list.get(0).code());

        CouponUpdateDTO update = new CouponUpdateDTO(
                "novo20", DiscountType.PERCENTAGE, 20, true, 5000, 10, null, false);
        when(couponRepository.existsByCodeIgnoreCaseAndIdNot("NOVO20", id)).thenReturn(false);

        CouponDTO updated = couponService.updateCoupon(id, update);
        assertEquals("NOVO20", updated.code());
        assertEquals(DiscountType.PERCENTAGE, updated.discountType());
        assertEquals(20, updated.discountValue());
        assertEquals(true, updated.firstPurchaseOnly());
        assertEquals(5000, updated.minOrderCents());
        assertEquals(10, updated.maxUses());
        assertEquals(false, updated.isActive());

        couponService.activateCoupon(id);
        assertTrue(coupon.getIsActive());
        couponService.deactivateCoupon(id);
        assertFalse(coupon.getIsActive());

        couponService.deleteCoupon(id);
        verify(couponRepository).delete(coupon);
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao buscar cupom inexistente")
    void shouldThrowWhenCouponNotFound() {
        UUID id = UUID.randomUUID();
        when(couponRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> couponService.getCouponById(id));
    }
}
