package br.com.marejoias.infra.ratelimit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitServiceTest {

    @Test
    @DisplayName("Deve aceitar até o limite por IP e recusar a requisição seguinte")
    void shouldAllowUpToLimitAndRejectNext() {
        RateLimitService service = new RateLimitService(5, new InMemoryRateLimitStore());

        for (int i = 0; i < 5; i++) {
            assertTrue(service.tryAcquire("10.0.0.1"));
        }
        assertFalse(service.tryAcquire("10.0.0.1"));
    }

    @Test
    @DisplayName("Deve contar o limite separadamente para cada IP")
    void shouldTrackLimitPerIp() {
        RateLimitService service = new RateLimitService(1, new InMemoryRateLimitStore());

        assertTrue(service.tryAcquire("10.0.0.1"));
        assertFalse(service.tryAcquire("10.0.0.1"));
        assertTrue(service.tryAcquire("10.0.0.2"));
    }

    @Test
    @DisplayName("Deve restaurar o limite padrão ao resetar")
    void shouldRestoreDefaultLimitOnReset() {
        RateLimitService service = new RateLimitService(2, new InMemoryRateLimitStore());
        service.setRequestsPerMinute(1);
        assertTrue(service.tryAcquire("10.0.0.1"));
        assertFalse(service.tryAcquire("10.0.0.1"));

        service.reset();

        assertTrue(service.tryAcquire("10.0.0.1"));
        assertTrue(service.tryAcquire("10.0.0.1"));
        assertFalse(service.tryAcquire("10.0.0.1"));
    }

    @Test
    @DisplayName("O reset deve limpar as janelas rastreadas no store")
    void shouldClearTrackedKeysOnReset() {
        RateLimitService service = new RateLimitService(5, new InMemoryRateLimitStore());
        service.tryAcquire("10.0.0.1");
        service.tryAcquire("10.0.0.2");
        assertEquals(2, service.trackedKeys());

        service.reset();

        assertEquals(0, service.trackedKeys());
    }

    @Test
    @DisplayName("O store em memória deve remover janelas expiradas")
    void shouldRemoveExpiredWindows() {
        AtomicLong clock = new AtomicLong(1_000L);
        InMemoryRateLimitStore store = new InMemoryRateLimitStore(100, clock::get);

        assertTrue(store.tryAcquire("10.0.0.1", 1, 1_000L));
        assertEquals(1, store.trackedKeys());

        // Avança além da janela: a janela antiga é descartada e uma nova é criada
        clock.addAndGet(1_000L);
        assertTrue(store.tryAcquire("10.0.0.1", 1, 1_000L));
        assertEquals(1, store.trackedKeys());
    }

    @Test
    @DisplayName("O store em memória deve respeitar o teto de chaves rastreadas")
    void shouldCapTrackedKeys() {
        InMemoryRateLimitStore store = new InMemoryRateLimitStore(2, () -> 1_000L);

        assertTrue(store.tryAcquire("10.0.0.1", 5, 60_000L));
        assertTrue(store.tryAcquire("10.0.0.2", 5, 60_000L));
        assertTrue(store.tryAcquire("10.0.0.3", 5, 60_000L));

        assertTrue(store.trackedKeys() <= 2,
                "O mapa em memória não deve crescer além do teto configurado");
    }

    @Test
    @DisplayName("Deve recusar quando o limite for zero ou negativo")
    void shouldRejectWhenLimitIsNotPositive() {
        RateLimitService service = new RateLimitService(0, new InMemoryRateLimitStore());

        assertFalse(service.tryAcquire("10.0.0.1"));
    }
}
