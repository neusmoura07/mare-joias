package br.com.marejoias.coupon.stepdefs;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.coupon.domain.entity.Coupon;
import br.com.marejoias.coupon.domain.entity.DiscountType;
import br.com.marejoias.coupon.repository.CouponRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.E;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class CouponStepDefs {

    private static final String ADMIN_EMAIL = "admin-cupons@marejoias.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CouponRepository couponRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    private ResultActions resultActions;
    private String currentCustomerEmail;

    @Dado("que estou autenticado na API como administrador de cupons")
    public void queEstouAutenticadoNaApiComoAdministradorDeCupons() {
        this.currentCustomerEmail = null;
        buscarOuCriarUsuario(ADMIN_EMAIL, Role.ADMIN);
    }

    @Quando("eu criar um cupom via POST com código {string} tipo {string} valor {int} primeira compra e ativo")
    public void euCriarUmCupomViaPost(String codigo, String tipo, Integer valor) throws Exception {
        String body = """
                {
                  "code": "%s",
                  "discountType": "%s",
                  "discountValue": %d,
                  "firstPurchaseOnly": true,
                  "minOrderCents": 0,
                  "maxUses": 100,
                  "expiresAt": null,
                  "isActive": true
                }
                """.formatted(codigo, tipo, valor);

        resultActions = mockMvc.perform(post("/api/v1/admin/coupons")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .with(user(ADMIN_EMAIL).roles("ADMIN")));
    }

    @Então("a API de cupons deve retornar o status HTTP {int}")
    public void aApiDeCuponsDeveRetornarOStatusHttp(int statusEsperado) throws Exception {
        resultActions.andExpect(status().is(statusEsperado));
    }

    @E("a resposta do cupom deve conter o código {string} e tipo {string}")
    public void aRespostaDoCupomDeveConterCodigoETipo(String codigo, String tipo) throws Exception {
        resultActions.andExpect(jsonPath("$.code").value(codigo))
                .andExpect(jsonPath("$.discountType").value(tipo));
    }

    @Quando("eu listar os cupons via GET administrativo")
    public void euListarOsCuponsViaGetAdministrativo() throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/admin/coupons")
                .with(user(ADMIN_EMAIL).roles("ADMIN")));
    }

    @E("a lista de cupons deve conter o código {string}")
    public void aListaDeCuponsDeveConterOCodigo(String codigo) throws Exception {
        resultActions.andExpect(jsonPath("$[0].code").value(codigo));
    }

    @Dado("que estou autenticado na API de cupons como cliente comum {string}")
    public void queEstouAutenticadoNaApiDeCuponsComoClienteComum(String email) {
        this.currentCustomerEmail = email;
        buscarOuCriarUsuario(email, Role.CUSTOMER);
    }

    @Quando("eu tentar acessar a listagem administrativa de cupons")
    public void euTentarAcessarAListagemAdministrativaDeCupons() throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/admin/coupons")
                .with(user(currentCustomerEmail).roles("CUSTOMER")));
    }

    @Dado("que existe um cupom {string} do tipo {string} com valor {int} válido apenas para a primeira compra")
    public void queExisteUmCupomValidoApenasParaPrimeiraCompra(String codigo, String tipo, Integer valor) {
        couponRepository.save(Coupon.builder()
                .code(codigo)
                .discountType(DiscountType.valueOf(tipo))
                .discountValue(valor)
                .firstPurchaseOnly(true)
                .minOrderCents(0)
                .maxUses(100)
                .currentUses(0)
                .isActive(true)
                .build());
    }

    @E("que estou autenticado na API de cupons como cliente {string} sem pedidos anteriores")
    public void queEstouAutenticadoNaApiDeCuponsComoClienteSemPedidos(String email) {
        this.currentCustomerEmail = email;
        buscarOuCriarUsuario(email, Role.CUSTOMER);
    }

    @E("que estou autenticado na API de cupons como cliente {string} com um pedido anterior não cancelado")
    public void queEstouAutenticadoNaApiDeCuponsComoClienteComPedidoAnterior(String email) {
        this.currentCustomerEmail = email;
        User cliente = buscarOuCriarUsuario(email, Role.CUSTOMER);

        orderRepository.save(Order.builder()
                .user(cliente)
                .status(OrderStatus.PAID)
                .totalAmountCents(10000)
                .shippingFeeCents(0)
                .shippingAddress("Rua Pedido Anterior, 10")
                .build());
    }

    @Quando("eu validar o cupom {string} para um subtotal de {int} centavos")
    public void euValidarOCupomParaUmSubtotalDeCentavos(String codigo, Integer subtotalCents) throws Exception {
        resultActions = mockMvc.perform(get("/api/v1/coupons/validate")
                .param("code", codigo)
                .param("subtotalCents", String.valueOf(subtotalCents))
                .with(user(currentCustomerEmail).roles("CUSTOMER")));
    }

    @E("a resposta da validação de cupom deve indicar desconto de {int} centavos")
    public void aRespostaDaValidacaoDeveIndicarDescontoDeCentavos(Integer discountCents) throws Exception {
        resultActions.andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.discountCents").value(discountCents));
    }

    @E("a resposta da validação de cupom deve conter a mensagem {string}")
    public void aRespostaDaValidacaoDeveConterAMensagem(String mensagem) throws Exception {
        resultActions.andExpect(jsonPath("$.message").value(mensagem));
    }

    private User buscarOuCriarUsuario(String email, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                .name("Usuário " + email)
                .email(email)
                .passwordHash("$2a$10$abcdefghijklmnopqrstuv")
                .role(role)
                .build()));
    }
}
