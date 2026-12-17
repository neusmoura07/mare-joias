package br.com.marejoias.coupon.controller;

import br.com.marejoias.coupon.controller.dto.CouponCreateDTO;
import br.com.marejoias.coupon.controller.dto.CouponDTO;
import br.com.marejoias.coupon.controller.dto.CouponUpdateDTO;
import br.com.marejoias.coupon.controller.dto.CouponValidationResponseDTO;
import br.com.marejoias.coupon.service.CouponService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    @GetMapping("/coupons/validate")
    public ResponseEntity<CouponValidationResponseDTO> validateCoupon(
            @RequestParam("code") String code,
            @RequestParam("subtotalCents") Integer subtotalCents,
            Principal principal) {
        return ResponseEntity.ok(couponService.validateCoupon(code, subtotalCents, principal.getName()));
    }

    @GetMapping("/admin/coupons")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<CouponDTO>> listCoupons() {
        return ResponseEntity.ok(couponService.listCoupons());
    }

    @GetMapping("/admin/coupons/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CouponDTO> getCoupon(@PathVariable UUID id) {
        return ResponseEntity.ok(couponService.getCouponById(id));
    }

    @PostMapping("/admin/coupons")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CouponDTO> createCoupon(@RequestBody @Valid CouponCreateDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(couponService.createCoupon(dto));
    }

    @PutMapping("/admin/coupons/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CouponDTO> updateCoupon(@PathVariable UUID id,
                                                  @RequestBody @Valid CouponUpdateDTO dto) {
        return ResponseEntity.ok(couponService.updateCoupon(id, dto));
    }

    @DeleteMapping("/admin/coupons/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteCoupon(@PathVariable UUID id) {
        couponService.deleteCoupon(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/admin/coupons/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> activateCoupon(@PathVariable UUID id) {
        couponService.activateCoupon(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/admin/coupons/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivateCoupon(@PathVariable UUID id) {
        couponService.deactivateCoupon(id);
        return ResponseEntity.noContent().build();
    }
}
