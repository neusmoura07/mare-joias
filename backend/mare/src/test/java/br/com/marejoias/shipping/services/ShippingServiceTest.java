package br.com.marejoias.shipping.services;

import br.com.marejoias.shipping.controller.dto.ShippingCityCreateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityUpdateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingQuoteDTO;
import br.com.marejoias.shipping.domain.entity.ShippingCity;
import br.com.marejoias.shipping.repository.ShippingCityRepository;
import br.com.marejoias.shipping.service.ShippingService;
import br.com.marejoias.shipping.service.ZipCodeAddress;
import br.com.marejoias.shipping.service.ZipCodeLookupService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShippingServiceTest {

    @Mock
    private ShippingCityRepository shippingCityRepository;

    @Mock
    private ZipCodeLookupService zipCodeLookupService;

    @InjectMocks
    private ShippingService shippingService;

    private ShippingCity maceio() {
        return ShippingCity.builder()
                .id(UUID.randomUUID())
                .cityName("Maceió")
                .state("AL")
                .normalizedCity("maceio")
                .feeCents(700)
                .isActive(true)
                .build();
    }

    private void stubSaveReturningArgument() {
        when(shippingCityRepository.save(any(ShippingCity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Deve normalizar cidade removendo acentos, espaços e caixa alta")
    void shouldNormalizeCity() {
        assertEquals("maceio", shippingService.normalizeCity("  Maceió  "));
        assertEquals("sao paulo", shippingService.normalizeCity("São Paulo"));
        assertEquals("arapiraca", shippingService.normalizeCity("ARAPIRACA"));
        assertNull(shippingService.normalizeCity(null));
    }

    @Test
    @DisplayName("Deve cotar frete disponível para cidade atendida")
    void shouldQuoteAvailableCity() {
        when(zipCodeLookupService.lookup("57000000"))
                .thenReturn(Optional.of(new ZipCodeAddress("Maceió", "AL")));
        when(shippingCityRepository.findByNormalizedCityAndStateAndIsActiveTrue("maceio", "AL"))
                .thenReturn(Optional.of(maceio()));

        ShippingQuoteDTO quote = shippingService.quoteByZipCode("57000-000");

        assertTrue(quote.available());
        assertEquals(700, quote.feeCents());
        assertEquals("Maceió", quote.cityName());
        assertEquals("AL", quote.state());
        assertEquals("57000-000", quote.zipCode());
        assertTrue(quote.message().contains("Entrega disponível"));
    }

    @Test
    @DisplayName("Deve retornar indisponível para cidade não atendida")
    void shouldQuoteUnavailableCity() {
        when(zipCodeLookupService.lookup("01000000"))
                .thenReturn(Optional.of(new ZipCodeAddress("São Paulo", "SP")));
        when(shippingCityRepository.findByNormalizedCityAndStateAndIsActiveTrue("sao paulo", "SP"))
                .thenReturn(Optional.empty());

        ShippingQuoteDTO quote = shippingService.quoteByZipCode("01000-000");

        assertFalse(quote.available());
        assertNull(quote.feeCents());
        assertEquals("São Paulo", quote.cityName());
        assertEquals("SP", quote.state());
        assertTrue(quote.message().contains("Ainda não realizamos entregas em São Paulo/SP"));
    }

    @Test
    @DisplayName("Deve retornar indisponível para cidade cadastrada mas inativa")
    void shouldQuoteUnavailableWhenCityIsInactive() {
        when(zipCodeLookupService.lookup("57000000"))
                .thenReturn(Optional.of(new ZipCodeAddress("Maceió", "AL")));
        when(shippingCityRepository.findByNormalizedCityAndStateAndIsActiveTrue("maceio", "AL"))
                .thenReturn(Optional.empty());

        ShippingQuoteDTO quote = shippingService.quoteByZipCode("57000-000");

        assertFalse(quote.available());
        assertNull(quote.feeCents());
    }

    @Test
    @DisplayName("Deve retornar CEP inválido sem consultar o provedor")
    void shouldRejectInvalidZipCodeOnQuote() {
        ShippingQuoteDTO quote = shippingService.quoteByZipCode("123");

        assertFalse(quote.available());
        assertNull(quote.feeCents());
        assertEquals(ShippingService.INVALID_ZIP_CODE_MESSAGE, quote.message());
        verifyNoInteractions(zipCodeLookupService, shippingCityRepository);
    }

    @Test
    @DisplayName("Deve retornar CEP não encontrado quando o provedor não devolver cidade")
    void shouldQuoteWhenZipCodeIsNotFound() {
        when(zipCodeLookupService.lookup("99999999")).thenReturn(Optional.empty());

        ShippingQuoteDTO quote = shippingService.quoteByZipCode("99999-999");

        assertFalse(quote.available());
        assertNull(quote.cityName());
        assertNull(quote.state());
        assertEquals(ShippingService.ZIP_CODE_NOT_FOUND_MESSAGE, quote.message());
    }

    @Test
    @DisplayName("Deve calcular o frete obrigatório de uma cidade atendida")
    void shouldCalculateRequiredFeeCents() {
        when(zipCodeLookupService.lookup("57000000"))
                .thenReturn(Optional.of(new ZipCodeAddress("Maceió", "AL")));
        when(shippingCityRepository.findByNormalizedCityAndStateAndIsActiveTrue("maceio", "AL"))
                .thenReturn(Optional.of(maceio()));

        assertEquals(700, shippingService.calculateRequiredFeeCents("57000-000"));
    }

    @Test
    @DisplayName("Deve lançar 422 (IllegalStateException) para CEP inválido no checkout")
    void shouldRejectInvalidZipCodeOnCheckout() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> shippingService.calculateRequiredFeeCents("abc"));

        assertEquals(ShippingService.INVALID_ZIP_CODE_MESSAGE, exception.getMessage());
        verifyNoInteractions(zipCodeLookupService);
    }

    @Test
    @DisplayName("Deve lançar 422 (IllegalStateException) quando o CEP não for encontrado no checkout")
    void shouldRejectUnknownZipCodeOnCheckout() {
        when(zipCodeLookupService.lookup("99999999")).thenReturn(Optional.empty());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> shippingService.calculateRequiredFeeCents("99999-999"));

        assertEquals(ShippingService.NOT_COVERED_MESSAGE, exception.getMessage());
    }

    @Test
    @DisplayName("Deve lançar 422 (IllegalStateException) quando a cidade estiver fora de cobertura")
    void shouldRejectUncoveredCityOnCheckout() {
        when(zipCodeLookupService.lookup("01000000"))
                .thenReturn(Optional.of(new ZipCodeAddress("São Paulo", "SP")));
        when(shippingCityRepository.findByNormalizedCityAndStateAndIsActiveTrue("sao paulo", "SP"))
                .thenReturn(Optional.empty());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> shippingService.calculateRequiredFeeCents("01000-000"));

        assertEquals(ShippingService.NOT_COVERED_MESSAGE, exception.getMessage());
    }

    @Test
    @DisplayName("Deve listar todas as cidades atendidas em DTOs")
    void shouldListAllCities() {
        when(shippingCityRepository.findAllByOrderByCityNameAsc())
                .thenReturn(List.of(maceio()));

        List<ShippingCityDTO> cities = shippingService.listAll();

        assertEquals(1, cities.size());
        assertEquals("Maceió", cities.get(0).cityName());
        assertEquals("AL", cities.get(0).state());
        assertEquals(700, cities.get(0).feeCents());
        assertTrue(cities.get(0).isActive());
    }

    @Test
    @DisplayName("Deve criar cidade normalizando acentos, estado e persistindo como ativa")
    void shouldCreateCity() {
        when(shippingCityRepository.existsByNormalizedCityAndState("maceio", "AL")).thenReturn(false);
        stubSaveReturningArgument();

        ShippingCityDTO created = shippingService.create(
                new ShippingCityCreateDTO("  Maceió ", "al", 700));

        assertEquals("Maceió", created.cityName());
        assertEquals("AL", created.state());
        assertEquals(700, created.feeCents());
        assertTrue(created.isActive());
        verify(shippingCityRepository).save(argThat(city ->
                "maceio".equals(city.getNormalizedCity()) && "AL".equals(city.getState())));
    }

    @Test
    @DisplayName("Deve recusar a criação de cidade duplicada")
    void shouldRejectDuplicateCityOnCreate() {
        when(shippingCityRepository.existsByNormalizedCityAndState("maceio", "AL")).thenReturn(true);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> shippingService.create(new ShippingCityCreateDTO("Maceió", "AL", 900)));

        assertEquals(ShippingService.DUPLICATE_CITY_MESSAGE, exception.getMessage());
        verify(shippingCityRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve atualizar cidade existente")
    void shouldUpdateCity() {
        ShippingCity city = maceio();
        when(shippingCityRepository.findById(city.getId())).thenReturn(Optional.of(city));
        when(shippingCityRepository.existsByNormalizedCityAndStateAndIdNot("maceio", "AL", city.getId()))
                .thenReturn(false);
        stubSaveReturningArgument();

        ShippingCityDTO updated = shippingService.update(city.getId(),
                new ShippingCityUpdateDTO("Maceió", "AL", 900));

        assertEquals(900, updated.feeCents());
        verify(shippingCityRepository).save(city);
    }

    @Test
    @DisplayName("Deve recusar atualização para cidade já cadastrada")
    void shouldRejectDuplicateCityOnUpdate() {
        ShippingCity city = maceio();
        when(shippingCityRepository.findById(city.getId())).thenReturn(Optional.of(city));
        when(shippingCityRepository.existsByNormalizedCityAndStateAndIdNot("maceio", "AL", city.getId()))
                .thenReturn(true);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> shippingService.update(city.getId(),
                        new ShippingCityUpdateDTO("Maceió", "AL", 900)));

        assertEquals(ShippingService.DUPLICATE_CITY_MESSAGE, exception.getMessage());
        verify(shippingCityRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar 404 ao atualizar cidade inexistente")
    void shouldThrowWhenUpdatingUnknownCity() {
        UUID id = UUID.randomUUID();
        when(shippingCityRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> shippingService.update(id, new ShippingCityUpdateDTO("Maceió", "AL", 900)));
    }

    @Test
    @DisplayName("Deve ativar e desativar cidade")
    void shouldActivateAndDeactivateCity() {
        ShippingCity city = maceio();
        city.setIsActive(false);
        when(shippingCityRepository.findById(city.getId())).thenReturn(Optional.of(city));

        shippingService.activate(city.getId());
        assertTrue(city.getIsActive());

        shippingService.deactivate(city.getId());
        assertFalse(city.getIsActive());

        verify(shippingCityRepository, times(2)).save(city);
    }
}
