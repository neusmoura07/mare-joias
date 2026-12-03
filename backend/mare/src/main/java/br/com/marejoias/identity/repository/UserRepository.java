package br.com.marejoias.identity.repository;

import br.com.marejoias.identity.domain.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);

    Optional<User> findByCpfHash(String cpfHash);

    boolean existsByCpfHash(String cpfHash);
}
