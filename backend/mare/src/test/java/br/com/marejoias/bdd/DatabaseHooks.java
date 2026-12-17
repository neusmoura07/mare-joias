package br.com.marejoias.bdd;

import br.com.marejoias.catalog.repository.CategoryRepository;
import br.com.marejoias.catalog.repository.MaterialRepository;
import br.com.marejoias.catalog.repository.ProductImageRepository;
import br.com.marejoias.catalog.repository.ProductRepository;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.coupon.repository.CouponRepository;
import br.com.marejoias.customer.repository.AddressRepository;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.shipping.domain.entity.ShippingCity;
import br.com.marejoias.shipping.domain.entity.ShippingConfig;
import br.com.marejoias.shipping.repository.ShippingCityRepository;
import br.com.marejoias.shipping.repository.ShippingConfigRepository;
import io.cucumber.java.Before;
import org.springframework.beans.factory.annotation.Autowired;

public class DatabaseHooks {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private MaterialRepository materialRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductSizeRepository productSizeRepository;

    @Autowired
    private ProductImageRepository productImageRepository;

    // 1. Injetar os novos repositórios do seu módulo
    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private CouponRepository couponRepository;

    @Autowired
    private ShippingCityRepository shippingCityRepository;

    @Autowired
    private ShippingConfigRepository shippingConfigRepository;

    @Before // ou @After
    public void cleanDatabase() {
        // 2. Apagar PRIMEIRO as tabelas filhas do Checkout
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
        couponRepository.deleteAll();

        // 3. Depois apagar as tabelas de Catálogo
        productImageRepository.deleteAll();
        productSizeRepository.deleteAll();
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        materialRepository.deleteAll();

        // 4. Por fim, apagar Endereços e Utilizadores
        addressRepository.deleteAll();
        userRepository.deleteAll();

        // 5. Restaura a cidade padrão de entrega para os cenários de frete/checkout
        shippingCityRepository.deleteAll();
        shippingCityRepository.save(ShippingCity.builder()
                .cityName("Maceió")
                .state("AL")
                .normalizedCity("maceio")
                .feeCents(700)
                .isActive(true)
                .build());

        shippingConfigRepository.deleteAll();
        shippingConfigRepository.save(ShippingConfig.builder()
                .freeShippingEnabled(true)
                .freeShippingMinCents(19999)
                .build());
    }
}