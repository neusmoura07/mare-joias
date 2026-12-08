package br.com.marejoias.catalog.controller;

import br.com.marejoias.catalog.controller.dto.HeroConfigDTO;
import br.com.marejoias.catalog.controller.dto.HeroConfigUpdateDTO;
import br.com.marejoias.catalog.service.HeroConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class HeroConfigController {

    private final HeroConfigService heroConfigService;

    @GetMapping("/storefront/hero")
    public ResponseEntity<HeroConfigDTO> getHeroConfig() {
        return ResponseEntity.ok(heroConfigService.getHeroConfig());
    }

    @PutMapping("/admin/storefront/hero")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<HeroConfigDTO> updateHeroConfig(@RequestBody @Valid HeroConfigUpdateDTO dto) {
        return ResponseEntity.ok(heroConfigService.updateHeroConfig(dto));
    }

    @PostMapping(value = "/admin/storefront/hero/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<HeroConfigDTO> uploadHeroImage(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(heroConfigService.uploadHeroImage(file));
    }
}
