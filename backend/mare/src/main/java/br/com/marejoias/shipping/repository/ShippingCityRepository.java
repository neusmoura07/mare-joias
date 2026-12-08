package br.com.marejoias.shipping.repository;

import br.com.marejoias.shipping.domain.entity.ShippingCity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ShippingCityRepository extends JpaRepository<ShippingCity, UUID> {

    Optional<ShippingCity> findByNormalizedCityAndStateAndIsActiveTrue(String normalizedCity, String state);

    Optional<ShippingCity> findByNormalizedCityAndState(String normalizedCity, String state);

    boolean existsByNormalizedCityAndState(String normalizedCity, String state);

    boolean existsByNormalizedCityAndStateAndIdNot(String normalizedCity, String state, UUID id);

    List<ShippingCity> findAllByOrderByCityNameAsc();
}
