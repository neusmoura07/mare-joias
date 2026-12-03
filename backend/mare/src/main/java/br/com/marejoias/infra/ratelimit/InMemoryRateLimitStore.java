package br.com.marejoias.infra.ratelimit;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Implementação em memória do {@link RateLimitStore}, com janela fixa por chave.
 *
 * <p>Protege contra crescimento ilimitado do mapa removendo janelas expiradas e
 * aplicando um teto de chaves rastreadas (a chave mais antiga é descartada
 * quando o teto é atingido).</p>
 */
@Component
public class InMemoryRateLimitStore implements RateLimitStore {

    static final int DEFAULT_MAX_KEYS = 10_000;

    private final int maxKeys;
    private final LongSupplier clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public InMemoryRateLimitStore() {
        this(DEFAULT_MAX_KEYS, System::currentTimeMillis);
    }

    InMemoryRateLimitStore(int maxKeys, LongSupplier clock) {
        if (maxKeys <= 0) {
            throw new IllegalArgumentException("maxKeys deve ser positivo");
        }
        this.maxKeys = maxKeys;
        this.clock = clock != null ? clock : System::currentTimeMillis;
    }

    @Override
    public synchronized boolean tryAcquire(String key, int limit, long windowMillis) {
        long now = clock.getAsLong();
        removeExpiredWindows(now, windowMillis);

        Window window = windows.get(key);
        if (window == null || now - window.startedAt >= windowMillis) {
            evictOldestIfFull();
            window = new Window(now);
            windows.put(key, window);
        }

        if (window.count >= limit) {
            return false;
        }
        window.count++;
        return true;
    }

    @Override
    public synchronized void reset() {
        windows.clear();
    }

    @Override
    public synchronized int trackedKeys() {
        return windows.size();
    }

    private void removeExpiredWindows(long now, long windowMillis) {
        windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt >= windowMillis);
    }

    private void evictOldestIfFull() {
        if (windows.size() < maxKeys) {
            return;
        }

        String oldestKey = null;
        long oldestStartedAt = Long.MAX_VALUE;
        for (Map.Entry<String, Window> entry : windows.entrySet()) {
            if (entry.getValue().startedAt < oldestStartedAt) {
                oldestStartedAt = entry.getValue().startedAt;
                oldestKey = entry.getKey();
            }
        }
        if (oldestKey != null) {
            windows.remove(oldestKey);
        }
    }

    private static final class Window {
        private final long startedAt;
        private int count;

        private Window(long startedAt) {
            this.startedAt = startedAt;
        }
    }
}
