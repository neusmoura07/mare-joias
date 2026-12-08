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
 * Consulta o CEP no ViaCEP com timeout curto e cache em memória por CEP.
 *
 * <p>Falhas de rede ou respostas inesperadas são tratadas como CEP não
 * encontrado, mantendo a cotação pública disponível mesmo quando o provedor
 * externo estiver fora do ar.</p>
 */
@Service
public class ViaCepLookupService implements ZipCodeLookupService {

    private static final Logger log = LoggerFactory.getLogger(ViaCepLookupService.class);

    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(2);
    private static final String VIA_CEP_URL = "https://viacep.com.br/ws/%s/json/";

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Map<String, Optional<ZipCodeAddress>> cache = new ConcurrentHashMap<>();

    public ViaCepLookupService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(REQUEST_TIMEOUT)
                .build();
    }

    @Override
    public Optional<ZipCodeAddress> lookup(String zipCode) {
        String normalized = normalizeZipCode(zipCode);
        if (normalized == null) {
            return Optional.empty();
        }

        return cache.computeIfAbsent(normalized, this::fetchFromViaCep);
    }

    private Optional<ZipCodeAddress> fetchFromViaCep(String zipCode) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(String.format(VIA_CEP_URL, zipCode)))
                    .timeout(REQUEST_TIMEOUT)
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                return Optional.empty();
            }

            JsonNode body = objectMapper.readTree(response.body());
            if (body.path("erro").asBoolean(false)) {
                return Optional.empty();
            }

            String cityName = body.path("localidade").asText(null);
            String state = body.path("uf").asText(null);

            if (cityName == null || cityName.isBlank() || state == null || state.length() != 2) {
                return Optional.empty();
            }

            return Optional.of(new ZipCodeAddress(cityName.trim(), state.trim().toUpperCase(Locale.ROOT)));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Consulta de CEP interrompida no ViaCEP. zipCode={}", zipCode);
            return Optional.empty();
        } catch (Exception e) {
            log.warn("Falha ao consultar o CEP no ViaCEP. zipCode={}", zipCode);
            return Optional.empty();
        }
    }

    private String normalizeZipCode(String zipCode) {
        if (zipCode == null) {
            return null;
        }
        String digits = zipCode.replaceAll("\\D", "");
        return digits.length() == 8 ? digits : null;
    }
}
