package br.com.marejoias.infra.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Resolve o IP real do cliente de forma segura contra spoofing.
 *
 * <p>{@code X-Forwarded-For} só é considerado quando
 * {@code api.rate-limit.trust-proxy-headers=true} <strong>e</strong> o
 * {@code remoteAddr} pertence à lista de {@code trusted-proxies}. Caso
 * contrário, o valor de {@code request.getRemoteAddr()} é sempre usado.</p>
 */
@Component
public class ClientIpResolver {

    private static final int MAX_IP_LENGTH = 45;
    private static final int MAX_FORWARDED_FOR_LENGTH = 1_024;

    private static final Pattern IPV4_PATTERN = Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}$");
    private static final Pattern IPV6_CHARS_PATTERN = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final boolean trustProxyHeaders;
    private final Set<String> trustedProxies;

    public ClientIpResolver(
            @Value("${api.rate-limit.trust-proxy-headers:false}") boolean trustProxyHeaders,
            @Value("${api.rate-limit.trusted-proxies:}") String trustedProxies) {
        this.trustProxyHeaders = trustProxyHeaders;
        this.trustedProxies = parseTrustedProxies(trustedProxies);
    }

    public String resolve(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();

        if (!trustProxyHeaders || !trustedProxies.contains(remoteAddr)) {
            return remoteAddr;
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor == null || forwardedFor.isBlank()
                || forwardedFor.length() > MAX_FORWARDED_FOR_LENGTH) {
            return remoteAddr;
        }

        // Usa o primeiro IP válido da cadeia; valores malformados caem no fallback seguro.
        for (String candidate : forwardedFor.split(",")) {
            String trimmed = candidate.trim();
            if (isValidIp(trimmed)) {
                return trimmed;
            }
        }
        return remoteAddr;
    }

    private Set<String> parseTrustedProxies(String configured) {
        if (configured == null || configured.isBlank()) {
            return Set.of();
        }
        return new LinkedHashSet<>(Arrays.stream(configured.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList());
    }

    private boolean isValidIp(String value) {
        if (value == null || value.isEmpty() || value.length() > MAX_IP_LENGTH) {
            return false;
        }

        boolean ipv4 = IPV4_PATTERN.matcher(value).matches();
        boolean ipv6 = value.indexOf(':') >= 0 && IPV6_CHARS_PATTERN.matcher(value).matches();

        if (!ipv4 && !ipv6) {
            return false;
        }

        if (ipv4) {
            for (String part : value.split("\\.")) {
                if (Integer.parseInt(part) > 255) {
                    return false;
                }
            }
        }

        try {
            InetAddress.getByName(value);
            return true;
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
