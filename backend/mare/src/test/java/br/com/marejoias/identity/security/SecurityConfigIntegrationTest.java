package br.com.marejoias.identity.security;

import br.com.marejoias.catalog.controller.ProductController;
import br.com.marejoias.catalog.controller.dto.ProductCreateDTO;
import br.com.marejoias.catalog.domain.entity.Category;
import br.com.marejoias.catalog.domain.entity.Product;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integração real de segurança: SecurityConfig + SecurityFilter + TokenService ativos,
 * sem {@code addFilters = false}. Os tokens são gerados pelo TokenService real e o
 * SecurityFilter resolve o utilizador a partir do UserRepository (mockado).
 */
@WebMvcTest(controllers = {ProductController.class, OrderQueryController.class})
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
        when(productService.getProducts(any(), any(), any())).thenReturn(Page.empty());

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
}
