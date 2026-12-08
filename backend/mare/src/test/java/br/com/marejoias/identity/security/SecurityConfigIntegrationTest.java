package br.com.marejoias.identity.security;

import br.com.marejoias.catalog.controller.CategoryController;
import br.com.marejoias.catalog.controller.HeroConfigController;
import br.com.marejoias.catalog.controller.MaterialController;
import br.com.marejoias.catalog.controller.ProductController;
import br.com.marejoias.catalog.controller.dto.CategoryResponseDTO;
import br.com.marejoias.catalog.controller.dto.HeroConfigDTO;
import br.com.marejoias.catalog.controller.dto.HeroConfigUpdateDTO;
import br.com.marejoias.catalog.controller.dto.MaterialResponseDTO;
import br.com.marejoias.catalog.controller.dto.ProductCreateDTO;
import br.com.marejoias.catalog.domain.entity.Category;
import br.com.marejoias.catalog.domain.entity.Material;
import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.service.CategoryService;
import br.com.marejoias.catalog.service.HeroConfigService;
import br.com.marejoias.catalog.service.MaterialService;
import br.com.marejoias.catalog.service.ProductService;
import br.com.marejoias.checkout.controller.OrderQueryController;
import br.com.marejoias.checkout.service.OrderQueryService;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import br.com.marejoias.shipping.controller.ShippingController;
import br.com.marejoias.shipping.controller.dto.ShippingCityCreateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityDTO;
import br.com.marejoias.shipping.controller.dto.ShippingQuoteDTO;
import br.com.marejoias.shipping.service.ShippingService;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
@WebMvcTest(controllers = {ProductController.class, OrderQueryController.class, CategoryController.class, MaterialController.class, HeroConfigController.class, ShippingController.class})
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

    @MockBean
    private HeroConfigService heroConfigService;

    @MockBean
    private ShippingService shippingService;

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

    private HeroConfigDTO heroConfigDTO() {
        return new HeroConfigDTO(
                "Coleção 01 · Estado líquido",
                "Prata em movimento.",
                "Formas livres, brilho intenso e peças que acompanham cada versão de você.",
                null);
    }

    @Test
    @DisplayName("Rota pública GET /api/v1/storefront/hero deve ser acessível sem token")
    void shouldAllowPublicHeroConfigWithoutToken() throws Exception {
        when(heroConfigService.getHeroConfig()).thenReturn(heroConfigDTO());

        mockMvc.perform(get("/api/v1/storefront/hero"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectionLabel").value("Coleção 01 · Estado líquido"))
                .andExpect(jsonPath("$.title").value("Prata em movimento."));
    }

    @Test
    @DisplayName("PUT /api/v1/admin/storefront/hero deve bloquear acesso anónimo (403)")
    void shouldBlockAnonymousHeroUpdate() throws Exception {
        mockMvc.perform(put("/api/v1/admin/storefront/hero")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectionLabel\":\"X\",\"title\":\"Y\",\"subtitle\":\"Z\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao atualizar o banner (403)")
    void shouldForbidCustomerFromUpdatingHero() throws Exception {
        mockMvc.perform(put("/api/v1/admin/storefront/hero")
                        .header("Authorization", tokenFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectionLabel\":\"X\",\"title\":\"Y\",\"subtitle\":\"Z\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve atualizar o banner com 200")
    void shouldAllowAdminToUpdateHero() throws Exception {
        when(heroConfigService.updateHeroConfig(any(HeroConfigUpdateDTO.class)))
                .thenReturn(new HeroConfigDTO("Coleção 02", "Prata que flui.", "Peças leves.", null));

        mockMvc.perform(put("/api/v1/admin/storefront/hero")
                        .header("Authorization", tokenFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"collectionLabel\":\"Coleção 02\",\"title\":\"Prata que flui.\",\"subtitle\":\"Peças leves.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectionLabel").value("Coleção 02"))
                .andExpect(jsonPath("$.title").value("Prata que flui."));
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao enviar imagem do banner (403)")
    void shouldForbidCustomerFromUploadingHeroImage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "hero.jpg", "image/jpeg", "conteudo".getBytes());

        mockMvc.perform(multipart("/api/v1/admin/storefront/hero/image")
                        .file(file)
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve enviar imagem do banner com 200")
    void shouldAllowAdminToUploadHeroImage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "hero.jpg", "image/jpeg", "conteudo".getBytes());
        when(heroConfigService.uploadHeroImage(any()))
                .thenReturn(new HeroConfigDTO("Coleção 01", "Prata em movimento.", "Formas livres.",
                        "https://res.cloudinary.com/demo/image/upload/v1234/hero.jpg"));

        mockMvc.perform(multipart("/api/v1/admin/storefront/hero/image")
                        .file(file)
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl")
                        .value("https://res.cloudinary.com/demo/image/upload/v1234/hero.jpg"));
    }

    private ShippingCityDTO shippingCityDTO() {
        return new ShippingCityDTO(UUID.randomUUID(), "Maceió", "AL", 700, true);
    }

    @Test
    @DisplayName("Rota pública GET /api/v1/shipping/quote deve ser acessível sem token")
    void shouldAllowPublicShippingQuoteWithoutToken() throws Exception {
        when(shippingService.quoteByZipCode("57000000"))
                .thenReturn(new ShippingQuoteDTO("57000000", "Maceió", "AL", true, 700,
                        "Entrega disponível para Maceió/AL."));

        mockMvc.perform(get("/api/v1/shipping/quote").param("zipCode", "57000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cityName").value("Maceió"))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.feeCents").value(700));
    }

    @Test
    @DisplayName("GET /api/v1/admin/shipping/cities deve bloquear acesso anónimo (403)")
    void shouldBlockAnonymousAccessToShippingCities() throws Exception {
        mockMvc.perform(get("/api/v1/admin/shipping/cities"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado em GET /api/v1/admin/shipping/cities (403)")
    void shouldForbidCustomerFromListingShippingCities() throws Exception {
        mockMvc.perform(get("/api/v1/admin/shipping/cities")
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve listar cidades atendidas com 200")
    void shouldAllowAdminToListShippingCities() throws Exception {
        when(shippingService.listAll()).thenReturn(List.of(shippingCityDTO()));

        mockMvc.perform(get("/api/v1/admin/shipping/cities")
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cityName").value("Maceió"))
                .andExpect(jsonPath("$[0].feeCents").value(700));
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao criar cidade atendida (403)")
    void shouldForbidCustomerFromCreatingShippingCity() throws Exception {
        mockMvc.perform(post("/api/v1/admin/shipping/cities")
                        .header("Authorization", tokenFor(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cityName\":\"Maceió\",\"state\":\"AL\",\"feeCents\":700}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve criar cidade atendida com 201")
    void shouldAllowAdminToCreateShippingCity() throws Exception {
        when(shippingService.create(any(ShippingCityCreateDTO.class))).thenReturn(shippingCityDTO());

        mockMvc.perform(post("/api/v1/admin/shipping/cities")
                        .header("Authorization", tokenFor(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cityName\":\"Maceió\",\"state\":\"AL\",\"feeCents\":700}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cityName").value("Maceió"))
                .andExpect(jsonPath("$.isActive").value(true));
    }

    @Test
    @DisplayName("ROLE_CUSTOMER deve ser negado ao desativar cidade atendida (403)")
    void shouldForbidCustomerFromDeactivatingShippingCity() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/shipping/cities/{id}/deactivate", UUID.randomUUID())
                        .header("Authorization", tokenFor(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN deve desativar cidade atendida com 204")
    void shouldAllowAdminToDeactivateShippingCity() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/shipping/cities/{id}/deactivate", UUID.randomUUID())
                        .header("Authorization", tokenFor(admin)))
                .andExpect(status().isNoContent());
    }
}
