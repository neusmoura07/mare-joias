package br.com.marejoias.catalog.service;

import br.com.marejoias.catalog.controller.dto.HeroConfigDTO;
import br.com.marejoias.catalog.controller.dto.HeroConfigUpdateDTO;
import br.com.marejoias.catalog.domain.entity.HeroConfig;
import br.com.marejoias.catalog.repository.HeroConfigRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class HeroConfigService {

    private final HeroConfigRepository heroConfigRepository;
    private final ImageStorageService imageStorageService;
    private final ImageUploadValidator imageUploadValidator;

    @Transactional(readOnly = true)
    public HeroConfigDTO getHeroConfig() {
        return HeroConfigDTO.from(findHeroConfig());
    }

    @Transactional
    public HeroConfigDTO updateHeroConfig(HeroConfigUpdateDTO dto) {
        HeroConfig heroConfig = findHeroConfig();

        heroConfig.setCollectionLabel(dto.collectionLabel());
        heroConfig.setTitle(dto.title());
        heroConfig.setSubtitle(dto.subtitle());

        if (dto.imageUrl() != null) {
            heroConfig.setImageUrl(dto.imageUrl().isBlank() ? null : dto.imageUrl());
        }

        heroConfig.setUpdatedAt(LocalDateTime.now());

        return HeroConfigDTO.from(heroConfigRepository.save(heroConfig));
    }

    @Transactional
    public HeroConfigDTO uploadHeroImage(MultipartFile file) {
        HeroConfig heroConfig = findHeroConfig();

        imageUploadValidator.validate(file);

        String imageUrl = imageStorageService.uploadImage(file);

        heroConfig.setImageUrl(imageUrl);
        heroConfig.setUpdatedAt(LocalDateTime.now());

        return HeroConfigDTO.from(heroConfigRepository.save(heroConfig));
    }

    private HeroConfig findHeroConfig() {
        return heroConfigRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new EntityNotFoundException("Configuração do banner da home não encontrada"));
    }
}
