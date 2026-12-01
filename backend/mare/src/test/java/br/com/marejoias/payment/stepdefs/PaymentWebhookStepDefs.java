package br.com.marejoias.payment.stepdefs;

import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.payment.controller.dto.MercadoPagoPaymentDetails;
import br.com.marejoias.payment.service.MercadoPagoPaymentService;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class PaymentWebhookStepDefs {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MercadoPagoPaymentService mercadoPagoPaymentService;

    @Value("${mercadopago.webhook-secret}")
    private String webhookSecret;

    private ResultActions resultActions;
    private UUID currentOrderId;
    private String currentDataId;

    @Dado("que existe um pedido com o status {string}")
    public void que_existe_um_pedido_com_o_status(String statusPedido) {
        // Criamos um User falso (com e-mail e CPF dinâmicos para evitar conflitos de unique constraint)
        User usuarioFalso = User.builder()
                .name("Cliente Falso")
                .email("falso_" + System.currentTimeMillis() + "@teste.com")
                .cpf("000" + (System.currentTimeMillis() % 100000000))
                .passwordHash("senha123")
                .role(Role.CUSTOMER)
                .build();
        usuarioFalso = userRepository.save(usuarioFalso);

        // Criamos o pedido direto no banco associado ao User convertendo a String para Enum
        Order pedido = Order.builder()
                .user(usuarioFalso)
                .status(OrderStatus.valueOf(statusPedido))
                .totalAmountCents(10000)
                .shippingFeeCents(0)
                .shippingAddress("Rua Teste")
                .build();

        pedido = orderRepository.save(pedido);
        this.currentOrderId = pedido.getId();
        this.currentDataId = String.valueOf(System.currentTimeMillis());
    }

    @Dado("que não existe nenhum pedido com o ID informado")
    public void que_nao_existe_nenhum_pedido_com_o_id_informado() {
        this.currentOrderId = UUID.randomUUID(); // Um ID que com certeza não está no banco
        this.currentDataId = String.valueOf(System.currentTimeMillis());
    }

    @Quando("o gateway enviar um webhook de pagamento com o status {string} para este pedido")
    public void o_gateway_enviar_um_webhook_de_pagamento_com_o_status_para_este_pedido(String statusPagamento) throws Exception {
        // A API do Mercado Pago é simulada: devolve o pedido atual e o status solicitado pelo cenário
        when(mercadoPagoPaymentService.getPaymentDetails(anyLong()))
                .thenAnswer(invocation -> new MercadoPagoPaymentDetails(
                        String.valueOf(invocation.getArgument(0, Long.class)),
                        currentOrderId,
                        statusPagamento));

        String requestId = "req-" + UUID.randomUUID();
        String ts = String.valueOf(System.currentTimeMillis() / 1000);
        String signature = "ts=" + ts + ",v1=" + calculateSignature(currentDataId, requestId, ts);

        resultActions = mockMvc.perform(post("/api/v1/payments/webhook")
                .header("x-signature", signature)
                .header("x-request-id", requestId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(buildPayload(currentDataId)));
    }

    @Quando("o gateway enviar um webhook de pagamento com o status {string} para um pedido inexistente")
    public void o_gateway_enviar_um_webhook_de_pagamento_com_o_status_para_um_pedido_inexistente(String statusPagamento) throws Exception {
        o_gateway_enviar_um_webhook_de_pagamento_com_o_status_para_este_pedido(statusPagamento);
    }

    @Quando("o gateway enviar um webhook de pagamento com assinatura inválida")
    public void o_gateway_enviar_um_webhook_de_pagamento_com_assinatura_invalida() throws Exception {
        resultActions = mockMvc.perform(post("/api/v1/payments/webhook")
                .header("x-signature", "ts=1704908010,v1=assinatura-invalida")
                .header("x-request-id", "req-invalido")
                .contentType(MediaType.APPLICATION_JSON)
                .content(buildPayload(currentDataId)));
    }

    @Então("a API de pagamentos deve retornar o status HTTP {int}")
    public void a_api_de_pagamentos_deve_retornar_o_status_http(Integer statusCode) throws Exception {
        resultActions.andExpect(status().is(statusCode));
    }

    @Então("o status do pedido na base de dados deve ser atualizado para {string}")
    public void o_status_do_pedido_na_base_de_dados_deve_ser_atualizado_para(String statusEsperado) {
        // Este step é compartilhado com outras features (ex.: checkout/order_history.feature).
        // Quando currentOrderId não foi definido por um "Dado" deste próprio arquivo,
        // cai para o pedido mais recentemente criado.
        UUID orderId = currentOrderId != null ? currentOrderId : orderRepository.findTopByOrderByCreatedAtDesc().getId();

        Order pedidoAtualizado = orderRepository.findById(orderId).orElseThrow();
        // A comparação agora ocorre entre Enums
        assertEquals(OrderStatus.valueOf(statusEsperado), pedidoAtualizado.getStatus());
    }

    @Então("o pagamento do pedido deve ter sido registado na base de dados")
    public void o_pagamento_do_pedido_deve_ter_sido_registado_na_base_de_dados() {
        Order pedido = orderRepository.findById(currentOrderId).orElseThrow();
        assertNotNull(pedido.getPaymentGatewayId());
    }

    @Então("a API de pagamentos deve recusar a operação")
    public void a_api_de_pagamentos_deve_recusar_a_operacao() {
        // Validação tratada no passo do código HTTP
    }

    @Então("a API de pagamentos deve retornar uma mensagem de erro informando {string}")
    public void a_api_de_pagamentos_deve_retornar_uma_mensagem_de_erro_informando(String mensagemEsperada) throws Exception {
        resultActions.andExpect(jsonPath("$.message").value(mensagemEsperada));
    }

    private String buildPayload(String dataId) {
        return String.format("""
                {
                  "id": %s,
                  "type": "payment",
                  "action": "payment.updated",
                  "data": { "id": "%s" }
                }
                """, dataId, dataId);
    }

    private String calculateSignature(String dataId, String requestId, String ts) throws Exception {
        String manifest = "id:" + dataId.toLowerCase(Locale.ROOT)
                + ";request-id:" + requestId
                + ";ts:" + ts
                + ";";

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        byte[] hash = mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
