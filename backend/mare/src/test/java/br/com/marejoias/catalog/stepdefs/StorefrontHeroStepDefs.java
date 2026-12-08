package br.com.marejoias.catalog.stepdefs;

import br.com.marejoias.catalog.domain.entity.HeroConfig;
import br.com.marejoias.catalog.repository.HeroConfigRepository;
import br.com.marejoias.catalog.service.ImageStorageService;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class StorefrontHeroStepDefs {

    private static final String HERO_IMAGE_URL = "https://res.cloudinary.com/demo/image/upload/v1234/hero.jpg";

    private static final byte[] JPEG_BYTES = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    private static final String DEFAULT_COLLECTION_LABEL = "Coleção 01 · Estado líquido";
    private static final String DEFAULT_TITLE = "Prata em movimento.";
    private static final String DEFAULT_SUBTITLE =
            "Formas livres, brilho intenso e peças que acompanham cada versão de você.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HeroConfigRepository heroConfigRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private ImageStorageService imageStorageService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private ResultActions resultActions;
    private String adminToken;
    private String customerToken;

    @Dado("que existe uma configuração padrão do banner da home")
    public void queExisteUmaConfiguracaoPadraoDoBannerDaHome() {
        heroConfigRepository.deleteAll();
        heroConfigRepository.save(HeroConfig.builder()
                .collectionLabel(DEFAULT_COLLECTION_LABEL)
                .title(DEFAULT_TITLE)
                .subtitle(DEFAULT_SUBTITLE)
                .imageUrl(null)
                .updatedAt(LocalDateTime.now())
                .build());
    }

    @E("que estou autenticado na vitrine como administrador")
    public void queEstouAutenticadoNaVitrineComoAdministrador() {
        User admin = userRepository.save(User.builder()
                .name("Admin Vitrine")
                .email("admin-vitrine-" + System.nanoTime() + "@marejoias.com")
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(Role.ADMIN)
                .build());

        adminToken = tokenService.generateToken(admin);
    }

    @E("que estou autenticado na vitrine como cliente comum")
    public void queEstouAutenticadoNaVitrineComoClienteComum() {
        User customer = userRepository.save(User.builder()
                .name("Cliente Vitrine")
                .email("cliente-vitrine-" + System.nanoTime() + "@marejoias.com")
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(Role.CUSTOMER)
                .build());

        customerToken = tokenService.generateToken(customer);
    }

    @Quando("um visitante consultar o banner público da home")
    public void umVisitanteConsultarOBannerPublicoDaHome() throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/storefront/hero")
                .contentType(MediaType.APPLICATION_JSON));
    }

    @Quando("eu atualizar o banner com a coleção {string}, o título {string} e o subtítulo {string}")
    public void euAtualizarOBannerComAColecaoOTituloESubtitulo(String collectionLabel, String title, String subtitle)
            throws Exception {
        resultActions = mockMvc.perform(put("/api/v1/admin/storefront/hero")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(heroBody(collectionLabel, title, subtitle)));
    }

    @Quando("eu tentar atualizar o banner como cliente comum")
    public void euTentarAtualizarOBannerComoClienteComum() throws Exception {
        resultActions = mockMvc.perform(put("/api/v1/admin/storefront/hero")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(heroBody("Coleção bloqueada", "Título bloqueado", "Subtítulo bloqueado")));
    }

    @Quando("um visitante anónimo tentar atualizar o banner")
    public void umVisitanteAnonimoTentarAtualizarOBanner() throws Exception {
        resultActions = mockMvc.perform(put("/api/v1/admin/storefront/hero")
                .contentType(MediaType.APPLICATION_JSON)
                .content(heroBody("Coleção bloqueada", "Título bloqueado", "Subtítulo bloqueado")));
    }

    @Quando("eu enviar uma imagem de fundo válida para o banner")
    public void euEnviarUmaImagemDeFundoValidaParaOBanner() throws Exception {
        when(imageStorageService.uploadImage(any())).thenReturn(HERO_IMAGE_URL);

        MockMultipartFile file = new MockMultipartFile("file", "hero.jpg", "image/jpeg", JPEG_BYTES);

        resultActions = mockMvc.perform(multipart("/api/v1/admin/storefront/hero/image")
                .file(file)
                .header("Authorization", "Bearer " + adminToken));
    }

    @Quando("eu enviar um arquivo {string} inválido como imagem do banner")
    public void euEnviarUmArquivoInvalidoComoImagemDoBanner(String contentType) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "arquivo-invalido",
                contentType,
                "<html>conteudo-invalido</html>".getBytes());

        resultActions = mockMvc.perform(multipart("/api/v1/admin/storefront/hero/image")
                .file(file)
                .header("Authorization", "Bearer " + adminToken));
    }

    @Então("a API da vitrine deve retornar o status HTTP {int}")
    public void aApiDaVitrineDeveRetornarOStatusHttp(int statusEsperado) throws Exception {
        resultActions.andExpect(status().is(statusEsperado));
    }

    @E("o banner retornado deve ter a coleção {string} e o título {string}")
    public void oBannerRetornadoDeveTerAColecaoEOTitulo(String collectionLabel, String title) throws Exception {
        resultActions
                .andExpect(jsonPath("$.collectionLabel").value(collectionLabel))
                .andExpect(jsonPath("$.title").value(title));
    }

    @E("a resposta do banner deve conter a coleção {string} e o título {string}")
    public void aRespostaDoBannerDeveConterAColecaoEOTitulo(String collectionLabel, String title) throws Exception {
        resultActions
                .andExpect(jsonPath("$.collectionLabel").value(collectionLabel))
                .andExpect(jsonPath("$.title").value(title));
    }

    @E("o banner na base de dados deve ter o título {string}")
    public void oBannerNaBaseDeDadosDeveTerOTitulo(String title) {
        HeroConfig heroConfig = heroConfigRepository.findFirstByOrderByIdAsc().orElseThrow();
        assertEquals(title, heroConfig.getTitle());
    }

    @Então("a API da vitrine deve recusar a operação com o status HTTP {int}")
    public void aApiDaVitrineDeveRecusarAOperacaoComOStatusHttp(int statusEsperado) throws Exception {
        resultActions.andExpect(status().is(statusEsperado));
    }

    @E("o banner na base de dados deve ter a imagem {string}")
    public void oBannerNaBaseDeDadosDeveTerAImagem(String imageUrl) {
        HeroConfig heroConfig = heroConfigRepository.findFirstByOrderByIdAsc().orElseThrow();
        assertEquals(imageUrl, heroConfig.getImageUrl());
    }

    @E("a API da vitrine deve retornar a mensagem {string}")
    public void aApiDaVitrineDeveRetornarAMensagem(String message) throws Exception {
        resultActions.andExpect(jsonPath("$.message").value(message));
    }

    private String heroBody(String collectionLabel, String title, String subtitle) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("collectionLabel", collectionLabel);
        body.put("title", title);
        body.put("subtitle", subtitle);
        return objectMapper.writeValueAsString(body);
    }
}
