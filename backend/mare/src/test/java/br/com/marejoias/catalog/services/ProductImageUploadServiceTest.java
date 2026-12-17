package br.com.marejoias.catalog.services;

import br.com.marejoias.catalog.domain.entity.Product;
import br.com.marejoias.catalog.exception.InvalidImageException;
import br.com.marejoias.catalog.repository.CategoryRepository;
import br.com.marejoias.catalog.repository.MaterialRepository;
import br.com.marejoias.catalog.repository.ProductImageRepository;
import br.com.marejoias.catalog.repository.ProductRepository;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.catalog.service.ImageStorageService;
import br.com.marejoias.catalog.service.ImageUploadValidator;
import br.com.marejoias.catalog.service.ProductService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ProductImageUploadServiceTest {

    private static final String IMAGE_URL = "https://res.cloudinary.com/demo/image/upload/v1234/foto.jpg";

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private MaterialRepository materialRepository;

    @Mock
    private ProductSizeRepository productSizeRepository;

    @Mock
    private ProductImageRepository productImageRepository;

    @Mock
    private ImageStorageService imageStorageService;

    private ProductService productService(long maxImageSizeBytes) {
        return new ProductService(
                productRepository,
                categoryRepository,
                materialRepository,
                productSizeRepository,
                productImageRepository,
                imageStorageService,
                new ImageUploadValidator(maxImageSizeBytes));
    }

    private static byte[] hex(String value) {
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }

    private static final byte[] JPEG_BYTES = hex("FFD8FFE000104A46494600010100000100");
    private static final byte[] PNG_BYTES = hex("89504E470D0A1A0A0000000D494844520000");
    private static final byte[] WEBP_BYTES = {
            'R', 'I', 'F', 'F', 0x1A, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '
    };

    static Stream<Arguments> validImages() {
        return Stream.of(
                Arguments.of("image/jpeg", "foto.jpg", JPEG_BYTES),
                Arguments.of("image/png", "foto.png", PNG_BYTES),
                Arguments.of("image/webp", "foto.webp", WEBP_BYTES)
        );
    }

    @ParameterizedTest(name = "Deve aceitar {0} com magic bytes reais")
    @MethodSource("validImages")
    void shouldUploadImageWithValidMagicBytes(String contentType, String filename, byte[] content) {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();
        MultipartFile file = new MockMultipartFile("file", filename, contentType, content);

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(imageStorageService.uploadImage(file)).thenReturn(IMAGE_URL);

        productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES).uploadProductImage(productId, file);

        assertEquals(IMAGE_URL, product.getImageUrl());
        verify(productRepository, times(1)).save(product);
        verify(imageStorageService, times(1)).uploadImage(file);
    }

    @Test
    @DisplayName("Deve rejeitar arquivo de imagem vazio")
    void shouldRejectEmptyFile() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();
        MultipartFile file = new MockMultipartFile("file", "vazio.jpg", "image/jpeg", new byte[0]);

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES)
                        .uploadProductImage(productId, file));

        assertEquals(ImageUploadValidator.EMPTY_FILE_MESSAGE, exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve rejeitar arquivo nulo")
    void shouldRejectNullFile() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES)
                        .uploadProductImage(productId, null));

        assertEquals(ImageUploadValidator.EMPTY_FILE_MESSAGE, exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
    }

    @Test
    @DisplayName("Deve rejeitar imagem acima do tamanho máximo configurado")
    void shouldRejectOversizedImage() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();
        MultipartFile file = new MockMultipartFile("file", "grande.jpg", "image/jpeg", JPEG_BYTES);

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> productService(5).uploadProductImage(productId, file));

        assertEquals(ImageUploadValidator.SIZE_EXCEEDED_MESSAGE, exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
    }

    @ParameterizedTest(name = "Deve rejeitar Content-Type {0}")
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "image/svg+xml", "application/pdf", "text/html", "image/gif"
    })
    void shouldRejectUnsupportedContentType(String contentType) {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();
        MultipartFile file = new MockMultipartFile("file", "arquivo", contentType,
                JPEG_BYTES);

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES)
                        .uploadProductImage(productId, file));

        assertEquals(ImageUploadValidator.UNSUPPORTED_TYPE_MESSAGE, exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
    }

    @Test
    @DisplayName("Deve rejeitar arquivo sem Content-Type declarado")
    void shouldRejectNullContentType() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();
        MultipartFile file = new MockMultipartFile("file", "arquivo.jpg", null, JPEG_BYTES);

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES)
                        .uploadProductImage(productId, file));

        assertEquals(ImageUploadValidator.UNSUPPORTED_TYPE_MESSAGE, exception.getMessage());
    }

    @Test
    @DisplayName("Deve rejeitar image/jpeg cujo conteúdo não possui magic bytes de JPEG")
    void shouldRejectFakeMagicBytes() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();
        MultipartFile file = new MockMultipartFile("file", "falso.jpg", "image/jpeg",
                "conteudo_falso_da_imagem".getBytes(StandardCharsets.UTF_8));

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES)
                        .uploadProductImage(productId, file));

        assertEquals(ImageUploadValidator.CONTENT_MISMATCH_MESSAGE, exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve rejeitar image/webp sem assinatura WEBP no offset correto")
    void shouldRejectWebpWithoutCorrectSignature() {
        UUID productId = UUID.randomUUID();
        Product product = Product.builder().id(productId).build();
        byte[] invalidWebp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'N', 'O', 'P', 'E'};
        MultipartFile file = new MockMultipartFile("file", "falso.webp", "image/webp", invalidWebp);

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        InvalidImageException exception = assertThrows(InvalidImageException.class,
                () -> productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES)
                        .uploadProductImage(productId, file));

        assertEquals(ImageUploadValidator.CONTENT_MISMATCH_MESSAGE, exception.getMessage());
    }

    @Test
    @DisplayName("Deve lançar exceção quando o produto não existir, sem validar nem enviar a imagem")
    void shouldThrowExceptionWhenUploadingImageToNonExistentProduct() {
        UUID productId = UUID.randomUUID();
        MultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", JPEG_BYTES);

        when(productRepository.findById(productId)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> productService(ImageUploadValidator.DEFAULT_MAX_IMAGE_SIZE_BYTES)
                        .uploadProductImage(productId, file));

        assertEquals("Produto não encontrado para atualização de imagem", exception.getMessage());
        verify(imageStorageService, never()).uploadImage(any());
        verify(productRepository, never()).save(any());
    }
}
