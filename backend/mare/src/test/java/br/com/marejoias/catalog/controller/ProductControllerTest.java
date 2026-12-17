package br.com.marejoias.catalog.controller;

import br.com.marejoias.catalog.controller.dto.ProductDetailDTO;
import br.com.marejoias.catalog.controller.dto.ProductSizeCreateDTO;
import br.com.marejoias.catalog.controller.dto.ProductSizeDTO;
import br.com.marejoias.catalog.domain.entity.Category;
import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.service.ProductService;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProductController.class)
@AutoConfigureMockMvc(addFilters = false) // Desliga o Spring Security momentaneamente para testarmos apenas a rota
class ProductControllerTest {

    @MockBean
    private TokenService tokenService;

    @MockBean
    private UserRepository userRepository;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ProductService productService;

    @Test
    @DisplayName("Deve retornar Status 200 e página de produtos ao buscar vitrine geral")
    void shouldReturn200AndProductsForGeneralShowcase() throws Exception {
        Product produtoMock = Product.builder()
                .id(UUID.randomUUID())
                .name("Colar de Prata")
                .priceCents(25000)
                .isActive(true)
                .build();

        Page<Product> pageMock = new PageImpl<>(List.of(produtoMock));

        // Mockando o novo método paginado
        when(productService.getProducts(isNull(), isNull(), isNull(), any(Pageable.class))).thenReturn(pageMock);

        // Simula uma requisição GET para /api/v1/products
        mockMvc.perform(get("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Colar de Prata")) // Adicionado o .content
                .andExpect(jsonPath("$.content[0].priceCents").value(25000));
    }

    @Test
    @DisplayName("Deve retornar Status 200 e página de produtos filtrados ao passar categorySlug")
    void shouldReturn200AndFilteredProductsWhenCategorySlugIsProvided() throws Exception {
        Product produtoMock = Product.builder()
                .id(UUID.randomUUID())
                .name("Aliança Ouro 18k")
                .isActive(true)
                .build();

        Page<Product> pageMock = new PageImpl<>(List.of(produtoMock));

        // Mockando passando apenas o slug
        when(productService.getProducts(isNull(), eq("aneis"), isNull(), any(Pageable.class))).thenReturn(pageMock);

        // Simula GET para /api/v1/products?categorySlug=aneis
        mockMvc.perform(get("/api/v1/products")
                        .param("categorySlug", "aneis")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Aliança Ouro 18k")); // Adicionado o .content
    }

    @Test
    @DisplayName("Deve retornar Status 200 e apenas produtos em destaque ao passar featured=true")
    void shouldReturn200AndFeaturedProductsWhenFeaturedIsTrue() throws Exception {
        Product produtoMock = Product.builder()
                .id(UUID.randomUUID())
                .name("Anel Lançamento")
                .isActive(true)
                .isFeatured(true)
                .build();

        Page<Product> pageMock = new PageImpl<>(List.of(produtoMock));

        when(productService.getProducts(isNull(), isNull(), eq(true), any(Pageable.class))).thenReturn(pageMock);

        mockMvc.perform(get("/api/v1/products")
                        .param("featured", "true")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Anel Lançamento"))
                .andExpect(jsonPath("$.content[0].isFeatured").value(true));
    }

    @Test
    @DisplayName("Deve retornar Status 200 e o detalhe do produto com seus tamanhos")
    void shouldReturn200AndProductDetailWithSizes() throws Exception {
        UUID materialId = UUID.randomUUID();
        ProductDetailDTO detalhe = new ProductDetailDTO(
                UUID.randomUUID(),
                "SKU-1",
                "Anel Solitário",
                "anel-solitario",
                "desc",
                "ouro",
                materialId,
                50000,
                "img.png",
                5,
                true,
                false,
                UUID.randomUUID(),
                "Anéis",
                "aneis",
                List.of(new ProductSizeDTO(UUID.randomUUID(), "18", 5, "Dourado"))
        );

        when(productService.getProductDetailBySlug("anel-solitario")).thenReturn(detalhe);

        mockMvc.perform(get("/api/v1/products/anel-solitario"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Anel Solitário"))
                .andExpect(jsonPath("$.material").value("ouro"))
                .andExpect(jsonPath("$.materialId").value(materialId.toString()))
                .andExpect(jsonPath("$.categorySlug").value("aneis"))
                .andExpect(jsonPath("$.sizes[0].color").value("Dourado"));
    }

    @Test
    @DisplayName("Deve permitir que um ADMIN crie uma variação com cor e sanitizar cor em branco")
    @WithMockUser(roles = "ADMIN")
    void shouldAllowAdminToCreateProductSizeWithColor() throws Exception {
        UUID productId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/products/{productId}/sizes", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sizeName\":\"18\",\"stockQuantity\":3,\"color\":\"Dourado\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/products/{productId}/sizes", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sizeName\":\"20\",\"stockQuantity\":1,\"color\":\"   \"}"))
                .andExpect(status().isCreated());

        ArgumentCaptor<ProductSizeCreateDTO> captor = ArgumentCaptor.forClass(ProductSizeCreateDTO.class);
        verify(productService, org.mockito.Mockito.times(2)).createProductSize(eq(productId), captor.capture());
        assertEquals("Dourado", captor.getAllValues().get(0).color());
        assertNull(captor.getAllValues().get(1).color());
    }

    @Test
    @DisplayName("Deve permitir que um ADMIN crie um produto retornando ProductSummaryDTO com 201 Created")
    @WithMockUser(roles = "ADMIN")
    void shouldAllowAdminToCreateProductReturningSummaryDto() throws Exception {
        UUID productId = UUID.randomUUID();
        Category category = Category.builder()
                .id(UUID.randomUUID())
                .name("Anéis")
                .slug("aneis")
                .build();
        Product produtoCriado = Product.builder()
                .id(productId)
                .sku("SKU-1")
                .name("Anel Novo")
                .slug("anel-novo")
                .description("Anel de ouro")
                .material("Ouro")
                .priceCents(10000)
                .imageUrl("anel.png")
                .stockQuantity(5)
                .isActive(true)
                .category(category)
                .build();
        when(productService.createProduct(any())).thenReturn(produtoCriado);

        String body = """
                {
                  "categoryId": "%s",
                  "sku": "SKU-1",
                  "name": "Anel Novo",
                  "slug": "anel-novo",
                  "priceCents": 10000,
                  "stockQuantity": 5
                }
                """.formatted(category.getId());

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(productId.toString()))
                .andExpect(jsonPath("$.sku").value("SKU-1"))
                .andExpect(jsonPath("$.name").value("Anel Novo"))
                .andExpect(jsonPath("$.slug").value("anel-novo"))
                .andExpect(jsonPath("$.description").value("Anel de ouro"))
                .andExpect(jsonPath("$.material").value("Ouro"))
                .andExpect(jsonPath("$.priceCents").value(10000))
                .andExpect(jsonPath("$.imageUrl").value("anel.png"))
                .andExpect(jsonPath("$.stockQuantity").value(5))
                .andExpect(jsonPath("$.isActive").value(true))
                .andExpect(jsonPath("$.categoryName").value("Anéis"))
                .andExpect(jsonPath("$.categorySlug").value("aneis"))
                // O contrato não pode vazar a entidade JPA Category como objeto aninhado
                .andExpect(jsonPath("$.category").doesNotExist())
                .andExpect(jsonPath("$.sizes").doesNotExist());
    }

    @Test
    @DisplayName("Deve permitir que um ADMIN atualize o stock de um tamanho")
    @WithMockUser(roles = "ADMIN")
    void shouldAllowAdminToUpdateSizeStock() throws Exception {
        mockMvc.perform(patch("/api/v1/products/{productId}/sizes/{sizeId}/stock", UUID.randomUUID(), UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stockQuantity\": 10}"))
                .andExpect(status().isNoContent());
    }
}