package br.com.marejoias.catalog.service;

import br.com.marejoias.catalog.controller.dto.CategoryCreateDTO;
import br.com.marejoias.catalog.controller.dto.CategoryResponseDTO;
import br.com.marejoias.catalog.controller.dto.CategoryUpdateDTO;
import br.com.marejoias.catalog.domain.entity.Category;
import br.com.marejoias.catalog.exception.DuplicateSlugException;
import br.com.marejoias.catalog.repository.CategoryRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;

    @Transactional
    public Category createCategory(CategoryCreateDTO dto) {
        if (categoryRepository.existsBySlug(dto.slug())) {
            throw new DuplicateSlugException();
        }

        Category category = Category.builder()
                .name(dto.name())
                .slug(dto.slug())
                .build();

        return categoryRepository.save(category);
    }

    @Transactional
    public void updateCategory(UUID categoryId, CategoryUpdateDTO dto) {
        Category category = findCategoryById(categoryId);

        category.setName(dto.name());
        category.setSlug(dto.slug());

        categoryRepository.save(category);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponseDTO> listActiveCategories() {
        return categoryRepository.findByIsActiveTrueOrderByNameAsc().stream()
                .map(CategoryResponseDTO::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryResponseDTO> listAllCategories() {
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .map(CategoryResponseDTO::from)
                .toList();
    }

    @Transactional
    public void deactivateCategory(UUID categoryId) {
        Category category = findCategoryById(categoryId);
        category.setIsActive(false);
        categoryRepository.save(category);
    }

    @Transactional
    public void activateCategory(UUID categoryId) {
        Category category = findCategoryById(categoryId);
        category.setIsActive(true);
        categoryRepository.save(category);
    }

    private Category findCategoryById(UUID categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new EntityNotFoundException("Categoria não encontrada"));
    }
}
