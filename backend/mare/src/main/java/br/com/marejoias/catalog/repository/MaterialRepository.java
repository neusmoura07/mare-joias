package br.com.marejoias.catalog.repository;

import br.com.marejoias.catalog.domain.entity.Material;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MaterialRepository extends JpaRepository<Material, UUID> {

    Optional<Material> findBySlug(String slug);

    boolean existsBySlug(String slug);

    boolean existsByName(String name);

    boolean existsBySlugAndIdNot(String slug, UUID id);

    boolean existsByNameAndIdNot(String name, UUID id);

    Optional<Material> findByName(String name);

    List<Material> findByIsActiveTrueOrderByNameAsc();

    List<Material> findAllByOrderByNameAsc();
}
