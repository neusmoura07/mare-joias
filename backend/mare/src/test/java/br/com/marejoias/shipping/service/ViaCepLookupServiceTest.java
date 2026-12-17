package br.com.marejoias.shipping.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViaCepLookupServiceTest {

    @Test
    void shouldFallbackToBrasilApiWhenViaCepFailsAndCacheOnlySuccess() {
        AtomicInteger viaCepCalls = new AtomicInteger(0);
        AtomicInteger brasilApiCalls = new AtomicInteger(0);

        ViaCepLookupService service = new ViaCepLookupService(new ObjectMapper()) {
            @Override
            protected Optional<ZipCodeAddress> fetchFromViaCep(String zipCode) {
                viaCepCalls.incrementAndGet();
                return Optional.empty();
            }

            @Override
            protected Optional<ZipCodeAddress> fetchFromBrasilApi(String zipCode) {
                if (brasilApiCalls.incrementAndGet() == 1) {
                    // Simula falha transitória na primeira tentativa
                    return Optional.empty();
                }
                return Optional.of(new ZipCodeAddress("Maceió", "AL"));
            }
        };

        // 1ª tentativa falha nos dois provedores -> não deve envenenar o cache
        assertTrue(service.lookup("57000-000").isEmpty());
        assertEquals(1, viaCepCalls.get());
        assertEquals(1, brasilApiCalls.get());

        // 2ª tentativa consulta novamente e resolve via BrasilAPI
        Optional<ZipCodeAddress> resolved = service.lookup("57000-000");
        assertTrue(resolved.isPresent());
        assertEquals("Maceió", resolved.get().cityName());
        assertEquals("AL", resolved.get().state());
        assertEquals(2, viaCepCalls.get());
        assertEquals(2, brasilApiCalls.get());

        // 3ª tentativa usa o cache positivo sem novas chamadas externas
        Optional<ZipCodeAddress> cached = service.lookup("57000000");
        assertTrue(cached.isPresent());
        assertEquals(2, viaCepCalls.get());
        assertEquals(2, brasilApiCalls.get());
    }

    @Test
    void shouldRejectInvalidZipCodeWithoutCallingExternalProviders() {
        AtomicInteger calls = new AtomicInteger(0);
        ViaCepLookupService service = new ViaCepLookupService(new ObjectMapper()) {
            @Override
            protected Optional<ZipCodeAddress> fetchFromViaCep(String zipCode) {
                calls.incrementAndGet();
                return Optional.empty();
            }

            @Override
            protected Optional<ZipCodeAddress> fetchFromBrasilApi(String zipCode) {
                calls.incrementAndGet();
                return Optional.empty();
            }
        };

        assertTrue(service.lookup("123").isEmpty());
        assertTrue(service.lookup("http://169.254.169.254").isEmpty());
        assertEquals(0, calls.get());
    }
}
