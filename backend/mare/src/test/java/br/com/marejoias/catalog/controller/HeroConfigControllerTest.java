package br.com.marejoias.catalog.controller;

import br.com.marejoias.catalog.controller.dto.HeroConfigDTO;
import br.com.marejoias.catalog.controller.dto.HeroConfigUpdateDTO;
import br.com.marejoias.catalog.exception.InvalidImageException;
import br.com.marejoias.catalog.service.HeroConfigService;
import br.com.marejoias.catalog.service.ImageUploadValidator;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HeroConfigController.class)
@AutoConfigureMockMvc(addFilters = false)
class HeroConfigControllerTest {

    private static final String IMAGE_URL = "https://res.cloudinary.com/demo/image/upload/v1234/hero.jpg";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private HeroConfigService heroConfigService;

    @MockBean
    private TokenService tokenService;

    @MockBean
    private UserRepository userRepository;

    private HeroConfigDTO defaultHero() {
        return new HeroConfigDTO(
                "Coleção 01 · Estado líquido",
                "Prata em movimento.",
                "Formas livres, brilho intenso e peças que acompanham cada versão de você.",
                null);
    }

    @Test
    @DisplayName("GET /api/v1/storefront/hero deve retornar o contrato HeroConfigDTO")
    void shouldReturnHeroConfig() throws Exception {
        when(heroConfigService.getHeroConfig()).thenReturn(defaultHero());

        mockMvc.perform(get("/api/v1/storefront/hero"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectionLabel").value("Coleção 01 · Estado líquido"))
                .andExpect(jsonPath("$.title").value("Prata em movimento."))
                .andExpect(jsonPath("$.subtitle")
                        .value("Formas livres, brilho intenso e peças que acompanham cada versão de você."))
                .andExpect(jsonPath("$.imageUrl").doesNotExist());
    }

    @Test
    @DisplayName("PUT /api/v1/admin/storefront/hero deve atualizar e retornar o banner")
    void shouldUpdateHeroConfig() throws Exception {
        HeroConfigDTO updated = new HeroConfigDTO(
                "Coleção 02 · Maré alta", "Prata que flui.", "Peças leves.", IMAGE_URL);
        when(heroConfigService.updateHeroConfig(any(HeroConfigUpdateDTO.class))).thenReturn(updated);

        mockMvc.perform(put("/api/v1/admin/storefront/hero")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "collectionLabel": "Coleção 02 · Maré alta",
                                  "title": "Prata que flui.",
                                  "subtitle": "Peças leves.",
                                  "imageUrl": "%s"
                                }
                                """.formatted(IMAGE_URL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectionLabel").value("Coleção 02 · Maré alta"))
                .andExpect(jsonPath("$.title").value("Prata que flui."))
                .andExpect(jsonPath("$.subtitle").value("Peças leves."))
                .andExpect(jsonPath("$.imageUrl").value(IMAGE_URL));

        verify(heroConfigService, times(1)).updateHeroConfig(any(HeroConfigUpdateDTO.class));
    }

    @Test
    @DisplayName("PUT /api/v1/admin/storefront/hero deve retornar 400 quando o título estiver em branco")
    void shouldReturnBadRequestWhenTitleIsBlank() throws Exception {
        mockMvc.perform(put("/api/v1/admin/storefront/hero")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "collectionLabel": "Coleção 02 · Maré alta",
                                  "title": "   ",
                                  "subtitle": "Peças leves."
                                }
                                """))
                .andExpect(status().isBadRequest());

        verify(heroConfigService, never()).updateHeroConfig(any());
    }

    @Test
    @DisplayName("POST /api/v1/admin/storefront/hero/image deve retornar o banner com a nova imagem")
    void shouldUploadHeroImage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "hero.jpg", "image/jpeg", "conteudo".getBytes());
        HeroConfigDTO updated = new HeroConfigDTO(
                "Coleção 01 · Estado líquido", "Prata em movimento.", "Formas livres.", IMAGE_URL);
        when(heroConfigService.uploadHeroImage(any())).thenReturn(updated);

        mockMvc.perform(multipart("/api/v1/admin/storefront/hero/image").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(IMAGE_URL));

        verify(heroConfigService, times(1)).uploadHeroImage(any());
    }

    @Test
    @DisplayName("POST /api/v1/admin/storefront/hero/image deve retornar 400 para imagem inválida")
    void shouldReturnBadRequestForInvalidImage() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "hero.svg", "image/svg+xml", "<svg/>".getBytes());
        when(heroConfigService.uploadHeroImage(any()))
                .thenThrow(new InvalidImageException(ImageUploadValidator.UNSUPPORTED_TYPE_MESSAGE));

        mockMvc.perform(multipart("/api/v1/admin/storefront/hero/image").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(ImageUploadValidator.UNSUPPORTED_TYPE_MESSAGE));
    }
}
