package br.com.marejoias.catalog.services;

import br.com.marejoias.catalog.controller.dto.HeroConfigDTO;
import br.com.marejoias.catalog.controller.dto.HeroConfigUpdateDTO;
import br.com.marejoias.catalog.domain.entity.HeroConfig;
import br.com.marejoias.catalog.exception.InvalidImageException;
import br.com.marejoias.catalog.repository.HeroConfigRepository;
import br.com.marejoias.catalog.service.HeroConfigService;
import br.com.marejoias.catalog.service.ImageStorageService;
import br.com.marejoias.catalog.service.ImageUploadValidator;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HeroConfigServiceTest {

    private static final String IMAGE_URL = "https://res.cloudinary.com/demo/image/upload/v1234/hero.jpg";

    private static final byte[] JPEG_BYTES = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    @Mock
    private HeroConfigRepository heroConfigRepository;

    @Mock
    private ImageStorageService imageStorageService;

    private HeroConfigService heroConfigService() {
        return new HeroConfigService(
                heroConfigRepository,
                imageStorageService,
                new ImageUploadValidator(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES));
    }

    private HeroConfig defaultHero() {
        return HeroConfig.builder()
                .id(UUID.randomUUID())
                .collectionLabel("Coleção 01 · Estado líquido")
                .title("Prata em movimento.")
                .subtitle("Formas livres, brilho intenso e peças que acompanham cada versão de você.")
                .imageUrl(null)
                .build();
    }

    private void stubSaveReturningArgument() {
        when(heroConfigRepository.save(any(HeroConfig.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("Deve retornar o HeroConfigDTO da configuração única do banner")
    void shouldReturnHeroConfig() {
        HeroConfig heroConfig = defaultHero();
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(heroConfig));

        HeroConfigDTO dto = heroConfigService().getHeroConfig();

        assertEquals("Coleção 01 · Estado líquido", dto.collectionLabel());
        assertEquals("Prata em movimento.", dto.title());
        assertEquals("Formas livres, brilho intenso e peças que acompanham cada versão de você.", dto.subtitle());
        assertNull(dto.imageUrl());
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException quando a configuração não existir")
    void shouldThrowWhenHeroConfigDoesNotExist() {
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        EntityNotFoundException exception = assertThrows(EntityNotFoundException.class,
                () -> heroConfigService().getHeroConfig());

        assertEquals("Configuração do banner da home não encontrada", exception.getMessage());
    }

    @Test
    @DisplayName("Deve atualizar os textos preservando a imagem quando imageUrl não é informada")
    void shouldUpdateTextsKeepingImageWhenImageUrlIsNull() {
        HeroConfig heroConfig = defaultHero();
        heroConfig.setImageUrl(IMAGE_URL);
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(heroConfig));
        stubSaveReturningArgument();

        HeroConfigDTO dto = heroConfigService().updateHeroConfig(
                new HeroConfigUpdateDTO("Coleção 02 · Maré alta", "Prata que flui.", "Peças leves.", null));

        assertEquals("Coleção 02 · Maré alta", dto.collectionLabel());
        assertEquals("Prata que flui.", dto.title());
        assertEquals("Peças leves.", dto.subtitle());
        assertEquals(IMAGE_URL, dto.imageUrl());
        assertNotNull(heroConfig.getUpdatedAt());
        verify(heroConfigRepository, times(1)).save(heroConfig);
    }

    @Test
    @DisplayName("Deve atualizar a imagem quando imageUrl é informada")
    void shouldUpdateImageWhenImageUrlIsProvided() {
        HeroConfig heroConfig = defaultHero();
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(heroConfig));
        stubSaveReturningArgument();

        HeroConfigDTO dto = heroConfigService().updateHeroConfig(
                new HeroConfigUpdateDTO("Coleção 02 · Maré alta", "Prata que flui.", "Peças leves.", IMAGE_URL));

        assertEquals(IMAGE_URL, dto.imageUrl());
        verify(heroConfigRepository, times(1)).save(heroConfig);
    }

    @Test
    @DisplayName("Deve limpar a imagem quando imageUrl é informada em branco")
    void shouldClearImageWhenImageUrlIsBlank() {
        HeroConfig heroConfig = defaultHero();
        heroConfig.setImageUrl(IMAGE_URL);
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(heroConfig));
        stubSaveReturningArgument();

        HeroConfigDTO dto = heroConfigService().updateHeroConfig(
                new HeroConfigUpdateDTO("Coleção 02 · Maré alta", "Prata que flui.", "Peças leves.", "   "));

        assertNull(dto.imageUrl());
    }

    @Test
    @DisplayName("Deve validar e enviar a imagem, atualizando a URL do banner")
    void shouldUploadValidImage() {
        HeroConfig heroConfig = defaultHero();
        MultipartFile file = new MockMultipartFile("file", "hero.jpg", "image/jpeg", JPEG_BYTES);
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(heroConfig));
        when(imageStorageService.uploadImage(file)).thenReturn(IMAGE_URL);
        stubSaveReturningArgument();

        HeroConfigDTO dto = heroConfigService().uploadHeroImage(file);

        assertEquals(IMAGE_URL, dto.imageUrl());
        assertEquals(IMAGE_URL, heroConfig.getImageUrl());
        assertNotNull(heroConfig.getUpdatedAt());
        verify(imageStorageService, times(1)).uploadImage(file);
        verify(heroConfigRepository, times(1)).save(heroConfig);
    }

    @Test
    @DisplayName("Deve rejeitar imagem inválida sem chamar o storage nem salvar")
    void shouldRejectInvalidImage() {
        HeroConfig heroConfig = defaultHero();
        MultipartFile file = new MockMultipartFile("file", "hero.svg", "image/svg+xml",
                "<svg/>".getBytes(StandardCharsets.UTF_8));
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(heroConfig));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> heroConfigService().uploadHeroImage(file));

        assertEquals(ImageUploadValidator.UNSUPPORTED_TYPE_MESSAGE, exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
        verify(heroConfigRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve rejeitar imagem vazia sem chamar o storage")
    void shouldRejectEmptyImage() {
        HeroConfig heroConfig = defaultHero();
        MultipartFile file = new MockMultipartFile("file", "hero.jpg", "image/jpeg", new byte[0]);
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(heroConfig));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> heroConfigService().uploadHeroImage(file));

        assertEquals(ImageUploadValidator.EMPTY_FILE_MESSAGE, exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
        verify(heroConfigRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao enviar imagem sem configuração existente")
    void shouldThrowWhenUploadingImageWithoutHeroConfig() {
        MultipartFile file = new MockMultipartFile("file", "hero.jpg", "image/jpeg", JPEG_BYTES);
        when(heroConfigRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.empty());

        EntityNotFoundException exception = assertThrows(EntityNotFoundException.class,
                () -> heroConfigService().uploadHeroImage(file));

        assertEquals("Configuração do banner da home não encontrada", exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
        verify(heroConfigRepository, never()).save(any());
    }
}
