package br.com.marejoias.infra.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitFilterTest {

    private static final String ENDPOINT = "/api/v1/products";

    private RateLimitFilter filter(int limit, boolean trustProxyHeaders, String trustedProxies) {
        RateLimitService service = new RateLimitService(limit, new InMemoryRateLimitStore());
        return new RateLimitFilter(service, new ClientIpResolver(trustProxyHeaders, trustedProxies), new ObjectMapper());
    }

    private MockHttpServletResponse perform(RateLimitFilter filter, String remoteAddr, String forwardedFor)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", ENDPOINT);
        request.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    @DisplayName("Deve permitir requisições dentro do limite e bloquear com 429 + Retry-After ao exceder")
    void shouldBlockAfterLimitAndReturnRetryAfter() throws Exception {
        RateLimitFilter filter = filter(1, false, "");

        assertEquals(200, perform(filter, "10.0.0.1", null).getStatus());

        MockHttpServletResponse blocked = perform(filter, "10.0.0.1", null);

        assertEquals(429, blocked.getStatus());
        assertEquals("60", blocked.getHeader("Retry-After"));
        assertTrue(blocked.getContentAsString().contains("Limite de requisições excedido"));
    }

    @Test
    @DisplayName("Deve ignorar X-Forwarded-For quando trust-proxy-headers=false")
    void shouldIgnoreForwardedForWhenTrustProxyHeadersIsDisabled() throws Exception {
        RateLimitFilter filter = filter(1, false, "");

        assertEquals(200, perform(filter, "10.0.0.1", "1.1.1.1").getStatus());
        assertEquals(429, perform(filter, "10.0.0.1", "2.2.2.2").getStatus(),
                "Forjar X-Forwarded-For não pode criar uma nova janela de rate limit");
    }

    @Test
    @DisplayName("Deve ignorar X-Forwarded-For quando o remoteAddr não é um proxy confiável")
    void shouldIgnoreForwardedForWhenRemoteIsNotTrustedProxy() throws Exception {
        RateLimitFilter filter = filter(1, true, "192.168.1.10");

        assertEquals(200, perform(filter, "10.0.0.1", "1.1.1.1").getStatus());
        assertEquals(429, perform(filter, "10.0.0.1", "2.2.2.2").getStatus());
    }

    @Test
    @DisplayName("Deve ignorar X-Forwarded-For quando trust está ligado mas a lista de proxies está vazia")
    void shouldIgnoreForwardedForWhenTrustedProxiesIsEmpty() throws Exception {
        RateLimitFilter filter = filter(1, true, "");

        assertEquals(200, perform(filter, "10.0.0.1", "1.1.1.1").getStatus());
        assertEquals(429, perform(filter, "10.0.0.1", "2.2.2.2").getStatus());
    }

    @Test
    @DisplayName("Deve respeitar X-Forwarded-For quando trust=true e o remoteAddr é um proxy confiável")
    void shouldRespectForwardedForWhenRemoteIsTrustedProxy() throws Exception {
        RateLimitFilter filter = filter(1, true, "10.0.0.1");

        assertEquals(200, perform(filter, "10.0.0.1", "1.1.1.1").getStatus());
        assertEquals(200, perform(filter, "10.0.0.1", "2.2.2.2").getStatus());
        assertEquals(429, perform(filter, "10.0.0.1", "1.1.1.1").getStatus());
    }

    @Test
    @DisplayName("Deve fazer fallback para o remoteAddr quando o X-Forwarded-For é malformado")
    void shouldFallbackToRemoteAddrWhenForwardedForIsMalformed() throws Exception {
        RateLimitFilter filter = filter(1, true, "10.0.0.1");

        assertEquals(200, perform(filter, "10.0.0.1", "not-an-ip").getStatus());
        assertEquals(429, perform(filter, "10.0.0.1", "not-an-ip").getStatus());
    }

    @Test
    @DisplayName("O resolvedor deve usar o primeiro IP válido da cadeia X-Forwarded-For")
    void resolverShouldUseFirstValidIpFromForwardedChain() {
        ClientIpResolver resolver = new ClientIpResolver(true, "10.0.0.1");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", ENDPOINT);
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "garbage, 203.0.113.7, 203.0.113.8");

        assertEquals("203.0.113.7", resolver.resolve(request));
    }

    @Test
    @DisplayName("O resolvedor deve rejeitar X-Forwarded-For excessivamente longo")
    void resolverShouldRejectOverlongForwardedFor() {
        ClientIpResolver resolver = new ClientIpResolver(true, "10.0.0.1");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", ENDPOINT);
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "1.1.1.1".repeat(500));

        assertEquals("10.0.0.1", resolver.resolve(request));
    }

    @Test
    @DisplayName("O resolvedor deve rejeitar IPs IPv4 com octetos fora do intervalo")
    void resolverShouldRejectInvalidIpv4Octets() {
        ClientIpResolver resolver = new ClientIpResolver(true, "10.0.0.1");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", ENDPOINT);
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "999.1.1.1");

        assertEquals("10.0.0.1", resolver.resolve(request));
    }
}
