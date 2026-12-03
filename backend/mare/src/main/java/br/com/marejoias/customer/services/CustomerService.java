package br.com.marejoias.customer.services;

import br.com.marejoias.customer.controller.dto.AddressCreateDTO;
import br.com.marejoias.customer.controller.dto.AddressResponseDTO;
import br.com.marejoias.customer.controller.dto.CustomerUpdateDTO;
import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.customer.exception.MaxAddressesReachedException;
import br.com.marejoias.customer.repository.AddressRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private static final int MAX_ADDRESSES = 3;

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;

    public void updateCustomer(UUID customerId, String authenticatedEmail, CustomerUpdateDTO dto) {
        User user = userRepository.findById(customerId)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado"));

        if (user.getEmail() == null || !user.getEmail().equalsIgnoreCase(authenticatedEmail)) {
            throw new AccessDeniedException("Você não tem permissão para alterar os dados de outro cliente.");
        }

        user.setName(dto.name());

        userRepository.save(user);
    }

    @Transactional
    public List<AddressResponseDTO> listAddressesByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado"));

        return user.getAddresses().stream()
                .map(address -> new AddressResponseDTO(
                        address.getId(),
                        address.getZipCode(),
                        address.getStreet()))
                .toList();
    }

    @Transactional
    public void deleteAddressByEmail(String email, UUID addressId) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado"));

        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new EntityNotFoundException("Endereço não encontrado"));

        if (address.getUser() == null || !user.getId().equals(address.getUser().getId())) {
            throw new AccessDeniedException("Você não tem permissão para remover o endereço de outro cliente.");
        }

        // Mantém a coleção gerenciada em sincronia e remove o registro do repositório.
        user.getAddresses().remove(address);
        addressRepository.delete(address);
    }

    @Transactional
    public UUID addAddressByEmail(String email, AddressCreateDTO dto) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado"));

        if (user.getAddresses().size() >= MAX_ADDRESSES) {
            throw new MaxAddressesReachedException();
        }

        Address address = Address.builder()
                .zipCode(dto.zipCode())
                .street(dto.street())
                .build();

        user.addAddress(address);

        // Salva e força o banco a devolver a entidade atualizada com os IDs gerados
        User savedUser = userRepository.saveAndFlush(user);

        // Pega o último endereço da lista (que acabou de ser inserido e tem o UUID)
        Address enderecoSalvo = savedUser.getAddresses().get(savedUser.getAddresses().size() - 1);

        return enderecoSalvo.getId();
    }
}
