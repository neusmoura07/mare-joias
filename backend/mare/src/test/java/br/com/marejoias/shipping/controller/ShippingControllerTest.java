package br.com.marejoias.shipping.controller;

import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import br.com.marejoias.shipping.controller.dto.ShippingCityCreateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityUpdateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingQuoteDTO;
import br.com.marejoias.shipping.service.ShippingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ShippingController.class)
@AutoConfigureMockMvc(addFilters = false)
class ShippingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ShippingService shippingService;

    @MockBean
    private TokenService tokenService;

    @MockBean
    private UserRepository userRepository;

    private ShippingCityDTO maceio() {
        return new ShippingCityDTO(UUID.randomUUID(), "Maceió", "AL", 700, true);
    }

    @Test
    @DisplayName("GET /api/v1/shipping/quote deve retornar a cotação pública")
    void shouldQuoteShipping() throws Exception {
        when(shippingService.quoteByZipCode("57000000")).thenReturn(
                new ShippingQuoteDTO("57000000", "Maceió", "AL", true, 700,
                        "Entrega disponível para Maceió/AL."));

        mockMvc.perform(get("/api/v1/shipping/quote").param("zipCode", "57000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cityName").value("Maceió"))
                .andExpect(jsonPath("$.state").value("AL"))
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.feeCents").value(700));
    }

    @Test
    @DisplayName("GET /api/v1/shipping/quote deve retornar indisponível para cidade fora de cobertura")
    void shouldReturnUnavailableQuote() throws Exception {
        when(shippingService.quoteByZipCode("01000000")).thenReturn(
                new ShippingQuoteDTO("01000000", "São Paulo", "SP", false, null,
                        "Ainda não realizamos entregas em São Paulo/SP."));

        mockMvc.perform(get("/api/v1/shipping/quote").param("zipCode", "01000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.feeCents").doesNotExist())
                .andExpect(jsonPath("$.message").value("Ainda não realizamos entregas em São Paulo/SP."));
    }

    @Test
    @DisplayName("GET /api/v1/admin/shipping/cities deve listar cidades")
    void shouldListCities() throws Exception {
        when(shippingService.listAll()).thenReturn(List.of(maceio()));

        mockMvc.perform(get("/api/v1/admin/shipping/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].cityName").value("Maceió"))
                .andExpect(jsonPath("$[0].feeCents").value(700));
    }

    @Test
    @DisplayName("POST /api/v1/admin/shipping/cities deve criar cidade com 201")
    void shouldCreateCity() throws Exception {
        when(shippingService.create(any(ShippingCityCreateDTO.class))).thenReturn(maceio());

        mockMvc.perform(post("/api/v1/admin/shipping/cities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cityName": "Maceió", "state": "AL", "feeCents": 700}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cityName").value("Maceió"))
                .andExpect(jsonPath("$.isActive").value(true));

        verify(shippingService).create(any(ShippingCityCreateDTO.class));
    }

    @Test
    @DisplayName("POST /api/v1/admin/shipping/cities deve retornar 400 para payload inválido")
    void shouldReturnBadRequestForInvalidCity() throws Exception {
        mockMvc.perform(post("/api/v1/admin/shipping/cities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cityName": " ", "state": "AL", "feeCents": -1}
                                """))
                .andExpect(status().isBadRequest());

        verify(shippingService, never()).create(any());
    }

    @Test
    @DisplayName("PUT /api/v1/admin/shipping/cities/{id} deve atualizar cidade")
    void shouldUpdateCity() throws Exception {
        UUID id = UUID.randomUUID();
        when(shippingService.update(eq(id), any(ShippingCityUpdateDTO.class)))
                .thenReturn(new ShippingCityDTO(id, "Maceió", "AL", 900, true));

        mockMvc.perform(put("/api/v1/admin/shipping/cities/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cityName": "Maceió", "state": "AL", "feeCents": 900}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.feeCents").value(900));
    }

    @Test
    @DisplayName("PATCH deactivate deve retornar 204")
    void shouldDeactivateCity() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(patch("/api/v1/admin/shipping/cities/{id}/deactivate", id))
                .andExpect(status().isNoContent());

        verify(shippingService).deactivate(id);
    }

    @Test
    @DisplayName("PATCH activate deve retornar 204")
    void shouldActivateCity() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(patch("/api/v1/admin/shipping/cities/{id}/activate", id))
                .andExpect(status().isNoContent());

        verify(shippingService).activate(id);
    }
}
