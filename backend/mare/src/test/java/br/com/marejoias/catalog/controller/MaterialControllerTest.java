package br.com.marejoias.catalog.controller;

import br.com.marejoias.catalog.controller.dto.MaterialCreateDTO;
import br.com.marejoias.catalog.controller.dto.MaterialResponseDTO;
import br.com.marejoias.catalog.domain.entity.Material;
import br.com.marejoias.catalog.exception.DuplicateMaterialNameException;
import br.com.marejoias.catalog.service.MaterialService;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MaterialController.class)
@AutoConfigureMockMvc(addFilters = false)
class MaterialControllerTest {

    @MockBean
    private TokenService tokenService;

    @MockBean
    private UserRepository userRepository;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MaterialService materialService;

    @Test
    @DisplayName("Deve permitir que um ADMIN crie um novo material com contrato MaterialResponseDTO")
    @WithMockUser(roles = "ADMIN")
    void shouldAllowAdminToCreateMaterial() throws Exception {
        Material materialCriado = Material.builder()
                .id(UUID.randomUUID())
                .name("Prata 925")
                .slug("prata-925")
                .isActive(true)
                .build();
        when(materialService.createMaterial(any(MaterialCreateDTO.class))).thenReturn(materialCriado);

        mockMvc.perform(post("/api/v1/materials")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Prata 925\", \"slug\": \"prata-925\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(materialCriado.getId().toString()))
                .andExpect(jsonPath("$.name").value("Prata 925"))
                .andExpect(jsonPath("$.slug").value("prata-925"))
                .andExpect(jsonPath("$.isActive").value(true));
    }

    @Test
    @DisplayName("Deve retornar 400 ao criar material com slug fora do padrão")
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenSlugIsInvalid() throws Exception {
        mockMvc.perform(post("/api/v1/materials")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Prata 925\", \"slug\": \"Prata 925!\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Deve retornar 400 ao criar material com nome duplicado")
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenMaterialNameIsDuplicated() throws Exception {
        when(materialService.createMaterial(any(MaterialCreateDTO.class)))
                .thenThrow(new DuplicateMaterialNameException());

        mockMvc.perform(post("/api/v1/materials")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Prata 925\", \"slug\": \"prata-925\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Nome de material já está em uso"));
    }

    @Test
    @DisplayName("Deve listar publicamente apenas os materiais ativos")
    void shouldListActiveMaterialsPublicly() throws Exception {
        UUID id = UUID.randomUUID();
        when(materialService.listActiveMaterials()).thenReturn(List.of(
                new MaterialResponseDTO(id, "Prata 925", "prata-925", true)));

        mockMvc.perform(get("/api/v1/materials"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].name").value("Prata 925"))
                .andExpect(jsonPath("$[0].slug").value("prata-925"))
                .andExpect(jsonPath("$[0].isActive").value(true));
    }

    @Test
    @DisplayName("Deve listar todos os materiais para o admin")
    @WithMockUser(roles = "ADMIN")
    void shouldListAllMaterialsForAdmin() throws Exception {
        when(materialService.listAllMaterials()).thenReturn(List.of(
                new MaterialResponseDTO(UUID.randomUUID(), "Prata 925", "prata-925", true),
                new MaterialResponseDTO(UUID.randomUUID(), "Ouro 18k", "ouro-18k", false)));

        mockMvc.perform(get("/api/v1/materials/todos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].isActive").value(false));
    }

    @Test
    @DisplayName("Deve permitir que um ADMIN atualize um material")
    @WithMockUser(roles = "ADMIN")
    void shouldAllowAdminToUpdateMaterial() throws Exception {
        mockMvc.perform(put("/api/v1/materials/{id}", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Ouro 18k\", \"slug\": \"ouro-18k\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Deve permitir que um ADMIN inative um material")
    @WithMockUser(roles = "ADMIN")
    void shouldAllowAdminToDeactivateMaterial() throws Exception {
        mockMvc.perform(patch("/api/v1/materials/{id}/deactivate", UUID.randomUUID()))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Deve permitir que um ADMIN ative um material")
    @WithMockUser(roles = "ADMIN")
    void shouldAllowAdminToActivateMaterial() throws Exception {
        mockMvc.perform(patch("/api/v1/materials/{id}/activate", UUID.randomUUID()))
                .andExpect(status().isNoContent());
    }
}
