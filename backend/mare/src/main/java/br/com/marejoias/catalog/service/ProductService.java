package br.com.marejoias.catalog.service;

import br.com.marejoias.catalog.controller.dto.ProductCreateDTO;
import br.com.marejoias.catalog.controller.dto.ProductDetailDTO;
import br.com.marejoias.catalog.controller.dto.ProductSizeCreateDTO;
import br.com.marejoias.catalog.controller.dto.ProductSizeDTO;
import br.com.marejoias.catalog.controller.dto.ProductUpdateDTO;
import br.com.marejoias.catalog.controller.dto.StockUpdateDTO;
import br.com.marejoias.catalog.domain.entity.Category;
import br.com.marejoias.catalog.domain.entity.Material;
import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.exception.DuplicateSkuException;
import br.com.marejoias.catalog.exception.DuplicateSlugException;
import br.com.marejoias.catalog.repository.CategoryRepository;
import br.com.marejoias.catalog.repository.MaterialRepository;
import br.com.marejoias.catalog.repository.ProductRepository;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final MaterialRepository materialRepository;
    private final ProductSizeRepository productSizeRepository;

    private final ImageStorageService imageStorageService;
    private final ImageUploadValidator imageUploadValidator;

    /**
     * Busca os produtos de forma paginada.
     * Pode filtrar por nome ou slug da categoria, garantindo que apenas os ativos retornem.
     */
    public Page<Product> getProducts(String name, String categorySlug, Pageable pageable) {
        return getProducts(name, categorySlug, null, pageable);
    }

    public Page<Product> getProducts(String name, String categorySlug, Boolean featured, Pageable pageable) {
        String filterName = (name != null && !name.isBlank()) ? name : null;
        String filterSlug = (categorySlug != null && !categorySlug.isBlank()) ? categorySlug : null;
        Boolean filterFeatured = Boolean.TRUE.equals(featured) ? true : null;

        return productRepository.findActiveProductsWithFilters(filterName, filterSlug, filterFeatured, pageable);
    }

    /**
     * Busca o detalhe de um produto (via slug) com todos os seus tamanhos e stocks disponíveis.
     */
    public ProductDetailDTO getProductDetailBySlug(String slug) {
        Product product = productRepository.findBySlug(slug)
                .orElseThrow(() -> new EntityNotFoundException("Produto não encontrado"));

        return buildProductDetailDTO(product);
    }

    public Product createProduct(ProductCreateDTO dto) {
        if (productRepository.existsBySku(dto.sku())) {
            throw new DuplicateSkuException();
        }
        if (productRepository.existsBySlug(dto.slug())) {
            throw new DuplicateSlugException();
        }

        Category category = categoryRepository.findById(dto.categoryId())
                .orElseThrow(() -> new RuntimeException("Categoria não encontrada"));

        Material materialRef = resolveMaterial(dto.materialId());
        String materialName = materialRef != null ? materialRef.getName() : dto.material();

        Product product = Product.builder()
                .category(category)
                .sku(dto.sku())
                .name(dto.name())
                .slug(dto.slug())
                .description(dto.description())
                .material(materialName)
                .materialRef(materialRef)
                .priceCents(dto.priceCents())
                .imageUrl(dto.imageUrl())
                .stockQuantity(dto.stockQuantity())
                .isActive(true)
                .isFeatured(Boolean.TRUE.equals(dto.isFeatured()))
                .build();

        return productRepository.save(product);
    }

    public void updateProduct(UUID productId, ProductUpdateDTO dto) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Produto não encontrado"));

        Category category = categoryRepository.findById(dto.categoryId())
                .orElseThrow(() -> new RuntimeException("Categoria não encontrada"));

        Material materialRef = resolveMaterial(dto.materialId());
        String materialName = materialRef != null ? materialRef.getName() : dto.material();

        product.setCategory(category);
        product.setName(dto.name());
        product.setDescription(dto.description());
        product.setMaterial(materialName);
        product.setMaterialRef(materialRef);
        product.setPriceCents(dto.priceCents());
        product.setImageUrl(dto.imageUrl());
        product.setIsFeatured(Boolean.TRUE.equals(dto.isFeatured()));

        productRepository.save(product);
    }

    public void deactivateProduct(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Produto não encontrado"));

        product.setIsActive(false);
        productRepository.save(product);
    }

    public void activateProduct(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Produto não encontrado"));

        product.setIsActive(true);
        productRepository.save(product);
    }

    public Page<Product> getAllProductsAdmin(Pageable pageable) {
        // Usa o findAll padrão do Spring Data JPA que não tem a restrição de isActive = true
        return productRepository.findAll(pageable);
    }

    public ProductSize createProductSize(UUID productId, ProductSizeCreateDTO dto) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Produto não encontrado"));

        ProductSize size = ProductSize.builder()
                .product(product)
                .sizeName(dto.sizeName())
                .stockQuantity(dto.stockQuantity())
                .build();

        // Guarda o novo tamanho primeiro
        size = productSizeRepository.save(size);

        // NOVO: Recalcula e atualiza o estoque global do produto
        int totalStock = productSizeRepository.findByProductId(productId).stream()
                .mapToInt(ProductSize::getStockQuantity)
                .sum();

        product.setStockQuantity(totalStock);
        productRepository.save(product);

        return size;
    }

    public void updateSizeStock(UUID productId, UUID sizeId, StockUpdateDTO dto) {
        ProductSize size = productSizeRepository.findByIdAndProductId(sizeId, productId)
                .orElseThrow(() -> new RuntimeException("Tamanho de produto não encontrado"));

        size.setStockQuantity(dto.stockQuantity());
        productSizeRepository.save(size);

        Product product = size.getProduct();
        int totalStock = productSizeRepository.findByProductId(productId).stream()
                .mapToInt(ProductSize::getStockQuantity)
                .sum();

        product.setStockQuantity(totalStock);
        productRepository.save(product);
    }

    @Transactional
    public void uploadProductImage(UUID productId, MultipartFile file) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Produto não encontrado para atualização de imagem"));

        imageUploadValidator.validate(file);

        String imageUrl = imageStorageService.uploadImage(file);

        product.setImageUrl(imageUrl);
        productRepository.save(product);
    }

    public ProductDetailDTO getProductDetailById(UUID id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Produto não encontrado"));

        return buildProductDetailDTO(product);
    }

    private Material resolveMaterial(UUID materialId) {
        if (materialId == null) {
            return null;
        }
        return materialRepository.findById(materialId)
                .orElseThrow(() -> new EntityNotFoundException("Material não encontrado"));
    }

    private ProductDetailDTO buildProductDetailDTO(Product product) {
        List<ProductSizeDTO> sizes = productSizeRepository.findByProductId(product.getId()).stream()
                .map(size -> new ProductSizeDTO(size.getId(), size.getSizeName(), size.getStockQuantity()))
                .toList();

        Category category = product.getCategory();
        Material materialRef = product.getMaterialRef();
        String displayMaterial = materialRef != null ? materialRef.getName() : product.getMaterial();
        UUID materialId = materialRef != null ? materialRef.getId() : null;

        return new ProductDetailDTO(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getSlug(),
                product.getDescription(),
                displayMaterial,
                materialId,
                product.getPriceCents(),
                product.getImageUrl(),
                product.getStockQuantity(),
                product.getIsActive(),
                product.getIsFeatured(),
                category != null ? category.getId() : null,
                category != null ? category.getName() : null,
                category != null ? category.getSlug() : null,
                sizes
        );
    }
}
