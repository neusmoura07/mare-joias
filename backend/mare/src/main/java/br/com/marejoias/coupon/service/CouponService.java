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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CouponService {

    public static final String INVALID_COUPON_MESSAGE = "Cupom inválido ou não encontrado.";
    public static final String INACTIVE_COUPON_MESSAGE = "Este cupom está inativo.";
    public static final String EXPIRED_COUPON_MESSAGE = "Este cupom está expirado.";
    public static final String MIN_ORDER_MESSAGE = "O valor mínimo do pedido não foi atingido para este cupom.";
    public static final String MAX_USES_MESSAGE = "O limite máximo de usos deste cupom foi atingido.";
    public static final String FIRST_PURCHASE_MESSAGE = "Este cupom é válido apenas para a primeira compra.";
    public static final String INVALID_SUBTOTAL_MESSAGE = "Valor do pedido inválido.";
    public static final String DUPLICATE_CODE_MESSAGE = "Já existe um cupom cadastrado com este código.";
    public static final String INVALID_PERCENTAGE_MESSAGE = "O desconto percentual deve estar entre 1% e 100%.";
    public static final String INVALID_FIXED_MESSAGE = "O valor do desconto fixo deve ser maior que zero.";
    public static final String COUPON_NOT_FOUND_MESSAGE = "Cupom não encontrado.";
    public static final String APPLIED_MESSAGE = "Cupom aplicado com sucesso.";

    private final CouponRepository couponRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public record CouponApplication(String code, int discountCents) {}

    @Transactional
    public CouponDTO createCoupon(CouponCreateDTO dto) {
        String normalizedCode = normalizeCode(dto.code());
        validateDiscountValue(dto.discountType(), dto.discountValue());

        if (couponRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new IllegalStateException(DUPLICATE_CODE_MESSAGE);
        }

        int minOrderCents = dto.minOrderCents() != null ? dto.minOrderCents() : 0;
        if (minOrderCents < 0) {
            throw new IllegalStateException("O valor mínimo do pedido não pode ser negativo.");
        }
        if (dto.maxUses() != null && dto.maxUses() <= 0) {
            throw new IllegalStateException("O limite de usos deve ser maior que zero.");
        }

        Coupon coupon = Coupon.builder()
                .code(normalizedCode)
                .discountType(dto.discountType())
                .discountValue(dto.discountValue())
                .firstPurchaseOnly(dto.firstPurchaseOnly() != null ? dto.firstPurchaseOnly() : false)
                .minOrderCents(minOrderCents)
                .maxUses(dto.maxUses())
                .currentUses(0)
                .expiresAt(dto.expiresAt())
                .isActive(dto.isActive() != null ? dto.isActive() : true)
                .build();

        return CouponDTO.from(couponRepository.save(coupon));
    }

    @Transactional(readOnly = true)
    public List<CouponDTO> listCoupons() {
        return couponRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(CouponDTO::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CouponDTO getCouponById(UUID id) {
        return CouponDTO.from(findCouponById(id));
    }

    @Transactional
    public CouponDTO updateCoupon(UUID id, CouponUpdateDTO dto) {
        Coupon coupon = findCouponById(id);
        String normalizedCode = normalizeCode(dto.code());
        validateDiscountValue(dto.discountType(), dto.discountValue());

        if (!normalizedCode.equals(coupon.getCode())
                && couponRepository.existsByCodeIgnoreCaseAndIdNot(normalizedCode, id)) {
            throw new IllegalStateException(DUPLICATE_CODE_MESSAGE);
        }

        int minOrderCents = dto.minOrderCents() != null
                ? dto.minOrderCents()
                : (coupon.getMinOrderCents() != null ? coupon.getMinOrderCents() : 0);
        if (minOrderCents < 0) {
            throw new IllegalStateException("O valor mínimo do pedido não pode ser negativo.");
        }
        if (dto.maxUses() != null && dto.maxUses() <= 0) {
            throw new IllegalStateException("O limite de usos deve ser maior que zero.");
        }

        coupon.setCode(normalizedCode);
        coupon.setDiscountType(dto.discountType());
        coupon.setDiscountValue(dto.discountValue());
        if (dto.firstPurchaseOnly() != null) {
            coupon.setFirstPurchaseOnly(dto.firstPurchaseOnly());
        }
        coupon.setMinOrderCents(minOrderCents);
        coupon.setMaxUses(dto.maxUses());
        coupon.setExpiresAt(dto.expiresAt());
        if (dto.isActive() != null) {
            coupon.setIsActive(dto.isActive());
        }

        return CouponDTO.from(couponRepository.save(coupon));
    }

    @Transactional
    public void deleteCoupon(UUID id) {
        Coupon coupon = findCouponById(id);
        couponRepository.delete(coupon);
    }

    @Transactional
    public void activateCoupon(UUID id) {
        Coupon coupon = findCouponById(id);
        coupon.setIsActive(true);
        couponRepository.save(coupon);
    }

    @Transactional
    public void deactivateCoupon(UUID id) {
        Coupon coupon = findCouponById(id);
        coupon.setIsActive(false);
        couponRepository.save(coupon);
    }

    @Transactional(readOnly = true)
    public CouponValidationResponseDTO validateCoupon(String code, int subtotalCents, String userEmail) {
        String normalizedCode = normalizeCode(code);
        Coupon coupon = couponRepository.findByCodeIgnoreCase(normalizedCode)
                .orElseThrow(() -> new IllegalStateException(INVALID_COUPON_MESSAGE));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));

        int discountCents = validateAndCalculateDiscount(coupon, subtotalCents, user.getId());
        int finalTotalCents = Math.max(0, subtotalCents - discountCents);

        return new CouponValidationResponseDTO(
                true,
                coupon.getCode(),
                discountCents,
                finalTotalCents,
                APPLIED_MESSAGE
        );
    }

    /**
     * Consome o cupom durante o checkout usando lock pessimista (PESSIMISTIC_WRITE)
     * para evitar que checkouts concorrentes ultrapassem max_uses.
     */
    @Transactional
    public CouponApplication consumeCoupon(String code, int subtotalCents, User user) {
        String normalizedCode = normalizeCode(code);
        Coupon coupon = couponRepository.findByCodeIgnoreCaseForUpdate(normalizedCode)
                .orElseThrow(() -> new IllegalStateException(INVALID_COUPON_MESSAGE));

        if (user == null || user.getId() == null) {
            throw new IllegalStateException("Cliente não encontrado.");
        }

        int discountCents = validateAndCalculateDiscount(coupon, subtotalCents, user.getId());

        int currentUses = coupon.getCurrentUses() != null ? coupon.getCurrentUses() : 0;
        coupon.setCurrentUses(currentUses + 1);
        couponRepository.save(coupon);

        return new CouponApplication(coupon.getCode(), discountCents);
    }

    public String normalizeCode(String code) {
        if (code == null) {
            throw new IllegalStateException(INVALID_COUPON_MESSAGE);
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (normalized.isBlank()) {
            throw new IllegalStateException(INVALID_COUPON_MESSAGE);
        }
        return normalized;
    }

    private int validateAndCalculateDiscount(Coupon coupon, int subtotalCents, UUID userId) {
        if (subtotalCents < 0) {
            throw new IllegalStateException(INVALID_SUBTOTAL_MESSAGE);
        }
        if (!Boolean.TRUE.equals(coupon.getIsActive())) {
            throw new IllegalStateException(INACTIVE_COUPON_MESSAGE);
        }
        if (coupon.getExpiresAt() != null && !coupon.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new IllegalStateException(EXPIRED_COUPON_MESSAGE);
        }
        if (coupon.getMinOrderCents() != null && subtotalCents < coupon.getMinOrderCents()) {
            throw new IllegalStateException(MIN_ORDER_MESSAGE);
        }
        int currentUses = coupon.getCurrentUses() != null ? coupon.getCurrentUses() : 0;
        if (coupon.getMaxUses() != null && currentUses >= coupon.getMaxUses()) {
            throw new IllegalStateException(MAX_USES_MESSAGE);
        }
        if (Boolean.TRUE.equals(coupon.getFirstPurchaseOnly())
                && orderRepository.existsByUserIdAndStatusNot(userId, OrderStatus.CANCELLED)) {
            throw new IllegalStateException(FIRST_PURCHASE_MESSAGE);
        }

        return calculateDiscountCents(coupon, subtotalCents);
    }

    private int calculateDiscountCents(Coupon coupon, int subtotalCents) {
        if (coupon.getDiscountType() == null || coupon.getDiscountValue() == null) {
            throw new IllegalStateException(INVALID_COUPON_MESSAGE);
        }
        if (coupon.getDiscountType() == DiscountType.PERCENTAGE) {
            BigDecimal percentage = BigDecimal.valueOf(coupon.getDiscountValue());
            BigDecimal discount = BigDecimal.valueOf(subtotalCents)
                    .multiply(percentage)
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
            return Math.min(subtotalCents, discount.intValue());
        }

        // FIXED: o valor já está em centavos e nunca pode ultrapassar o subtotal
        BigDecimal fixed = BigDecimal.valueOf(coupon.getDiscountValue());
        BigDecimal capped = fixed.min(BigDecimal.valueOf(subtotalCents));
        return Math.max(0, capped.intValue());
    }

    private void validateDiscountValue(DiscountType discountType, Integer discountValue) {
        if (discountType == null || discountValue == null) {
            throw new IllegalStateException("Tipo e valor do desconto são obrigatórios.");
        }
        if (discountType == DiscountType.PERCENTAGE) {
            if (discountValue < 1 || discountValue > 100) {
                throw new IllegalStateException(INVALID_PERCENTAGE_MESSAGE);
            }
        } else if (discountType == DiscountType.FIXED) {
            if (discountValue <= 0) {
                throw new IllegalStateException(INVALID_FIXED_MESSAGE);
            }
        }
    }

    private Coupon findCouponById(UUID id) {
        return couponRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException(COUPON_NOT_FOUND_MESSAGE));
    }
}
