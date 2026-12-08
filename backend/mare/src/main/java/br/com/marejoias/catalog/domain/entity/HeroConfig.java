package br.com.marejoias.catalog.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "hero_config")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HeroConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "collection_label", nullable = false, length = 100)
    private String collectionLabel;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 255)
    private String subtitle;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
