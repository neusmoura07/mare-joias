package br.com.marejoias.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrevoEmailSenderTest {

    @Test
    void shouldNoOpWhenApiKeyOrFromIsMissing() {
        AtomicInteger calls = new AtomicInteger(0);
        BrevoEmailSender sender = new BrevoEmailSender(new ObjectMapper(), "", "loja@mare.com", "Maré Joias") {
            @Override
            protected int dispatchRequest(String jsonBody) {
                calls.incrementAndGet();
                return 201;
            }
        };

        sender.sendHtmlEmail("cliente@teste.com", "Cliente", "Assunto", "<p>Olá</p>");
        assertEquals(0, calls.get());
    }

    @Test
    void shouldDispatchWhenConfigured() {
        AtomicInteger calls = new AtomicInteger(0);
        BrevoEmailSender sender = new BrevoEmailSender(new ObjectMapper(), "xkeysib-test", "loja@mare.com", "Maré Joias") {
            @Override
            protected int dispatchRequest(String jsonBody) {
                calls.incrementAndGet();
                return 201;
            }
        };

        sender.sendHtmlEmail("cliente@teste.com", "Cliente", "Assunto", "<p>Olá</p>");
        assertEquals(1, calls.get());
    }
}
