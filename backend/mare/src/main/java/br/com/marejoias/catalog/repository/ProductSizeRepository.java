package br.com.marejoias.catalog.repository;

import br.com.marejoias.catalog.domain.entity.ProductSize;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProductSizeRepository extends JpaRepository<ProductSize, UUID> {

    // Lista todos os tamanhos cadastrados de um produto (usado na página de detalhes)
    List<ProductSize> findByProductId(UUID productId);

    // Garante que o tamanho pertence mesmo ao produto informado na URL
    Optional<ProductSize> findByIdAndProductId(UUID id, UUID productId);

    // Lock pessimista por ID: usado no checkout para serializar a baixa de estoque
    // entre transações concorrentes que disputam o mesmo tamanho.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ps from ProductSize ps where ps.id = :id")
    Optional<ProductSize> findByIdForUpdate(@Param("id") UUID id);

    // Lock pessimista por produto + tamanho: usado no estorno de estoque do webhook.
    // O OrderItem guarda apenas o snapshot do tamanho (String), por isso a busca
    // é feita pela chave natural do ProductSize.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ps from ProductSize ps where ps.product.id = :productId and ps.sizeName = :sizeName")
    Optional<ProductSize> findByProductIdAndSizeNameForUpdate(@Param("productId") UUID productId,
                                                              @Param("sizeName") String sizeName);

    // Lock pessimista por produto + tamanho + cor: usado no estorno de estoque
    // quando o item do pedido possui o snapshot de cor/banho.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ps from ProductSize ps where ps.product.id = :productId and ps.sizeName = :sizeName and ps.color = :color")
    Optional<ProductSize> findByProductIdAndSizeNameAndColorForUpdate(@Param("productId") UUID productId,
                                                                     @Param("sizeName") String sizeName,
                                                                     @Param("color") String color);
}
