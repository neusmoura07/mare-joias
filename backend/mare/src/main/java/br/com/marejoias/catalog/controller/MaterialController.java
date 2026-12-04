package br.com.marejoias.catalog.controller;

import br.com.marejoias.catalog.controller.dto.MaterialCreateDTO;
import br.com.marejoias.catalog.controller.dto.MaterialResponseDTO;
import br.com.marejoias.catalog.controller.dto.MaterialUpdateDTO;
import br.com.marejoias.catalog.service.MaterialService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/materials")
@RequiredArgsConstructor
public class MaterialController {

    private final MaterialService materialService;

    @GetMapping
    public ResponseEntity<List<MaterialResponseDTO>> listMaterials() {
        return ResponseEntity.ok(materialService.listActiveMaterials());
    }

    @GetMapping("/todos")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<MaterialResponseDTO>> listAllMaterials() {
        return ResponseEntity.ok(materialService.listAllMaterials());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<MaterialResponseDTO> createMaterial(@RequestBody @Valid MaterialCreateDTO dto) {
        MaterialResponseDTO material = MaterialResponseDTO.from(materialService.createMaterial(dto));
        return ResponseEntity.status(HttpStatus.CREATED).body(material);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> updateMaterial(@PathVariable UUID id, @RequestBody @Valid MaterialUpdateDTO dto) {
        materialService.updateMaterial(id, dto);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivateMaterial(@PathVariable UUID id) {
        materialService.deactivateMaterial(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> activateMaterial(@PathVariable UUID id) {
        materialService.activateMaterial(id);
        return ResponseEntity.noContent().build();
    }
}
