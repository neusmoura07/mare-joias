package br.com.marejoias.checkout.service;

import br.com.marejoias.catalog.domain.entity.ProductSize;
import br.com.marejoias.catalog.repository.ProductSizeRepository;
import br.com.marejoias.checkout.controller.dto.CheckoutItemDTO;
import br.com.marejoias.checkout.controller.dto.CheckoutRequestDTO;
import br.com.marejoias.checkout.controller.dto.CheckoutResponseDTO;
import br.com.marejoias.checkout.domain.entity.Order;
import br.com.marejoias.checkout.domain.entity.OrderItem;
import br.com.marejoias.checkout.domain.entity.OrderStatus;
import br.com.marejoias.checkout.repository.OrderItemRepository;
import br.com.marejoias.checkout.repository.OrderRepository;
import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.customer.repository.AddressRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.payment.service.MercadoPagoPaymentService;
import br.com.marejoias.shipping.service.ShippingService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CheckoutService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductSizeRepository productSizeRepository;
    private final UserRepository userRepository;
    private final AddressRepository addressRepository;

    // Injetamos o nosso novo serviço especialista
    private final MercadoPagoPaymentService paymentService;

    // O frete é sempre calculado no servidor a partir do CEP do endereço escolhido
    private final ShippingService shippingService;

    @Transactional
    public CheckoutResponseDTO processCheckout(String userEmail, CheckoutRequestDTO request) {

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado."));

        Address address = addressRepository.findById(request.addressId())
                .orElseThrow(() -> new EntityNotFoundException("Endereço não encontrado."));

        // IDOR: garante que o endereço pertence ao utilizador autenticado antes de qualquer efeito colateral
        if (address.getUser() == null || !address.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("Endereço não pertence ao usuário autenticado.");
        }

        // Valida a cobertura de entrega antes de mexer no estoque; fora da área => 422
        int baseShippingFeeCents = shippingService.calculateRequiredFeeCents(address.getZipCode());

        List<OrderItem> itemsToSave = new ArrayList<>();
        int totalGeralCents = 0;

        // Adquire os locks sempre na mesma ordem (sizeId) para evitar deadlock
        // entre checkouts concorrentes que compram os mesmos tamanhos.
        List<CheckoutItemDTO> orderedItems = request.items().stream()
                .sorted(Comparator.comparing(CheckoutItemDTO::sizeId))
                .toList();

        // Reaproveita a instância já bloqueada na transação quando o mesmo
        // sizeId aparece em mais de uma linha do carrinho.
        Map<UUID, ProductSize> lockedSizes = new HashMap<>();

        for (CheckoutItemDTO itemDto : orderedItems) {
            ProductSize productSize = lockedSizes.get(itemDto.sizeId());
            if (productSize == null) {
                productSize = productSizeRepository.findByIdForUpdate(itemDto.sizeId())
                        .orElseThrow(() -> new RuntimeException("Tamanho de produto não encontrado."));
                lockedSizes.put(itemDto.sizeId(), productSize);
            }

            if (productSize.getStockQuantity() < itemDto.quantity()) {
                throw new IllegalStateException("Estoque insuficiente para o produto " + productSize.getProduct().getName());
            }

            productSize.setStockQuantity(productSize.getStockQuantity() - itemDto.quantity());

            OrderItem orderItem = OrderItem.builder()
                    .product(productSize.getProduct())
                    .size(productSize.getSizeName())
                    .color(productSize.getColor())
                    .quantity(itemDto.quantity())
                    .unitPriceCentsSnapshot(productSize.getProduct().getPriceCents())
                    .productNameSnapshot(productSize.getProduct().getName())
                    .build();

            itemsToSave.add(orderItem);
            totalGeralCents += (orderItem.getUnitPriceCentsSnapshot() * orderItem.getQuantity());
        }

        productSizeRepository.saveAll(lockedSizes.values());

        int shippingFeeCents = shippingService.applyFreeShippingIfEligible(baseShippingFeeCents, totalGeralCents);

        Order order = Order.builder()
                .user(user)
                .status(OrderStatus.PENDING)
                .totalAmountCents(totalGeralCents + shippingFeeCents)
                .shippingFeeCents(shippingFeeCents)
                .shippingAddress(address.getStreet())
                .build();

        Order savedOrder = orderRepository.save(order);

        for (OrderItem item : itemsToSave) {
            item.setOrder(savedOrder);
        }
        orderItemRepository.saveAll(itemsToSave);

        String paymentUrl = paymentService.createPaymentPreference(savedOrder, itemsToSave);

        // Persiste o ID da preferência gerada no Mercado Pago, quando disponível
        if (savedOrder.getPaymentGatewayId() != null) {
            orderRepository.save(savedOrder);
        }

        return new CheckoutResponseDTO(savedOrder.getId(), paymentUrl);
    }
}