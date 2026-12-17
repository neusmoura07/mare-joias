package br.com.marejoias.shipping.stepdefs;

import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import br.com.marejoias.shipping.domain.entity.ShippingCity;
import br.com.marejoias.shipping.repository.ShippingCityRepository;
import br.com.marejoias.shipping.service.ShippingService;
import br.com.marejoias.shipping.service.ZipCodeAddress;
import br.com.marejoias.shipping.service.ZipCodeLookupService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class ShippingQuoteStepDefs {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ShippingCityRepository shippingCityRepository;

    @Autowired
    private ShippingService shippingService;

    @Autowired
    private ZipCodeLookupService zipCodeLookupService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private ResultActions resultActions;
    private String adminToken;
    private String customerToken;

    @Dado("que a cidade {string} do estado {string} está cadastrada com frete de {int} centavos")
    public void queACidadeDoEstadoEstaCadastradaComFreteDeCentavos(
            String cityName, String state, Integer feeCents) {
        String normalizedCity = shippingService.normalizeCity(cityName);
        String normalizedState = state.trim().toUpperCase(Locale.ROOT);

        ShippingCity shippingCity = shippingCityRepository
                .findByNormalizedCityAndState(normalizedCity, normalizedState)
                .orElseGet(() -> ShippingCity.builder()
                        .cityName(cityName)
                        .state(normalizedState)
                        .normalizedCity(normalizedCity)
                        .feeCents(feeCents)
                        .isActive(true)
                        .build());

        shippingCity.setCityName(cityName.trim());
        shippingCity.setState(normalizedState);
        shippingCity.setNormalizedCity(normalizedCity);
        shippingCity.setFeeCents(feeCents);
        shippingCity.setIsActive(true);
        shippingCityRepository.save(shippingCity);
    }

    @Dado("que estou autenticado no painel de frete como administrador")
    public void queEstouAutenticadoNoPainelDeFreteComoAdministrador() {
        User admin = userRepository.save(User.builder()
                .name("Admin Frete")
                .email("admin-frete-" + System.nanoTime() + "@marejoias.com")
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(Role.ADMIN)
                .build());

        adminToken = tokenService.generateToken(admin);
    }

    @Dado("que estou autenticado no painel de frete como cliente comum")
    public void queEstouAutenticadoNoPainelDeFreteComoClienteComum() {
        User customer = userRepository.save(User.builder()
                .name("Cliente Frete")
                .email("cliente-frete-" + System.nanoTime() + "@marejoias.com")
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(Role.CUSTOMER)
                .build());

        customerToken = tokenService.generateToken(customer);
    }

    @Quando("um visitante cotar o frete para o CEP {string}")
    public void umVisitanteCotarOFreteParaOCep(String zipCode) throws Exception {
        stubZipCodeLookup();

        resultActions = mockMvc.perform(get("/api/v1/shipping/quote")
                .param("zipCode", zipCode)
                .contentType(MediaType.APPLICATION_JSON));
    }

    @Quando("eu listar as cidades atendidas como administrador")
    public void euListarAsCidadesAtendidasComoAdministrador() throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/admin/shipping/cities")
                .header("Authorization", "Bearer " + adminToken));
    }

    @Quando("eu tentar listar as cidades atendidas como cliente comum")
    public void euTentarListarAsCidadesAtendidasComoClienteComum() throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/admin/shipping/cities")
                .header("Authorization", "Bearer " + customerToken));
    }

    @Quando("eu cadastrar a cidade {string} do estado {string} com frete de {int} centavos")
    public void euCadastrarACidadeDoEstadoComFreteDeCentavos(
            String cityName, String state, Integer feeCents) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("cityName", cityName);
        body.put("state", state);
        body.put("feeCents", feeCents);

        resultActions = mockMvc.perform(post("/api/v1/admin/shipping/cities")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    @Então("a API de frete deve retornar o status HTTP {int}")
    public void aApiDeFreteDeveRetornarOStatusHttp(int statusEsperado) throws Exception {
        resultActions.andExpect(status().is(statusEsperado));
    }

    @E("a cotação deve indicar entrega disponível com o frete de {int} centavos para a cidade {string} e estado {string}")
    public void aCotacaoDeveIndicarEntregaDisponivel(
            Integer feeCents, String cityName, String state) throws Exception {
        resultActions
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.feeCents").value(feeCents))
                .andExpect(jsonPath("$.cityName").value(cityName))
                .andExpect(jsonPath("$.state").value(state));
    }

    @E("a cotação deve indicar entrega indisponível para a cidade {string} e estado {string}")
    public void aCotacaoDeveIndicarEntregaIndisponivel(String cityName, String state) throws Exception {
        resultActions
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.feeCents").doesNotExist())
                .andExpect(jsonPath("$.cityName").value(cityName))
                .andExpect(jsonPath("$.state").value(state));
    }

    @E("a cotação deve indicar a mensagem {string}")
    public void aCotacaoDeveIndicarAMensagem(String message) throws Exception {
        resultActions.andExpect(jsonPath("$.message").value(message));
    }

    @E("a lista deve conter a cidade {string} com frete de {int} centavos")
    public void aListaDeveConterACidadeComFreteDeCentavos(String cityName, Integer feeCents) throws Exception {
        resultActions
                .andExpect(jsonPath("$[0].cityName").value(cityName))
                .andExpect(jsonPath("$[0].feeCents").value(feeCents));
    }

    @E("a cidade {string} deve estar disponível na base de dados")
    public void aCidadeDeveEstarDisponivelNaBaseDeDados(String cityName) {
        String normalizedCity = shippingService.normalizeCity(cityName);
        Optional<ShippingCity> city = shippingCityRepository.findAllByOrderByCityNameAsc().stream()
                .filter(shippingCity -> normalizedCity.equals(shippingCity.getNormalizedCity()))
                .findFirst();

        assertTrue(city.isPresent(), "A cidade " + cityName + " deveria estar cadastrada");
        assertEquals(Boolean.TRUE, city.get().getIsActive());
    }

    @Quando("um visitante consultar a configuração de frete grátis")
    public void umVisitanteConsultarAConfiguracaoDeFreteGratis() throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/shipping/config")
                .contentType(MediaType.APPLICATION_JSON));
    }

    @Quando("eu atualizar a configuração de frete grátis para ativa com valor mínimo de {int} centavos como administrador")
    public void euAtualizarAConfiguracaoDeFreteGratisComoAdministrador(Integer minCents) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("freeShippingEnabled", true);
        body.put("freeShippingMinCents", minCents);

        resultActions = mockMvc.perform(put("/api/v1/admin/shipping/config")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    @Quando("eu tentar atualizar a configuração de frete grátis para ativa com valor mínimo de {int} centavos como cliente comum")
    public void euTentarAtualizarAConfiguracaoDeFreteGratisComoClienteComum(Integer minCents) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("freeShippingEnabled", true);
        body.put("freeShippingMinCents", minCents);

        resultActions = mockMvc.perform(put("/api/v1/admin/shipping/config")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    @E("a configuração de frete grátis deve estar ativa com valor mínimo de {int} centavos")
    public void aConfiguracaoDeFreteGratisDeveEstarAtivaComValorMinimoDeCentavos(Integer minCents) throws Exception {
        resultActions
                .andExpect(jsonPath("$.freeShippingEnabled").value(true))
                .andExpect(jsonPath("$.freeShippingMinCents").value(minCents));
    }

    private void stubZipCodeLookup() {
        when(zipCodeLookupService.lookup(anyString())).thenAnswer(invocation -> {
            String zipCode = invocation.getArgument(0);
            if (zipCode != null && zipCode.startsWith("57")) {
                return Optional.of(new ZipCodeAddress("Maceió", "AL"));
            }
            return Optional.of(new ZipCodeAddress("São Paulo", "SP"));
        });
    }
}
