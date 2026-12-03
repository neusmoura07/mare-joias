package br.com.marejoias.infra.stepdefs;

import br.com.marejoias.bdd.HttpResponseContext;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import br.com.marejoias.infra.ratelimit.RateLimitService;
import io.cucumber.java.Before;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class SecurityPoliciesStepDefs {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private HttpResponseContext httpResponse;

    @Autowired
    private RateLimitService rateLimitService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private Environment environment;

    private String userToken;

    @Before
    public void restaurarPoliticasDeRateLimit() {
        rateLimitService.reset();
    }

    @Dado("que a API está configurada para aceitar a origem {string}")
    public void queAApiEstaConfiguradaParaAceitarAOrigem(String origem) {
    }

    @Quando("o navegador enviar uma requisição OPTIONS para {string} com o cabeçalho de origem {string}")
    public void oNavegadorEnviarUmaRequisicaoOptionsParaComOCabecalhoDeOrigem(String caminho, String origem) throws Exception {
        httpResponse.setResultActions(mockMvc.perform(options(caminho)
                .header("Origin", origem)
                .header("Access-Control-Request-Method", "GET")));
    }

    @Então("o sistema deve processar a requisição com sucesso")
    public void oSistemaDeveProcessarARequisicaoComSucesso() {
    }

    @E("o cabeçalho da resposta deve conter {string} igual a {string}")
    public void oCabecalhoDaRespostaDeveConterIgualA(String nomeCabecalho, String valorEsperado) throws Exception {
        httpResponse.getResultActions().andExpect(header().string(nomeCabecalho, valorEsperado));
    }

    @Dado("que o limite de taxa de requisições da API é configurado para {int} por minuto por IP")
    public void queOLimiteDeTaxaDaApiEConfiguradoPara(int requisicoesPorMinuto) {
        rateLimitService.setRequestsPerMinute(requisicoesPorMinuto);
    }

    @Dado("um determinado IP já enviou {int} requisições válidas no último minuto")
    public void umDeterminadoIpJaEnviouRequisicoesValidasNoUltimoMinuto(int quantidade) throws Exception {
        for (int i = 0; i < quantidade; i++) {
            mockMvc.perform(get("/api/v1/products")).andExpect(status().isOk());
        }
    }

    @Quando("esse mesmo IP enviar a 6ª requisição GET para {string}")
    public void esseMesmoIpEnviarA6Requisicao(String caminho) throws Exception {
        httpResponse.setResultActions(mockMvc.perform(get(caminho)));
    }

    @Quando("o cliente enviar uma requisição GET para {string} com o cabeçalho {string} igual a {string}")
    public void oClienteEnviarUmaRequisicaoGetComCabecalho(String caminho, String nomeCabecalho, String valor)
            throws Exception {
        httpResponse.setResultActions(mockMvc.perform(get(caminho)
                .header(nomeCabecalho, valor)));
    }

    @Então("o sistema deve interceptar e recusar a requisição")
    public void oSistemaDeveInterceptarERecusarARequisicao() {
    }

    @E("retornar o status HTTP {int} Too Many Requests")
    public void retornarOStatusHTTPTooManyRequests(int statusEsperado) throws Exception {
        httpResponse.getResultActions().andExpect(status().is(statusEsperado));
    }

    @Dado("que a aplicação está em execução com o perfil de testes")
    public void queAAplicacaoEstaEmExecucaoComOPerfilDeTestes() {
        for (String perfilAtivo : environment.getActiveProfiles()) {
            assertNotEquals("dev", perfilAtivo,
                    "O perfil dev não deve estar ativo na suíte de testes");
        }
    }

    @Então("o utilizador {string} não deve existir na base de dados")
    public void oUtilizadorNaoDeveExistirNaBaseDeDados(String email) {
        assertTrue(userRepository.findByEmail(email).isEmpty(),
                "O utilizador " + email + " não deve ser criado automaticamente fora do perfil dev");
    }

    @Dado("que não estou autenticado na API")
    public void queNaoEstouAutenticadoNaApi() {
        this.userToken = null;
    }

    @Dado("que estou autenticado na API com o papel {string}")
    public void queEstouAutenticadoNaApiComOPapel(String papel) {
        String email = "seguranca-" + papel.toLowerCase(Locale.ROOT) + "-" + System.currentTimeMillis() + "@marejoias.com";

        User utilizador = userRepository.save(User.builder()
                .name("Utilizador " + papel)
                .email(email)
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(Role.valueOf(papel))
                .build());

        this.userToken = tokenService.generateToken(utilizador);
    }

    @Quando("eu enviar uma requisição GET para {string} sem token")
    public void euEnviarUmaRequisicaoGetParaSemToken(String caminho) throws Exception {
        httpResponse.setResultActions(mockMvc.perform(get(caminho)));
    }

    @Quando("eu enviar uma requisição GET para {string} com o token do utilizador")
    public void euEnviarUmaRequisicaoGetParaComOTokenDoUtilizador(String caminho) throws Exception {
        httpResponse.setResultActions(mockMvc.perform(get(caminho)
                .header("Authorization", "Bearer " + userToken)));
    }

    @Então("a API de segurança deve retornar o status HTTP {int}")
    public void aApiDeSegurancaDeveRetornarOStatusHttp(int statusEsperado) throws Exception {
        httpResponse.getResultActions().andExpect(status().is(statusEsperado));
    }
}
