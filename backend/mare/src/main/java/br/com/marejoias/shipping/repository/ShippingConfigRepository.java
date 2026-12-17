package br.com.marejoias.shipping.repository;

import br.com.marejoias.shipping.domain.entity.ShippingConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ShippingConfigRepository extends JpaRepository<ShippingConfig, UUID> {

    Optional<ShippingConfig> findTopByOrderByIdAsc();
}
