package br.com.marejoias.catalog.services;

import br.com.marejoias.catalog.controller.dto.MaterialCreateDTO;
import br.com.marejoias.catalog.controller.dto.MaterialResponseDTO;
import br.com.marejoias.catalog.controller.dto.MaterialUpdateDTO;
import br.com.marejoias.catalog.domain.entity.Material;
import br.com.marejoias.catalog.exception.DuplicateMaterialNameException;
import br.com.marejoias.catalog.exception.DuplicateSlugException;
import br.com.marejoias.catalog.repository.MaterialRepository;
import br.com.marejoias.catalog.service.MaterialService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MaterialServiceTest {

    @Mock
    private MaterialRepository materialRepository;

    @InjectMocks
    private MaterialService materialService;

    @Test
    @DisplayName("Deve criar um material ativo quando nome e slug são únicos")
    void shouldCreateMaterialWhenSlugAndNameAreUnique() {
        MaterialCreateDTO dto = new MaterialCreateDTO("Prata 925", "prata-925");

        when(materialRepository.existsBySlug("prata-925")).thenReturn(false);
        when(materialRepository.existsByName("Prata 925")).thenReturn(false);
        when(materialRepository.save(any(Material.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Material result = materialService.createMaterial(dto);

        assertEquals("Prata 925", result.getName());
        assertEquals("prata-925", result.getSlug());
        assertTrue(result.getIsActive());
        verify(materialRepository, times(1)).save(any(Material.class));
    }

    @Test
    @DisplayName("Deve lançar DuplicateSlugException ao criar material com slug duplicado")
    void shouldThrowWhenCreatingMaterialWithDuplicateSlug() {
        MaterialCreateDTO dto = new MaterialCreateDTO("Prata 925", "prata-925");

        when(materialRepository.existsBySlug("prata-925")).thenReturn(true);

        assertThrows(DuplicateSlugException.class, () -> materialService.createMaterial(dto));
        verify(materialRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar DuplicateMaterialNameException ao criar material com nome duplicado")
    void shouldThrowWhenCreatingMaterialWithDuplicateName() {
        MaterialCreateDTO dto = new MaterialCreateDTO("Prata 925", "prata-925-novo");

        when(materialRepository.existsBySlug("prata-925-novo")).thenReturn(false);
        when(materialRepository.existsByName("Prata 925")).thenReturn(true);

        assertThrows(DuplicateMaterialNameException.class, () -> materialService.createMaterial(dto));
        verify(materialRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve atualizar os dados de um material existente")
    void shouldUpdateExistingMaterial() {
        UUID materialId = UUID.randomUUID();
        Material material = Material.builder().id(materialId).name("Antigo").slug("antigo").build();
        MaterialUpdateDTO dto = new MaterialUpdateDTO("Ouro 18k", "ouro-18k");

        when(materialRepository.findById(materialId)).thenReturn(Optional.of(material));
        when(materialRepository.existsBySlugAndIdNot("ouro-18k", materialId)).thenReturn(false);
        when(materialRepository.existsByNameAndIdNot("Ouro 18k", materialId)).thenReturn(false);

        materialService.updateMaterial(materialId, dto);

        assertEquals("Ouro 18k", material.getName());
        assertEquals("ouro-18k", material.getSlug());
        verify(materialRepository, times(1)).save(material);
    }

    @Test
    @DisplayName("Deve lançar DuplicateSlugException ao atualizar material com slug de outro registro")
    void shouldThrowWhenUpdatingMaterialWithDuplicateSlug() {
        UUID materialId = UUID.randomUUID();
        Material material = Material.builder().id(materialId).name("Antigo").slug("antigo").build();
        MaterialUpdateDTO dto = new MaterialUpdateDTO("Ouro 18k", "ouro-18k");

        when(materialRepository.findById(materialId)).thenReturn(Optional.of(material));
        when(materialRepository.existsBySlugAndIdNot("ouro-18k", materialId)).thenReturn(true);

        assertThrows(DuplicateSlugException.class, () -> materialService.updateMaterial(materialId, dto));
        verify(materialRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar DuplicateMaterialNameException ao atualizar material com nome de outro registro")
    void shouldThrowWhenUpdatingMaterialWithDuplicateName() {
        UUID materialId = UUID.randomUUID();
        Material material = Material.builder().id(materialId).name("Antigo").slug("antigo").build();
        MaterialUpdateDTO dto = new MaterialUpdateDTO("Ouro 18k", "ouro-18k");

        when(materialRepository.findById(materialId)).thenReturn(Optional.of(material));
        when(materialRepository.existsBySlugAndIdNot("ouro-18k", materialId)).thenReturn(false);
        when(materialRepository.existsByNameAndIdNot("Ouro 18k", materialId)).thenReturn(true);

        assertThrows(DuplicateMaterialNameException.class, () -> materialService.updateMaterial(materialId, dto));
        verify(materialRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao atualizar material inexistente")
    void shouldThrowWhenUpdatingNonExistentMaterial() {
        UUID materialId = UUID.randomUUID();
        MaterialUpdateDTO dto = new MaterialUpdateDTO("Ouro 18k", "ouro-18k");

        when(materialRepository.findById(materialId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> materialService.updateMaterial(materialId, dto));
        verify(materialRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve listar apenas materiais ativos ordenados por nome")
    void shouldListOnlyActiveMaterials() {
        Material aco = Material.builder().id(UUID.randomUUID()).name("Aço Inox").slug("aco-inox").isActive(true).build();
        Material prata = Material.builder().id(UUID.randomUUID()).name("Prata 925").slug("prata-925").isActive(true).build();

        when(materialRepository.findByIsActiveTrueOrderByNameAsc()).thenReturn(List.of(aco, prata));

        List<MaterialResponseDTO> result = materialService.listActiveMaterials();

        assertEquals(2, result.size());
        assertEquals("Aço Inox", result.get(0).name());
        assertEquals("aco-inox", result.get(0).slug());
        assertTrue(result.get(0).isActive());
        assertEquals("Prata 925", result.get(1).name());
        verify(materialRepository, times(1)).findByIsActiveTrueOrderByNameAsc();
    }

    @Test
    @DisplayName("Deve listar todos os materiais (ativos e inativos) para o admin")
    void shouldListAllMaterialsForAdmin() {
        Material ativo = Material.builder().id(UUID.randomUUID()).name("Aço Inox").slug("aco-inox").isActive(true).build();
        Material inativo = Material.builder().id(UUID.randomUUID()).name("Prata 925").slug("prata-925").isActive(false).build();

        when(materialRepository.findAllByOrderByNameAsc()).thenReturn(List.of(ativo, inativo));

        List<MaterialResponseDTO> result = materialService.listAllMaterials();

        assertEquals(2, result.size());
        assertTrue(result.get(0).isActive());
        assertFalse(result.get(1).isActive());
        verify(materialRepository, times(1)).findAllByOrderByNameAsc();
    }

    @Test
    @DisplayName("Deve desativar um material")
    void shouldDeactivateMaterial() {
        UUID materialId = UUID.randomUUID();
        Material material = Material.builder().id(materialId).name("Prata 925").slug("prata-925").isActive(true).build();

        when(materialRepository.findById(materialId)).thenReturn(Optional.of(material));

        materialService.deactivateMaterial(materialId);

        assertFalse(material.getIsActive());
        verify(materialRepository, times(1)).save(material);
    }

    @Test
    @DisplayName("Deve ativar um material previamente inativo")
    void shouldActivateMaterial() {
        UUID materialId = UUID.randomUUID();
        Material material = Material.builder().id(materialId).name("Prata 925").slug("prata-925").isActive(false).build();

        when(materialRepository.findById(materialId)).thenReturn(Optional.of(material));

        materialService.activateMaterial(materialId);

        assertTrue(material.getIsActive());
        verify(materialRepository, times(1)).save(material);
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao desativar material inexistente")
    void shouldThrowWhenDeactivatingNonExistentMaterial() {
        UUID materialId = UUID.randomUUID();
        when(materialRepository.findById(materialId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> materialService.deactivateMaterial(materialId));
        verify(materialRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao ativar material inexistente")
    void shouldThrowWhenActivatingNonExistentMaterial() {
        UUID materialId = UUID.randomUUID();
        when(materialRepository.findById(materialId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> materialService.activateMaterial(materialId));
        verify(materialRepository, never()).save(any());
    }
}
