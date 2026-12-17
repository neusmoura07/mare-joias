package br.com.marejoias.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Implementação de envio transacional via API HTTP v3 da Brevo.
 *
 * <p>Falhas transitórias ou ausência de configuração (ambiente de desenvolvimento/testes)
 * são tratadas de forma fail-safe, sem interromper o fluxo de checkout, webhook ou painel admin.</p>
 */
@Service
public class BrevoEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(BrevoEmailSender.class);

    static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String apiKey;
    private final String fromEmail;
    private final String fromName;

    public BrevoEmailSender(
            ObjectMapper objectMapper,
            @Value("${api.email.brevo.api-key:}") String apiKey,
            @Value("${api.email.from:}") String fromEmail,
            @Value("${api.email.from-name:Maré Joias}") String fromName) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.fromEmail = fromEmail != null ? fromEmail.trim() : "";
        this.fromName = (fromName != null && !fromName.isBlank()) ? fromName.trim() : "Maré Joias";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .build();
    }

    @Override
    public void sendHtmlEmail(String toEmail, String toName, String subject, String htmlContent) {
        if (apiKey.isBlank() || fromEmail.isBlank()) {
            log.debug("Envio de e-mail ignorado: configuração Brevo (BREVO_API_KEY / EMAIL_FROM) não definida.");
            return;
        }

        if (toEmail == null || toEmail.isBlank()) {
            return;
        }

        try {
            Map<String, Object> sender = Map.of(
                    "name", fromName,
                    "email", fromEmail
            );

            Map<String, Object> recipient = new LinkedHashMap<>();
            recipient.put("email", toEmail.trim());
            if (toName != null && !toName.isBlank()) {
                recipient.put("name", toName.trim());
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sender", sender);
            payload.put("to", List.of(recipient));
            payload.put("subject", subject);
            payload.put("htmlContent", htmlContent);

            String jsonBody = objectMapper.writeValueAsString(payload);
            int statusCode = dispatchRequest(jsonBody);

            if (statusCode >= 400) {
                // Nunca logar apiKey, destinatário (PII) ou corpo bruto da resposta
                log.warn("Brevo rejeitou envio de e-mail. statusCode={}", statusCode);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Envio de e-mail via Brevo interrompido.");
        } catch (Exception e) {
            log.warn("Falha ao enviar e-mail via Brevo. cause={}", e.getClass().getSimpleName());
        }
    }

    protected int dispatchRequest(String jsonBody) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BREVO_API_URL))
                .timeout(REQUEST_TIMEOUT)
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .header("api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        return response.statusCode();
    }
}
