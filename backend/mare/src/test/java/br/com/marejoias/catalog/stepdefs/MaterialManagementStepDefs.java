package br.com.marejoias.catalog.stepdefs;

import br.com.marejoias.bdd.HttpResponseContext;
import br.com.marejoias.catalog.domain.entity.Material;
import br.com.marejoias.catalog.repository.MaterialRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class MaterialManagementStepDefs {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MaterialRepository materialRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private HttpResponseContext httpResponse;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String adminToken;
    private String customerToken;
    private UUID currentMaterialId;

    @Dado("que estou autenticado na API como administrador de materiais")
    public void queEstouAutenticadoNaApiComoAdministradorDeMateriais() {
        String email = "admin-materiais-" + System.nanoTime() + "@marejoias.com";
        User admin = userRepository.save(User.builder()
                .name("Admin Materiais")
                .email(email)
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(Role.ADMIN)
                .build());
        adminToken = tokenService.generateToken(admin);
    }

    @Dado("que estou autenticado na API de materiais como cliente comum CUSTOMER")
    public void queEstouAutenticadoNaApiDeMateriaisComoClienteComumCUSTOMER() {
        String email = "cliente-materiais-" + System.nanoTime() + "@marejoias.com";
        User customer = userRepository.save(User.builder()
                .name("Cliente Materiais")
                .email(email)
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(Role.CUSTOMER)
                .build());
        customerToken = tokenService.generateToken(customer);
    }

    @Dado("que existe um material ativo com nome {string} e slug {string}")
    public void queExisteUmMaterialAtivoComNomeESlug(String nome, String slug) {
        Material material = materialRepository.save(Material.builder()
                .name(nome)
                .slug(slug)
                .isActive(true)
                .build());
        currentMaterialId = material.getId();
    }

    @Dado("que existe um material inativo com nome {string} e slug {string}")
    public void queExisteUmMaterialInativoComNomeESlug(String nome, String slug) {
        materialRepository.save(Material.builder()
                .name(nome)
                .slug(slug)
                .isActive(false)
                .build());
    }

    @Quando("um visitante aceder à listagem pública de materiais")
    public void umVisitanteAcederAListagemPublicaDeMateriais() throws Exception {
        httpResponse.setResultActions(mockMvc.perform(get("/api/v1/materials")
                .contentType(MediaType.APPLICATION_JSON)));
    }

    @Quando("eu listar todos os materiais como administrador")
    public void euListarTodosOsMateriaisComoAdministrador() throws Exception {
        httpResponse.setResultActions(mockMvc.perform(get("/api/v1/materials/todos")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)));
    }

    @Quando("eu criar um material via POST com nome {string} e slug {string}")
    public void euCriarUmMaterialViaPostComNomeESlug(String nome, String slug) throws Exception {
        Map<String, String> body = Map.of("name", nome, "slug", slug);
        httpResponse.setResultActions(mockMvc.perform(post("/api/v1/materials")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))));
    }

    @Quando("eu desativar o material criado")
    public void euDesativarOMaterialCriado() throws Exception {
        httpResponse.setResultActions(mockMvc.perform(patch("/api/v1/materials/{id}/deactivate", currentMaterialId)
                .header("Authorization", "Bearer " + adminToken)));
    }

    @Quando("eu reativar o material criado")
    public void euReativarOMaterialCriado() throws Exception {
        httpResponse.setResultActions(mockMvc.perform(patch("/api/v1/materials/{id}/activate", currentMaterialId)
                .header("Authorization", "Bearer " + adminToken)));
    }

    @Quando("eu tentar desativar o material criado como cliente comum")
    public void euTentarDesativarOMaterialCriadoComoClienteComum() throws Exception {
        httpResponse.setResultActions(mockMvc.perform(patch("/api/v1/materials/{id}/deactivate", currentMaterialId)
                .header("Authorization", "Bearer " + customerToken)));
    }

    @Então("a resposta de materiais deve retornar status HTTP {int}")
    public void aRespostaDeMateriaisDeveRetornarStatusHTTP(int statusEsperado) throws Exception {
        httpResponse.getResultActions().andExpect(status().is(statusEsperado));
    }

    @E("a lista de materiais deve conter apenas o material {string}")
    public void aListaDeMateriaisDeveConterApenasOMaterial(String nome) throws Exception {
        httpResponse.getResultActions()
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value(nome))
                .andExpect(jsonPath("$[0].isActive").value(true));
    }

    @E("a lista de materiais deve conter o material inativo {string}")
    public void aListaDeMateriaisDeveConterOMaterialInativo(String nome) throws Exception {
        String body = httpResponse.getResultActions().andReturn().getResponse().getContentAsString();
        JsonNode materiais = objectMapper.readTree(body);

        boolean encontrado = false;
        for (JsonNode material : materiais) {
            if (nome.equals(material.path("name").asText())) {
                encontrado = true;
                assertFalse(material.path("isActive").asBoolean(),
                        "O material " + nome + " deveria estar inativo");
            }
        }
        assertTrue(encontrado, "O material " + nome + " deveria constar na listagem do admin");
    }

    @E("a resposta do material criado deve conter o contrato MaterialResponseDTO com nome {string} e slug {string}")
    public void aRespostaDoMaterialCriadoDeveConterOContratoMaterialResponseDTO(String nome, String slug) throws Exception {
        httpResponse.getResultActions()
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value(nome))
                .andExpect(jsonPath("$.slug").value(slug))
                .andExpect(jsonPath("$.isActive").value(true));
    }

    @E("o material criado deve estar inativo")
    public void oMaterialCriadoDeveEstarInativo() {
        Material material = materialRepository.findById(currentMaterialId).orElseThrow();
        assertFalse(material.getIsActive(), "O material deveria estar inativo");
    }

    @E("o material criado deve estar ativo")
    public void oMaterialCriadoDeveEstarAtivo() {
        Material material = materialRepository.findById(currentMaterialId).orElseThrow();
        assertTrue(material.getIsActive(), "O material deveria estar ativo");
    }
}
