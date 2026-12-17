package br.com.marejoias.payment.stepdefs;

import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductRepository;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import br.com.marejoias.notification.service.EmailSender;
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
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class PaymentWebhookStepDefs {

    private static final int DEFAULT_TOTAL_CENTS = 10000;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductSizeRepository productSizeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private MercadoPagoPaymentService mercadoPagoPaymentService;

    @Autowired
    private EmailSender emailSender;

    @Value("${mercadopago.webhook-secret}")
    private String webhookSecret;

    private ResultActions resultActions;
    private UUID currentOrderId;
    private User currentOwner;
    private UUID currentSizeId;
    private String currentDataId;
    private int currentTotalCents = DEFAULT_TOTAL_CENTS;

    @Dado("que existe um pedido com o status {string}")
    public void que_existe_um_pedido_com_o_status(String statusPedido) {
        criarPedido(statusPedido, DEFAULT_TOTAL_CENTS, 0);
    }

    @Dado("que existe um pedido com o status {string} no valor total de {int} centavos incluindo frete de {int} centavos")
    public void que_existe_um_pedido_com_o_status_no_valor_total_incluindo_frete(
            String statusPedido, Integer totalCents, Integer shippingCents) {
        criarPedido(statusPedido, totalCents, shippingCents);
    }

    private void criarPedido(String statusPedido, int totalCents, int shippingCents) {
        // Criamos um User falso (com e-mail e CPF dinâmicos para evitar conflitos de unique constraint)
        long unique = System.nanoTime();
        User usuarioFalso = User.builder()
                .name("Cliente Falso")
                .email("falso_" + unique + "@teste.com")
                .cpf(String.format("%011d", Math.abs(unique % 100_000_000_000L)))
                .passwordHash("senha123")
                .role(Role.CUSTOMER)
                .build();
        usuarioFalso = userRepository.save(usuarioFalso);

        // Criamos o pedido direto no banco associado ao User convertendo a String para Enum
        Order pedido = Order.builder()
                .user(usuarioFalso)
                .status(OrderStatus.valueOf(statusPedido))
                .totalAmountCents(totalCents)
                .shippingFeeCents(shippingCents)
                .shippingAddress("Rua Teste")
                .build();

        pedido = orderRepository.save(pedido);
        this.currentOrderId = pedido.getId();
        this.currentOwner = usuarioFalso;
        this.currentSizeId = null;
        this.currentTotalCents = totalCents;
        this.currentDataId = String.valueOf(System.currentTimeMillis());
    }

    @Dado("que o pedido inclui {int} unidades do produto {string} no tamanho {string} com {int} unidades em estoque")
    public void que_o_pedido_inclui_unidades_do_produto_no_tamanho_com_unidades_em_estoque(
            Integer quantidade, String nomeProduto, String tamanho, Integer estoque) {

        long unique = System.currentTimeMillis();

        Product produto = productRepository.save(Product.builder()
                .name(nomeProduto)
                .slug(nomeProduto.toLowerCase(Locale.ROOT).replace(" ", "-") + "-" + unique)
                .sku("SKU-" + unique)
                .priceCents(5000)
                .stockQuantity(estoque)
                .isActive(true)
                .build());

        ProductSize tamanhoProduto = productSizeRepository.save(ProductSize.builder()
                .product(produto)
                .sizeName(tamanho)
                .stockQuantity(estoque)
                .build());

        Order pedido = orderRepository.findById(currentOrderId).orElseThrow();

        orderItemRepository.save(OrderItem.builder()
                .order(pedido)
                .product(produto)
                .size(tamanho)
                .quantity(quantidade)
                .productNameSnapshot(produto.getName())
                .unitPriceCentsSnapshot(produto.getPriceCents())
                .build());

        this.currentSizeId = tamanhoProduto.getId();
        this.currentTotalCents = quantidade * produto.getPriceCents();
    }

    @Dado("que não existe nenhum pedido com o ID informado")
    public void que_nao_existe_nenhum_pedido_com_o_id_informado() {
        this.currentOrderId = UUID.randomUUID(); // Um ID que com certeza não está no banco
        this.currentDataId = String.valueOf(System.currentTimeMillis());
    }

    @Quando("o gateway enviar um webhook de pagamento com o status {string} para este pedido")
    public void o_gateway_enviar_um_webhook_de_pagamento_com_o_status_para_este_pedido(String statusPagamento) throws Exception {
        enviarWebhook(statusPagamento, valorPadrao(), "BRL");
    }

    @Quando("o gateway enviar novamente um webhook de pagamento com o status {string} para este pedido")
    public void o_gateway_enviar_novamente_um_webhook_de_pagamento_com_o_status_para_este_pedido(String statusPagamento) throws Exception {
        enviarWebhook(statusPagamento, valorPadrao(), "BRL");
    }

    @Quando("o gateway enviar um webhook de pagamento com o status {string} e valor {string} para este pedido")
    public void o_gateway_enviar_um_webhook_de_pagamento_com_o_status_e_valor_para_este_pedido(
            String statusPagamento, String valor) throws Exception {
        enviarWebhook(statusPagamento, valor, "BRL");
    }

    @Quando("o gateway enviar um webhook de pagamento com o status {string} e moeda {string} para este pedido")
    public void o_gateway_enviar_um_webhook_de_pagamento_com_o_status_e_moeda_para_este_pedido(
            String statusPagamento, String moeda) throws Exception {
        enviarWebhook(statusPagamento, valorPadrao(), moeda);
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

    @Quando("o dono do pedido sincronizar o pagamento aprovado no valor {string}")
    public void o_dono_do_pedido_sincronizar_o_pagamento_aprovado_no_valor(String valor) throws Exception {
        when(mercadoPagoPaymentService.findLatestPaymentByExternalReference(any(UUID.class)))
                .thenReturn(Optional.of(new MercadoPagoPaymentDetails(
                        currentDataId,
                        currentOrderId,
                        "approved",
                        new BigDecimal(valor),
                        "BRL")));

        String token = tokenService.generateToken(currentOwner);
        resultActions = mockMvc.perform(post("/api/v1/payments/orders/{orderId}/sync", currentOrderId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"));
    }

    @Quando("outro cliente autenticado tentar sincronizar o pagamento deste pedido")
    public void outro_cliente_autenticado_tentar_sincronizar_o_pagamento_deste_pedido() throws Exception {
        long unique = System.nanoTime();
        User intruso = userRepository.save(User.builder()
                .name("Cliente Intruso")
                .email("intruso_" + unique + "@teste.com")
                .cpf(String.format("%011d", Math.abs(unique % 100_000_000_000L)))
                .passwordHash("senha123")
                .role(Role.CUSTOMER)
                .build());

        String token = tokenService.generateToken(intruso);
        resultActions = mockMvc.perform(post("/api/v1/payments/orders/{orderId}/sync", currentOrderId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"));
    }

    private void enviarWebhook(String statusPagamento, String valor, String moeda) throws Exception {
        // A API do Mercado Pago é simulada: devolve o pedido atual, o status e o valor/moeda do cenário
        when(mercadoPagoPaymentService.getPaymentDetails(anyLong()))
                .thenAnswer(invocation -> new MercadoPagoPaymentDetails(
                        String.valueOf(invocation.getArgument(0, Long.class)),
                        currentOrderId,
                        statusPagamento,
                        valor != null ? new BigDecimal(valor) : null,
                        moeda));

        String requestId = "req-" + UUID.randomUUID();
        String ts = String.valueOf(System.currentTimeMillis() / 1000);
        String signature = "ts=" + ts + ",v1=" + calculateSignature(currentDataId, requestId, ts);

        resultActions = mockMvc.perform(post("/api/v1/payments/webhook")
                .header("x-signature", signature)
                .header("x-request-id", requestId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(buildPayload(currentDataId)));
    }

    private String valorPadrao() {
        return BigDecimal.valueOf(currentTotalCents)
                .movePointLeft(2)
                .toPlainString();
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

    @Então("o estoque do produto {string} no tamanho {string} deve ser de {int} unidades")
    public void o_estoque_do_produto_no_tamanho_deve_ser_de_unidades(
            String nomeProduto, String tamanho, Integer estoqueEsperado) {
        assertNotNull(currentSizeId, "Nenhum ProductSize foi preparado no cenário atual");

        ProductSize productSize = productSizeRepository.findById(currentSizeId).orElseThrow();
        assertEquals(tamanho, productSize.getSizeName());
        assertEquals(estoqueEsperado, productSize.getStockQuantity());
    }

    @Então("o pagamento do pedido deve ter sido registado na base de dados")
    public void o_pagamento_do_pedido_deve_ter_sido_registado_na_base_de_dados() {
        Order pedido = orderRepository.findById(currentOrderId).orElseThrow();
        assertNotNull(pedido.getPaymentGatewayId());
    }

    @Então("uma notificação por e-mail de pagamento confirmado deve ter sido disparada para o cliente")
    public void uma_notificacao_por_email_de_pagamento_confirmado_deve_ter_sido_disparada_para_o_cliente() {
        verify(emailSender, atLeastOnce()).sendHtmlEmail(
                eq(currentOwner.getEmail()), anyString(), anyString(), anyString());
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
