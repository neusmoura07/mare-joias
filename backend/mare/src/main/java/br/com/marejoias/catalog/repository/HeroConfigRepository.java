package br.com.marejoias.catalog.repository;

import br.com.marejoias.catalog.domain.entity.HeroConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface HeroConfigRepository extends JpaRepository<HeroConfig, UUID> {

    Optional<HeroConfig> findFirstByOrderByIdAsc();
}
