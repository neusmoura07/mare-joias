package br.com.marejoias.catalog.controller;

import br.com.marejoias.catalog.controller.dto.ProductCreateDTO;
import br.com.marejoias.catalog.controller.dto.ProductDetailDTO;
import br.com.marejoias.catalog.controller.dto.ProductImageDTO;
import br.com.marejoias.catalog.controller.dto.ProductSizeCreateDTO;
import br.com.marejoias.catalog.controller.dto.ProductSummaryDTO;
import br.com.marejoias.catalog.controller.dto.ProductUpdateDTO;
import br.com.marejoias.catalog.controller.dto.StockUpdateDTO;
import br.com.marejoias.catalog.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @GetMapping
    public ResponseEntity<Page<ProductSummaryDTO>> getProducts(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String categorySlug,
            @RequestParam(required = false) Boolean featured,
            @PageableDefault(size = 10) Pageable pageable) {

        // O Service já resolve se os filtros vieram preenchidos ou não
        var productsPage = productService.getProducts(name, categorySlug, featured, pageable);

        // Convertendo a página de Entidades para a página de DTOs
        Page<ProductSummaryDTO> response = productsPage.map(ProductSummaryDTO::from);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{slug}")
    public ResponseEntity<ProductDetailDTO> getProductDetail(@PathVariable String slug) {
        return ResponseEntity.ok(productService.getProductDetailBySlug(slug));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductSummaryDTO> createProduct(@RequestBody @Valid ProductCreateDTO dto) {
        var product = productService.createProduct(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(ProductSummaryDTO.from(product));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> updateProduct(@PathVariable UUID id, @RequestBody @Valid ProductUpdateDTO dto) {
        productService.updateProduct(id, dto);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deactivateProduct(@PathVariable UUID id) {
        productService.deactivateProduct(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> activateProduct(@PathVariable UUID id) {
        productService.activateProduct(id);
        return ResponseEntity.noContent().build();
    }

    // Rota exclusiva do Admin para listar TODOS os produtos (ativos e inativos)
    @GetMapping("/todos")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<ProductSummaryDTO>> getAllProductsForAdmin(
            @PageableDefault(size = 50) Pageable pageable) {
        // Vai precisar criar este método no seu ProductService
        var productsPage = productService.getAllProductsAdmin(pageable);
        return ResponseEntity.ok(productsPage.map(ProductSummaryDTO::from));
    }

    @PostMapping("/{productId}/sizes")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> createProductSize(@PathVariable UUID productId, @RequestBody @Valid ProductSizeCreateDTO dto) {
        productService.createProductSize(productId, dto);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PatchMapping("/{productId}/sizes/{sizeId}/stock")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> updateSizeStock(
            @PathVariable UUID productId,
            @PathVariable UUID sizeId,
            @RequestBody @Valid StockUpdateDTO dto) {
        productService.updateSizeStock(productId, sizeId, dto);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{productId}/image")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> uploadImage(
            @PathVariable UUID productId,
            @RequestParam("file") MultipartFile file) {

        try {
            productService.uploadProductImage(productId, file);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            // Se o produto não existir, retorna 404
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{productId}/images")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductImageDTO> addGalleryImage(
            @PathVariable UUID productId,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.addProductGalleryImage(productId, file));
    }

    @DeleteMapping("/{productId}/images/{imageId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteGalleryImage(
            @PathVariable UUID productId,
            @PathVariable UUID imageId) {
        productService.deleteProductGalleryImage(productId, imageId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{productId}/images/{imageId}/primary")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ProductImageDTO>> setPrimaryGalleryImage(
            @PathVariable UUID productId,
            @PathVariable UUID imageId) {
        return ResponseEntity.ok(productService.setPrimaryProductImage(productId, imageId));
    }

    @GetMapping("/id/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductDetailDTO> getProductByIdForAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(productService.getProductDetailById(id));
    }
}