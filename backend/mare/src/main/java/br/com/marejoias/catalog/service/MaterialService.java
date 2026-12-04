package br.com.marejoias.catalog.service;

import br.com.marejoias.catalog.controller.dto.MaterialCreateDTO;
import br.com.marejoias.catalog.controller.dto.MaterialResponseDTO;
import br.com.marejoias.catalog.controller.dto.MaterialUpdateDTO;
import br.com.marejoias.catalog.domain.entity.Material;
import br.com.marejoias.catalog.exception.DuplicateMaterialNameException;
import br.com.marejoias.catalog.exception.DuplicateSlugException;
import br.com.marejoias.catalog.repository.MaterialRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MaterialService {

    private final MaterialRepository materialRepository;

    @Transactional
    public Material createMaterial(MaterialCreateDTO dto) {
        if (materialRepository.existsBySlug(dto.slug())) {
            throw new DuplicateSlugException();
        }
        if (materialRepository.existsByName(dto.name())) {
            throw new DuplicateMaterialNameException();
        }

        Material material = Material.builder()
                .name(dto.name())
                .slug(dto.slug())
                .build();

        return materialRepository.save(material);
    }

    @Transactional
    public void updateMaterial(UUID materialId, MaterialUpdateDTO dto) {
        Material material = findMaterialById(materialId);

        if (materialRepository.existsBySlugAndIdNot(dto.slug(), materialId)) {
            throw new DuplicateSlugException();
        }
        if (materialRepository.existsByNameAndIdNot(dto.name(), materialId)) {
            throw new DuplicateMaterialNameException();
        }

        material.setName(dto.name());
        material.setSlug(dto.slug());

        materialRepository.save(material);
    }

    @Transactional(readOnly = true)
    public List<MaterialResponseDTO> listActiveMaterials() {
        return materialRepository.findByIsActiveTrueOrderByNameAsc().stream()
                .map(MaterialResponseDTO::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MaterialResponseDTO> listAllMaterials() {
        return materialRepository.findAllByOrderByNameAsc().stream()
                .map(MaterialResponseDTO::from)
                .toList();
    }

    @Transactional
    public void deactivateMaterial(UUID materialId) {
        Material material = findMaterialById(materialId);
        material.setIsActive(false);
        materialRepository.save(material);
    }

    @Transactional
    public void activateMaterial(UUID materialId) {
        Material material = findMaterialById(materialId);
        material.setIsActive(true);
        materialRepository.save(material);
    }

    private Material findMaterialById(UUID materialId) {
        return materialRepository.findById(materialId)
                .orElseThrow(() -> new EntityNotFoundException("Material não encontrado"));
    }
}
