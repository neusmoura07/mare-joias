package br.com.marejoias.infra.ratelimit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RateLimitService {

    static final long WINDOW_MILLIS = 60_000L;

    private final int defaultRequestsPerMinute;
    private final RateLimitStore rateLimitStore;
    private volatile int requestsPerMinute;

    public RateLimitService(
            @Value("${api.rate-limit.requests-per-minute}") int defaultRequestsPerMinute,
            RateLimitStore rateLimitStore) {
        this.defaultRequestsPerMinute = defaultRequestsPerMinute;
        this.requestsPerMinute = defaultRequestsPerMinute;
        this.rateLimitStore = rateLimitStore;
    }

    public boolean tryAcquire(String ip) {
        return rateLimitStore.tryAcquire(ip, requestsPerMinute, WINDOW_MILLIS);
    }

    public synchronized void setRequestsPerMinute(int requestsPerMinute) {
        this.requestsPerMinute = requestsPerMinute;
    }

    public synchronized void reset() {
        rateLimitStore.reset();
        this.requestsPerMinute = defaultRequestsPerMinute;
    }

    public int trackedKeys() {
        return rateLimitStore.trackedKeys();
    }
}
