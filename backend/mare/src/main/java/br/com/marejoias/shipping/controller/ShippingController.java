package br.com.marejoias.shipping.controller;

import br.com.marejoias.shipping.controller.dto.ShippingCityCreateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityUpdateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingConfigDTO;
import br.com.marejoias.shipping.controller.dto.ShippingConfigUpdateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingQuoteDTO;
import br.com.marejoias.shipping.service.ShippingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ShippingController {

    private final ShippingService shippingService;

    @GetMapping("/shipping/quote")
    public ResponseEntity<ShippingQuoteDTO> quote(@RequestParam("zipCode") String zipCode) {
        return ResponseEntity.ok(shippingService.quoteByZipCode(zipCode));
    }

    @GetMapping("/shipping/config")
    public ResponseEntity<ShippingConfigDTO> getConfig() {
        return ResponseEntity.ok(shippingService.getConfig());
    }

    @PutMapping("/admin/shipping/config")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ShippingConfigDTO> updateConfig(@RequestBody @Valid ShippingConfigUpdateDTO dto) {
        return ResponseEntity.ok(shippingService.updateConfig(dto));
    }

    @GetMapping("/admin/shipping/cities")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ShippingCityDTO>> listCities() {
        return ResponseEntity.ok(shippingService.listAll());
    }

    @PostMapping("/admin/shipping/cities")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ShippingCityDTO> createCity(@RequestBody @Valid ShippingCityCreateDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(shippingService.create(dto));
    }

    @PutMapping("/admin/shipping/cities/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ShippingCityDTO> updateCity(
            @PathVariable UUID id,
            @RequestBody @Valid ShippingCityUpdateDTO dto) {
        return ResponseEntity.ok(shippingService.update(id, dto));
    }

    @PatchMapping("/admin/shipping/cities/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> activateCity(@PathVariable UUID id) {
        shippingService.activate(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/admin/shipping/cities/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivateCity(@PathVariable UUID id) {
        shippingService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
