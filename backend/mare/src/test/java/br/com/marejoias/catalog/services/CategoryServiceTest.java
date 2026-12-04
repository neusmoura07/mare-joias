package br.com.marejoias.catalog.services;

import br.com.marejoias.catalog.controller.dto.CategoryCreateDTO;
import br.com.marejoias.catalog.controller.dto.CategoryResponseDTO;
import br.com.marejoias.catalog.controller.dto.CategoryUpdateDTO;
import br.com.marejoias.catalog.domain.entity.Category;
import br.com.marejoias.catalog.exception.DuplicateSlugException;
import br.com.marejoias.catalog.repository.CategoryRepository;
import br.com.marejoias.catalog.service.CategoryService;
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
class CategoryServiceTest {

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private CategoryService categoryService;

    @Test
    @DisplayName("Deve criar uma categoria ativa quando o slug é único")
    void shouldCreateCategoryWhenSlugIsUnique() {
        CategoryCreateDTO dto = new CategoryCreateDTO("Anéis", "aneis");

        when(categoryRepository.existsBySlug("aneis")).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Category result = categoryService.createCategory(dto);

        assertEquals("Anéis", result.getName());
        assertEquals("aneis", result.getSlug());
        assertTrue(result.getIsActive());
    }

    @Test
    @DisplayName("Deve lançar exceção ao criar categoria com slug duplicado")
    void shouldThrowWhenCreatingCategoryWithDuplicateSlug() {
        CategoryCreateDTO dto = new CategoryCreateDTO("Anéis", "aneis");

        when(categoryRepository.existsBySlug("aneis")).thenReturn(true);

        assertThrows(DuplicateSlugException.class, () -> categoryService.createCategory(dto));
        verify(categoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve atualizar os dados de uma categoria existente")
    void shouldUpdateExistingCategory() {
        UUID categoryId = UUID.randomUUID();
        Category categoria = Category.builder().id(categoryId).name("Antigo").slug("antigo").build();
        CategoryUpdateDTO dto = new CategoryUpdateDTO("Novo Nome", "novo-slug");

        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(categoria));

        categoryService.updateCategory(categoryId, dto);

        assertEquals("Novo Nome", categoria.getName());
        assertEquals("novo-slug", categoria.getSlug());
        verify(categoryRepository, times(1)).save(categoria);
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao atualizar categoria inexistente")
    void shouldThrowWhenUpdatingNonExistentCategory() {
        UUID categoryId = UUID.randomUUID();
        CategoryUpdateDTO dto = new CategoryUpdateDTO("Novo Nome", "novo-slug");

        when(categoryRepository.findById(categoryId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> categoryService.updateCategory(categoryId, dto));
        verify(categoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve listar apenas categorias ativas ordenadas por nome")
    void shouldListOnlyActiveCategories() {
        Category aneis = Category.builder().id(UUID.randomUUID()).name("Anéis").slug("aneis").isActive(true).build();
        Category brincos = Category.builder().id(UUID.randomUUID()).name("Brincos").slug("brincos").isActive(true).build();

        when(categoryRepository.findByIsActiveTrueOrderByNameAsc()).thenReturn(List.of(aneis, brincos));

        List<CategoryResponseDTO> result = categoryService.listActiveCategories();

        assertEquals(2, result.size());
        assertEquals("Anéis", result.get(0).name());
        assertEquals("aneis", result.get(0).slug());
        assertTrue(result.get(0).isActive());
        assertEquals("Brincos", result.get(1).name());
        verify(categoryRepository, times(1)).findByIsActiveTrueOrderByNameAsc();
    }

    @Test
    @DisplayName("Deve listar todas as categorias (ativas e inativas) para o admin")
    void shouldListAllCategoriesForAdmin() {
        Category ativa = Category.builder().id(UUID.randomUUID()).name("Anéis").slug("aneis").isActive(true).build();
        Category inativa = Category.builder().id(UUID.randomUUID()).name("Colares").slug("colares").isActive(false).build();

        when(categoryRepository.findAllByOrderByNameAsc()).thenReturn(List.of(ativa, inativa));

        List<CategoryResponseDTO> result = categoryService.listAllCategories();

        assertEquals(2, result.size());
        assertTrue(result.get(0).isActive());
        assertFalse(result.get(1).isActive());
        verify(categoryRepository, times(1)).findAllByOrderByNameAsc();
    }

    @Test
    @DisplayName("Deve desativar uma categoria sem inativar os produtos vinculados")
    void shouldDeactivateCategoryWithoutCascadingProducts() {
        UUID categoryId = UUID.randomUUID();
        Category categoria = Category.builder().id(categoryId).name("Anéis").slug("aneis").isActive(true).build();

        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(categoria));

        categoryService.deactivateCategory(categoryId);

        assertFalse(categoria.getIsActive());
        verify(categoryRepository, times(1)).save(categoria);
    }

    @Test
    @DisplayName("Deve ativar uma categoria previamente inativa")
    void shouldActivateCategory() {
        UUID categoryId = UUID.randomUUID();
        Category categoria = Category.builder().id(categoryId).name("Anéis").slug("aneis").isActive(false).build();

        when(categoryRepository.findById(categoryId)).thenReturn(Optional.of(categoria));

        categoryService.activateCategory(categoryId);

        assertTrue(categoria.getIsActive());
        verify(categoryRepository, times(1)).save(categoria);
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao desativar categoria inexistente")
    void shouldThrowWhenDeactivatingNonExistentCategory() {
        UUID categoryId = UUID.randomUUID();
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> categoryService.deactivateCategory(categoryId));
        verify(categoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao ativar categoria inexistente")
    void shouldThrowWhenActivatingNonExistentCategory() {
        UUID categoryId = UUID.randomUUID();
        when(categoryRepository.findById(categoryId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> categoryService.activateCategory(categoryId));
        verify(categoryRepository, never()).save(any());
    }
}
