package br.com.marejoias.shipping.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Consulta o CEP no ViaCEP com fallback automático para a BrasilAPI, timeout de 5s
 * e cache em memória apenas para resultados válidos (nunca cacheia falhas transitórias).
 *
 * <p>O CEP é estritamente normalizado para 8 dígitos numéricos antes de montar
 * qualquer URL fixa HTTPS (prevenção contra SSRF).</p>
 */
@Service
public class ViaCepLookupService implements ZipCodeLookupService {

    private static final Logger log = LoggerFactory.getLogger(ViaCepLookupService.class);

    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);
    private static final String VIA_CEP_URL = "https://viacep.com.br/ws/%s/json/";
    private static final String BRASIL_API_URL = "https://brasilapi.com.br/api/cep/v1/%s";
    private static final String USER_AGENT = "MareJoias/1.0";

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Map<String, ZipCodeAddress> cache = new ConcurrentHashMap<>();

    public ViaCepLookupService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public Optional<ZipCodeAddress> lookup(String zipCode) {
        String normalized = normalizeZipCode(zipCode);
        if (normalized == null) {
            return Optional.empty();
        }

        ZipCodeAddress cached = cache.get(normalized);
        if (cached != null) {
            return Optional.of(cached);
        }

        Optional<ZipCodeAddress> resolved = fetchFromViaCep(normalized)
                .or(() -> fetchFromBrasilApi(normalized));

        // Nunca cacheia Optional.empty() para evitar envenenamento por falha/timeout transitório
        resolved.ifPresent(address -> cache.put(normalized, address));
        return resolved;
    }

    protected Optional<ZipCodeAddress> fetchFromViaCep(String zipCode) {
        try {
            HttpResponse<String> response = sendGet(String.format(VIA_CEP_URL, zipCode));
            if (response.statusCode() != 200) {
                log.warn("ViaCEP retornou status não-200. zipCode={} status={}", zipCode, response.statusCode());
                return Optional.empty();
            }

            JsonNode body = objectMapper.readTree(response.body());
            if (body.path("erro").asBoolean(false)) {
                return Optional.empty();
            }

            return parseAddress(body.path("localidade").asText(null), body.path("uf").asText(null));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Consulta de CEP interrompida no ViaCEP. zipCode={}", zipCode);
            return Optional.empty();
        } catch (Exception e) {
            log.warn("Falha ao consultar o CEP no ViaCEP. zipCode={} cause={}", zipCode, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    protected Optional<ZipCodeAddress> fetchFromBrasilApi(String zipCode) {
        try {
            HttpResponse<String> response = sendGet(String.format(BRASIL_API_URL, zipCode));
            if (response.statusCode() != 200) {
                log.warn("BrasilAPI retornou status não-200. zipCode={} status={}", zipCode, response.statusCode());
                return Optional.empty();
            }

            JsonNode body = objectMapper.readTree(response.body());
            return parseAddress(body.path("city").asText(null), body.path("state").asText(null));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Consulta de CEP interrompida na BrasilAPI. zipCode={}", zipCode);
            return Optional.empty();
        } catch (Exception e) {
            log.warn("Falha ao consultar o CEP na BrasilAPI. zipCode={} cause={}", zipCode, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private HttpResponse<String> sendGet(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();

        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private Optional<ZipCodeAddress> parseAddress(String cityName, String state) {
        if (cityName == null || cityName.isBlank() || state == null || state.trim().length() != 2) {
            return Optional.empty();
        }
        return Optional.of(new ZipCodeAddress(cityName.trim(), state.trim().toUpperCase(Locale.ROOT)));
    }

    private String normalizeZipCode(String zipCode) {
        if (zipCode == null) {
            return null;
        }
        String digits = zipCode.replaceAll("\\D", "");
        return digits.length() == 8 ? digits : null;
    }
}
