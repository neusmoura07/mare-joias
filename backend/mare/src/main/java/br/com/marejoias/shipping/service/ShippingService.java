package br.com.marejoias.shipping.service;

import br.com.marejoias.shipping.controller.dto.ShippingCityCreateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityDTO;
import br.com.marejoias.shipping.controller.dto.ShippingCityUpdateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingConfigDTO;
import br.com.marejoias.shipping.controller.dto.ShippingConfigUpdateDTO;
import br.com.marejoias.shipping.controller.dto.ShippingQuoteDTO;
import br.com.marejoias.shipping.domain.entity.ShippingCity;
import br.com.marejoias.shipping.domain.entity.ShippingConfig;
import br.com.marejoias.shipping.repository.ShippingCityRepository;
import br.com.marejoias.shipping.repository.ShippingConfigRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShippingService {

    public static final String INVALID_ZIP_CODE_MESSAGE = "CEP inválido. Informe os 8 dígitos.";
    public static final String ZIP_CODE_NOT_FOUND_MESSAGE = "CEP não encontrado.";
    public static final String NOT_COVERED_MESSAGE = "Ainda não realizamos entregas na cidade informada.";
    public static final String DUPLICATE_CITY_MESSAGE = "Já existe uma cidade cadastrada para este estado.";

    public static final boolean DEFAULT_FREE_SHIPPING_ENABLED = true;
    public static final int DEFAULT_FREE_SHIPPING_MIN_CENTS = 19999;

    private final ShippingCityRepository shippingCityRepository;
    private final ShippingConfigRepository shippingConfigRepository;
    private final ZipCodeLookupService zipCodeLookupService;

    /**
     * Cota o frete de forma pública a partir do CEP, sem lançar exceção:
     * entradas inválidas ou cidades fora de cobertura retornam
     * {@code available=false} com uma mensagem explicativa.
     */
    @Transactional(readOnly = true)
    public ShippingQuoteDTO quoteByZipCode(String zipCode) {
        String normalizedZip = normalizeZipCode(zipCode);

        if (normalizedZip == null) {
            return new ShippingQuoteDTO(zipCode, null, null, false, null, INVALID_ZIP_CODE_MESSAGE);
        }

        Optional<ZipCodeAddress> address = zipCodeLookupService.lookup(normalizedZip);
        if (address.isEmpty()) {
            return new ShippingQuoteDTO(zipCode, null, null, false, null, ZIP_CODE_NOT_FOUND_MESSAGE);
        }

        ZipCodeAddress zipCodeAddress = address.get();
        Optional<ShippingCity> shippingCity = findActiveCity(zipCodeAddress);

        if (shippingCity.isEmpty()) {
            return new ShippingQuoteDTO(
                    zipCode,
                    zipCodeAddress.cityName(),
                    zipCodeAddress.state(),
                    false,
                    null,
                    "Ainda não realizamos entregas em " + zipCodeAddress.cityName() + "/" + zipCodeAddress.state() + ".");
        }

        ShippingCity city = shippingCity.get();
        return new ShippingQuoteDTO(
                zipCode,
                city.getCityName(),
                city.getState(),
                true,
                city.getFeeCents(),
                "Entrega disponível para " + city.getCityName() + "/" + city.getState() + ".");
    }

    /**
     * Calcula o frete obrigatório para o checkout. CEP inválido ou cidade fora
     * da área de entrega resultam em {@link IllegalStateException} (HTTP 422).
     */
    @Transactional(readOnly = true)
    public int calculateRequiredFeeCents(String zipCode) {
        String normalizedZip = normalizeZipCode(zipCode);

        if (normalizedZip == null) {
            throw new IllegalStateException(INVALID_ZIP_CODE_MESSAGE);
        }

        ZipCodeAddress address = zipCodeLookupService.lookup(normalizedZip)
                .orElseThrow(() -> new IllegalStateException(NOT_COVERED_MESSAGE));

        return findActiveCity(address)
                .map(ShippingCity::getFeeCents)
                .orElseThrow(() -> new IllegalStateException(NOT_COVERED_MESSAGE));
    }

    /**
     * Aplica a regra de frete grátis configurada no servidor: quando ativa e o subtotal
     * dos produtos for estritamente maior que {@code freeShippingMinCents}, zera o frete.
     */
    @Transactional(readOnly = true)
    public int applyFreeShippingIfEligible(int baseFeeCents, int subtotalCents) {
        ShippingConfigDTO config = getConfig();
        if (config.freeShippingEnabled() && subtotalCents > config.freeShippingMinCents()) {
            return 0;
        }
        return baseFeeCents;
    }

    @Transactional(readOnly = true)
    public ShippingConfigDTO getConfig() {
        return shippingConfigRepository.findTopByOrderByIdAsc()
                .map(ShippingConfigDTO::from)
                .orElse(new ShippingConfigDTO(DEFAULT_FREE_SHIPPING_ENABLED, DEFAULT_FREE_SHIPPING_MIN_CENTS));
    }

    @Transactional
    public ShippingConfigDTO updateConfig(ShippingConfigUpdateDTO dto) {
        ShippingConfig config = shippingConfigRepository.findTopByOrderByIdAsc()
                .orElseGet(() -> ShippingConfig.builder()
                        .freeShippingEnabled(DEFAULT_FREE_SHIPPING_ENABLED)
                        .freeShippingMinCents(DEFAULT_FREE_SHIPPING_MIN_CENTS)
                        .build());

        config.setFreeShippingEnabled(dto.freeShippingEnabled());
        config.setFreeShippingMinCents(dto.freeShippingMinCents());

        return ShippingConfigDTO.from(shippingConfigRepository.save(config));
    }

    @Transactional(readOnly = true)
    public List<ShippingCityDTO> listAll() {
        return shippingCityRepository.findAllByOrderByCityNameAsc().stream()
                .map(ShippingCityDTO::from)
                .toList();
    }

    @Transactional
    public ShippingCityDTO create(ShippingCityCreateDTO dto) {
        String normalizedCity = normalizeCity(dto.cityName());
        String state = normalizeState(dto.state());

        if (shippingCityRepository.existsByNormalizedCityAndState(normalizedCity, state)) {
            throw new IllegalStateException(DUPLICATE_CITY_MESSAGE);
        }

        ShippingCity shippingCity = ShippingCity.builder()
                .cityName(dto.cityName().trim())
                .state(state)
                .normalizedCity(normalizedCity)
                .feeCents(dto.feeCents())
                .isActive(true)
                .build();

        return ShippingCityDTO.from(shippingCityRepository.save(shippingCity));
    }

    @Transactional
    public ShippingCityDTO update(UUID id, ShippingCityUpdateDTO dto) {
        ShippingCity shippingCity = findById(id);

        String normalizedCity = normalizeCity(dto.cityName());
        String state = normalizeState(dto.state());

        if (shippingCityRepository.existsByNormalizedCityAndStateAndIdNot(normalizedCity, state, id)) {
            throw new IllegalStateException(DUPLICATE_CITY_MESSAGE);
        }

        shippingCity.setCityName(dto.cityName().trim());
        shippingCity.setState(state);
        shippingCity.setNormalizedCity(normalizedCity);
        shippingCity.setFeeCents(dto.feeCents());

        return ShippingCityDTO.from(shippingCityRepository.save(shippingCity));
    }

    @Transactional
    public void activate(UUID id) {
        ShippingCity shippingCity = findById(id);
        shippingCity.setIsActive(true);
        shippingCityRepository.save(shippingCity);
    }

    @Transactional
    public void deactivate(UUID id) {
        ShippingCity shippingCity = findById(id);
        shippingCity.setIsActive(false);
        shippingCityRepository.save(shippingCity);
    }

    /**
     * Remove acentos (Unicode NFD), normaliza para minúsculas e apara espaços,
     * permitindo comparar "Maceió" com o retorno de serviços de CEP.
     */
    public String normalizeCity(String cityName) {
        if (cityName == null) {
            return null;
        }
        return Normalizer.normalize(cityName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private String normalizeState(String state) {
        return state == null ? null : state.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeZipCode(String zipCode) {
        if (zipCode == null) {
            return null;
        }
        String digits = zipCode.replaceAll("\\D", "");
        return digits.length() == 8 ? digits : null;
    }

    private Optional<ShippingCity> findActiveCity(ZipCodeAddress address) {
        String normalizedCity = normalizeCity(address.cityName());
        String state = normalizeState(address.state());
        return shippingCityRepository.findByNormalizedCityAndStateAndIsActiveTrue(normalizedCity, state);
    }

    private ShippingCity findById(UUID id) {
        return shippingCityRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Cidade atendida não encontrada"));
    }
}
