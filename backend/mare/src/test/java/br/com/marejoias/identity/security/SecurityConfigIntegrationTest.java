package br.com.marejoias.identity.security;

import br.com.marejoias.catalog.controller.CategoryController;
import br.com.marejoias.catalog.controller.MaterialController;
import br.com.marejoias.catalog.controller.ProductController;
import br.com.marejoias.catalog.controller.dto.CategoryResponseDTO;
import br.com.marejoias.catalog.controller.dto.MaterialResponseDTO;
import br.com.marejoias.catalog.controller.dto.ProductCreateDTO;
import br.com.marejoias.catalog.domain.entity.Category;
import br.com.marejoias.catalog.domain.entity.Material;
import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.service.CategoryService;
import br.com.marejoias.catalog.service.MaterialService;
import br.com.marejoias.catalog.service.ProductService;
import br.com.marejoias.checkout.controller.OrderQueryController;
import br.com.marejoias.checkout.service.OrderQueryService;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integração real de segurança: SecurityConfig + SecurityFilter + TokenService ativos,
 * sem {@code addFilters = false}. Os tokens são gerados pelo TokenService real e o
 * SecurityFilter resolve o utilizador a partir do UserRepository (mockado).
 */
@WebMvcTest(controllers = {ProductController.class, OrderQueryController.class, CategoryController.class, MaterialController.class})
@Import({SecurityConfig.class, SecurityFilter.class, TokenService.class})
class SecurityConfigIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokenService;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private ProductService productService;

    @MockBean
    private OrderQueryService orderQueryService;

    @MockBean
    private CategoryService categoryService;

    @MockBean
    private MaterialService materialService;

    private User customer;
    private User admin;

    @BeforeEach
    void setUp() {
        customer = User.builder()
                .id(UUID.randomUUID())
                .name("Cliente Teste")
                .email("cliente@teste.com")
                .passwordHash("hash")
                .role(Role.CUSTOMER)
                .build();

        admin = User.builder()
                .id(UUID.randomUUID())
                .name("Admin Teste")
                .email("admin@teste.com")
                .passwordHash("hash")
                .role(Role.ADMIN)
                .build();

        when(userRepository.findByEmail(customer.getEmail())).thenReturn(Optional.of(customer));
        when(userRepository.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
    }

    private String tokenFor(User user) {
        return "Bearer " + tokenService.generateToken(user);
    }

    private String productCreateBody() {
        return """
                {
                  "categoryId": "%s",
                  "sku": "SKU-INT-1",
                  "name": "Anel de Integração",
                  "slug": "anel-de-integracao",
                  "priceCents": 10000,
                  "stockQuantity": 5
                }
                """.formatted(UUID.randomUUID());
    }

    @Test
    @DisplayName("Rota pública GET /api/v1/products deve ser acessível sem token")
    void shouldAllowPublicProductListingWithoutToken() throws Exception {
        when(productService.getProducts(any(), any(), any(), any())).thenReturn(Page.empty());

        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Rota protegida deve bloquear acesso anónimo")
    void shouldBlockAnonymousAccessToProtectedRoute() throws Exception {
        mockMvc.perform(get("/api/v1/orders/my-orders"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rota protegida deve bloquear token inválido")
    void shouldBlockInvalidTokenOnProtectedRoute() throws Exception {
        mockMvc.perform(get("/api/v1/orders/my-orders")
                        .header("Authorization", "Bearer token-invalido"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve acessar /api/v1/orders/my-orders com 200")
    void shouldAllowCustomerToAccessOwnOrders() throws Exception {
        when(orderQueryService.getMyOrders(customer.getEmail())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/orders/my-orders")
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao criar produto (403)")
    void shouldForbidCustomerFromCreatingProduct() throws Exception {
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", tokenFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productCreateBody()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado em GET /api/v1/products/todos (403)")
    void shouldForbidCustomerFromListingAllProducts() throws Exception {
        mockMvc.perform(get("/api/v1/products/todos")
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve criar produto com 201 e contrato ProductSummaryDTO")
    void shouldAllowAdminToCreateProduct() throws Exception {
        Category category = Category.builder()
                .id(UUID.randomUUID())
                .name("Anéis")
                .slug("aneis")
                .build();
        Product product = Product.builder()
                .id(UUID.randomUUID())
                .category(category)
                .sku("SKU-INT-1")
                .name("Anel de Integração")
                .slug("anel-de-integracao")
                .priceCents(10000)
                .stockQuantity(5)
                .isActive(true)
                .build();
        when(productService.createProduct(any(ProductCreateDTO.class))).thenReturn(product);

        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", tokenFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productCreateBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoryName").value("Anéis"))
                .andExpect(jsonPath("$.categorySlug").value("aneis"))
                .andExpect(jsonPath("$.category").doesNotExist());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve listar todos os produtos com 200")
    void shouldAllowAdminToListAllProducts() throws Exception {
        when(productService.getAllProductsAdmin(any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/api/v1/products/todos")
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Rota pública GET /api/v1/categories deve ser acessível sem token")
    void shouldAllowPublicCategoryListingWithoutToken() throws Exception {
        when(categoryService.listActiveCategories()).thenReturn(List.of(
                new CategoryResponseDTO(UUID.randomUUID(), "Anéis", "aneis", true)));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Anéis"))
                .andExpect(jsonPath("$[0].isActive").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/categories/todos deve bloquear acesso anónimo (403)")
    void shouldBlockAnonymousAccessToAllCategories() throws Exception {
        mockMvc.perform(get("/api/v1/categories/todos"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado em GET /api/v1/categories/todos (403)")
    void shouldForbidCustomerFromListingAllCategories() throws Exception {
        mockMvc.perform(get("/api/v1/categories/todos")
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve listar todas as categorias com 200")
    void shouldAllowAdminToListAllCategories() throws Exception {
        when(categoryService.listAllCategories()).thenReturn(List.of(
                new CategoryResponseDTO(UUID.randomUUID(), "Anéis", "aneis", true),
                new CategoryResponseDTO(UUID.randomUUID(), "Colares", "colares", false)));

        mockMvc.perform(get("/api/v1/categories/todos")
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].isActive").value(false));
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao desativar categoria (403)")
    void shouldForbidCustomerFromDeactivatingCategory() throws Exception {
        mockMvc.perform(patch("/api/v1/categories/{id}/deactivate", UUID.randomUUID())
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve desativar categoria com 204")
    void shouldAllowAdminToDeactivateCategory() throws Exception {
        mockMvc.perform(patch("/api/v1/categories/{id}/deactivate", UUID.randomUUID())
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao ativar categoria (403)")
    void shouldForbidCustomerFromActivatingCategory() throws Exception {
        mockMvc.perform(patch("/api/v1/categories/{id}/activate", UUID.randomUUID())
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve ativar categoria com 204")
    void shouldAllowAdminToActivateCategory() throws Exception {
        mockMvc.perform(patch("/api/v1/categories/{id}/activate", UUID.randomUUID())
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Rota pública GET /api/v1/materials deve ser acessível sem token")
    void shouldAllowPublicMaterialListingWithoutToken() throws Exception {
        when(materialService.listActiveMaterials()).thenReturn(List.of(
                new MaterialResponseDTO(UUID.randomUUID(), "Prata 925", "prata-925", true)));

        mockMvc.perform(get("/api/v1/materials"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Prata 925"))
                .andExpect(jsonPath("$[0].isActive").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/materials/todos deve bloquear acesso anónimo (403)")
    void shouldBlockAnonymousAccessToAllMaterials() throws Exception {
        mockMvc.perform(get("/api/v1/materials/todos"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado em GET /api/v1/materials/todos (403)")
    void shouldForbidCustomerFromListingAllMaterials() throws Exception {
        mockMvc.perform(get("/api/v1/materials/todos")
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve listar todos os materiais com 200")
    void shouldAllowAdminToListAllMaterials() throws Exception {
        when(materialService.listAllMaterials()).thenReturn(List.of(
                new MaterialResponseDTO(UUID.randomUUID(), "Prata 925", "prata-925", true),
                new MaterialResponseDTO(UUID.randomUUID(), "Ouro 18k", "ouro-18k", false)));

        mockMvc.perform(get("/api/v1/materials/todos")
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].isActive").value(false));
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao criar material (403)")
    void shouldForbidCustomerFromCreatingMaterial() throws Exception {
        mockMvc.perform(post("/api/v1/materials")
                        .header("Authorization", tokenFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Prata 925\", \"slug\": \"prata-925\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve criar material com 201")
    void shouldAllowAdminToCreateMaterial() throws Exception {
        Material material = Material.builder()
                .id(UUID.randomUUID())
                .name("Prata 925")
                .slug("prata-925")
                .isActive(true)
                .build();
        when(materialService.createMaterial(any())).thenReturn(material);

        mockMvc.perform(post("/api/v1/materials")
                        .header("Authorization", tokenFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Prata 925\", \"slug\": \"prata-925\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Prata 925"))
                .andExpect(jsonPath("$.slug").value("prata-925"))
                .andExpect(jsonPath("$.isActive").value(true));
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao editar material (403)")
    void shouldForbidCustomerFromUpdatingMaterial() throws Exception {
        mockMvc.perform(put("/api/v1/materials/{id}", UUID.randomUUID())
                        .header("Authorization", tokenFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Ouro 18k\", \"slug\": \"ouro-18k\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve editar material com 204")
    void shouldAllowAdminToUpdateMaterial() throws Exception {
        mockMvc.perform(put("/api/v1/materials/{id}", UUID.randomUUID())
                        .header("Authorization", tokenFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Ouro 18k\", \"slug\": \"ouro-18k\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao desativar material (403)")
    void shouldForbidCustomerFromDeactivatingMaterial() throws Exception {
        mockMvc.perform(patch("/api/v1/materials/{id}/deactivate", UUID.randomUUID())
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve desativar material com 204")
    void shouldAllowAdminToDeactivateMaterial() throws Exception {
        mockMvc.perform(patch("/api/v1/materials/{id}/deactivate", UUID.randomUUID())
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao ativar material (403)")
    void shouldForbidCustomerFromActivatingMaterial() throws Exception {
        mockMvc.perform(patch("/api/v1/materials/{id}/activate", UUID.randomUUID())
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve ativar material com 204")
    void shouldAllowAdminToActivateMaterial() throws Exception {
        mockMvc.perform(patch("/api/v1/materials/{id}/activate", UUID.randomUUID())
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isNoContent());
    }
}
