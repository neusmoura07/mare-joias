package br.com.marejoias.payment.controller;

import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import br.com.marejoias.payment.controller.dto.OrderPaymentSyncDTO;
import br.com.marejoias.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@AutoConfigureMockMvc(addFilters = false) // Desliga a segurança apenas para focar no teste unitário do Controller
public class PaymentControllerTest {

    private static final String SIGNATURE = "ts=1704908010,v1=assinatura-valida";
    private static final String REQUEST_ID = "req-123";
    private static final String DATA_ID = "12345";

    private static final String PAYLOAD = """
            {
              "id": 12345,
              "type": "payment",
              "action": "payment.updated",
              "data": { "id": "12345" }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PaymentService paymentService;

    @MockBean
    private TokenService tokenService;

    @MockBean
    private UserRepository userRepository;

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder webhookRequest() {
        return post("/api/v1/payments/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("x-signature", SIGNATURE)
                .header("x-request-id", REQUEST_ID)
                .content(PAYLOAD);
    }

    @Test
    void shouldReturn200WhenPaymentIsProcessedSuccessfully() throws Exception {
        doNothing().when(paymentService).processWebhook(any(), any(), any(), any());

        mockMvc.perform(webhookRequest())
                .andExpect(status().isOk());

        verify(paymentService, times(1))
                .processWebhook(eq(SIGNATURE), eq(REQUEST_ID), eq(DATA_ID), eq("payment"));
    }

    @Test
    void shouldReturn401WhenSignatureIsInvalid() throws Exception {
        doThrow(new SecurityException("Assinatura do webhook inválida"))
                .when(paymentService).processWebhook(any(), any(), any(), any());

        mockMvc.perform(webhookRequest())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Assinatura do webhook inválida"));
    }

    @Test
    void shouldReturn400WhenPaymentIdIsNotNumeric() throws Exception {
        doThrow(new NumberFormatException("ID de pagamento inválido"))
                .when(paymentService).processWebhook(any(), any(), any(), any());

        mockMvc.perform(webhookRequest())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("ID de pagamento inválido"));
    }

    @Test
    void shouldReturn404WhenOrderIsNotFound() throws Exception {
        doThrow(new IllegalArgumentException("Pedido não encontrado"))
                .when(paymentService).processWebhook(any(), any(), any(), any());

        mockMvc.perform(webhookRequest())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Pedido não encontrado"));
    }

    @Test
    void shouldReturn422WhenOrderIsAlreadyPaid() throws Exception {
        doThrow(new IllegalStateException("Este pedido já foi pago anteriormente"))
                .when(paymentService).processWebhook(any(), any(), any(), any());

        mockMvc.perform(webhookRequest())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Este pedido já foi pago anteriormente"));
    }

    @Test
    void shouldAcceptStringEventIdInWebhookPayload() throws Exception {
        doNothing().when(paymentService).processWebhook(any(), any(), any(), any());

        String payloadWithStringId = """
                {
                  "id": "evt-abc-123",
                  "type": "payment",
                  "action": "payment.updated",
                  "data": { "id": "12345" }
                }
                """;

        mockMvc.perform(post("/api/v1/payments/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("x-signature", SIGNATURE)
                        .header("x-request-id", REQUEST_ID)
                        .content(payloadWithStringId))
                .andExpect(status().isOk());

        verify(paymentService, times(1))
                .processWebhook(eq(SIGNATURE), eq(REQUEST_ID), eq(DATA_ID), eq("payment"));
    }

    @Test
    void shouldSyncOrderPaymentAndReturnDto() throws Exception {
        UUID orderId = UUID.randomUUID();
        when(paymentService.syncOrderPayment(eq(orderId), eq("12345"), any()))
                .thenReturn(new OrderPaymentSyncDTO(orderId, "PAID", "12345"));

        mockMvc.perform(post("/api/v1/payments/orders/{orderId}/sync", orderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentId\":\"12345\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId.toString()))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.paymentGatewayId").value("12345"));
    }
}
