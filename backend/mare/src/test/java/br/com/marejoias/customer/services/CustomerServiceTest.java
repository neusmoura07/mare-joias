package br.com.marejoias.customer.services;

import br.com.marejoias.customer.controller.dto.AddressCreateDTO;
import br.com.marejoias.customer.controller.dto.AddressResponseDTO;
import br.com.marejoias.customer.controller.dto.CustomerUpdateDTO;
import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.customer.exception.MaxAddressesReachedException;
import br.com.marejoias.customer.repository.AddressRepository;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AddressRepository addressRepository;

    @InjectMocks
    private CustomerService customerService;

    @Test
    @DisplayName("Deve atualizar o nome do cliente com sucesso")
    void shouldUpdateCustomerNameSuccessfully() {
        UUID customerId = UUID.randomUUID();
        String email = "cliente@teste.com";
        User mockUser = User.builder()
                .id(customerId)
                .name("Nome Antigo")
                .email(email)
                .passwordHash("hash")
                .role(Role.CUSTOMER)
                .build();

        CustomerUpdateDTO dto = new CustomerUpdateDTO("Nome Novo");

        Mockito.when(userRepository.findById(customerId)).thenReturn(Optional.of(mockUser));

        customerService.updateCustomer(customerId, email, dto);

        assertEquals("Nome Novo", mockUser.getName());
        Mockito.verify(userRepository, Mockito.times(1)).save(mockUser);
    }

    @Test
    @DisplayName("Deve lançar AccessDeniedException ao tentar atualizar outro cliente")
    void shouldThrowAccessDeniedWhenUpdatingAnotherCustomer() {
        UUID customerId = UUID.randomUUID();
        User mockUser = User.builder()
                .id(customerId)
                .name("Nome Antigo")
                .email("outro@teste.com")
                .passwordHash("hash")
                .role(Role.CUSTOMER)
                .build();

        CustomerUpdateDTO dto = new CustomerUpdateDTO("Nome Novo");

        Mockito.when(userRepository.findById(customerId)).thenReturn(Optional.of(mockUser));

        assertThrows(AccessDeniedException.class,
                () -> customerService.updateCustomer(customerId, "cliente@teste.com", dto));

        assertEquals("Nome Antigo", mockUser.getName());
        Mockito.verify(userRepository, Mockito.never()).save(Mockito.any());
    }

    @Test
    @DisplayName("Deve adicionar um endereço e retornar o UUID quando o cliente tiver menos de 3")
    void shouldAddAddressWhenUnderLimit() {
        String email = "cliente@teste.com";

        User mockUser = User.builder()
                .email(email)
                .addresses(new ArrayList<>())
                .build();

        AddressCreateDTO dto = new AddressCreateDTO("01000-000", "Rua Nova");

        Mockito.when(userRepository.findByEmail(email))
                .thenReturn(Optional.of(mockUser));

        Mockito.when(userRepository.saveAndFlush(any(User.class)))
                .thenAnswer(invocation -> {
                    User userSalvo = invocation.getArgument(0);

                    if (userSalvo.getAddresses() != null && !userSalvo.getAddresses().isEmpty()) {
                        Address ultimoEndereco = userSalvo.getAddresses().get(userSalvo.getAddresses().size() - 1);
                        org.springframework.test.util.ReflectionTestUtils.setField(ultimoEndereco, "id", UUID.randomUUID());
                    }

                    return userSalvo;
                });

        UUID resultId = customerService.addAddressByEmail(email, dto);

        assertEquals(1, mockUser.getAddresses().size());
        assertEquals("Rua Nova", mockUser.getAddresses().get(0).getStreet());
        assertSame(mockUser, mockUser.getAddresses().get(0).getUser());
        assertNotNull(resultId);

        Mockito.verify(userRepository, Mockito.times(1)).saveAndFlush(mockUser);
    }

    @Test
    @DisplayName("Deve listar apenas os endereços do cliente autenticado")
    void shouldListOnlyAddressesOfAuthenticatedCustomer() {
        String email = "cliente@teste.com";

        Address endereco1 = Address.builder()
                .id(UUID.randomUUID())
                .zipCode("01000-000")
                .street("Rua das Flores")
                .build();
        Address endereco2 = Address.builder()
                .id(UUID.randomUUID())
                .zipCode("02000-000")
                .street("Avenida do Mar")
                .build();

        User cliente = User.builder()
                .email(email)
                .addresses(new ArrayList<>())
                .build();
        cliente.addAddress(endereco1);
        cliente.addAddress(endereco2);

        User outroCliente = User.builder()
                .email("outro@teste.com")
                .addresses(new ArrayList<>())
                .build();
        outroCliente.addAddress(Address.builder()
                .id(UUID.randomUUID())
                .zipCode("99999-999")
                .street("Rua do Outro Cliente")
                .build());

        Mockito.when(userRepository.findByEmail(email)).thenReturn(Optional.of(cliente));
        Mockito.when(userRepository.findByEmail("outro@teste.com")).thenReturn(Optional.of(outroCliente));

        List<AddressResponseDTO> result = customerService.listAddressesByEmail(email);

        assertEquals(2, result.size());
        assertEquals(endereco1.getId(), result.get(0).id());
        assertEquals("01000-000", result.get(0).zipCode());
        assertEquals("Rua das Flores", result.get(0).street());
        assertEquals(endereco2.getId(), result.get(1).id());
        assertEquals("Avenida do Mar", result.get(1).street());
        assertTrue(result.stream().noneMatch(dto -> dto.street().equals("Rua do Outro Cliente")),
                "Endereços de outros clientes não devem ser retornados");

        List<AddressResponseDTO> outroResult = customerService.listAddressesByEmail("outro@teste.com");

        assertEquals(1, outroResult.size());
        assertEquals("Rua do Outro Cliente", outroResult.get(0).street());
        assertTrue(outroResult.stream().noneMatch(dto -> dto.street().equals("Rua das Flores")),
                "O outro cliente também não deve receber endereços alheios");

        Mockito.verify(userRepository, Mockito.times(1)).findByEmail(email);
        Mockito.verify(userRepository, Mockito.times(1)).findByEmail("outro@teste.com");
    }

    @Test
    @DisplayName("Deve retornar lista vazia quando o cliente autenticado não tiver endereços")
    void shouldReturnEmptyListWhenCustomerHasNoAddresses() {
        String email = "sem-endereco@teste.com";
        User cliente = User.builder().email(email).addresses(new ArrayList<>()).build();

        Mockito.when(userRepository.findByEmail(email)).thenReturn(Optional.of(cliente));

        List<AddressResponseDTO> result = customerService.listAddressesByEmail(email);

        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao listar endereços de cliente inexistente")
    void shouldThrowWhenListingAddressesOfUnknownCustomer() {
        String email = "fantasma@teste.com";

        Mockito.when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> customerService.listAddressesByEmail(email));
    }

    @Test
    @DisplayName("Deve remover o endereço do próprio cliente autenticado")
    void shouldDeleteOwnAddress() {
        String email = "cliente@teste.com";
        UUID addressId = UUID.randomUUID();

        User user = User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .addresses(new ArrayList<>())
                .build();
        Address address = Address.builder()
                .id(addressId)
                .zipCode("01000-000")
                .street("Rua das Flores")
                .build();
        user.addAddress(address);

        Mockito.when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        Mockito.when(addressRepository.findById(addressId)).thenReturn(Optional.of(address));

        customerService.deleteAddressByEmail(email, addressId);

        assertTrue(user.getAddresses().isEmpty(), "O endereço deve sair da coleção do usuário");
        Mockito.verify(addressRepository, Mockito.times(1)).delete(address);
    }

    @Test
    @DisplayName("Deve lançar EntityNotFoundException ao remover endereço inexistente")
    void shouldThrowWhenDeletingUnknownAddress() {
        String email = "cliente@teste.com";
        UUID addressId = UUID.randomUUID();

        User user = User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .addresses(new ArrayList<>())
                .build();

        Mockito.when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        Mockito.when(addressRepository.findById(addressId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> customerService.deleteAddressByEmail(email, addressId));

        Mockito.verify(addressRepository, Mockito.never()).delete(any());
    }

    @Test
    @DisplayName("Deve lançar AccessDeniedException ao tentar remover endereço de outro cliente (IDOR)")
    void shouldThrowAccessDeniedWhenDeletingAnotherCustomerAddress() {
        String email = "bruno@teste.com";
        UUID addressId = UUID.randomUUID();

        User dono = User.builder()
                .id(UUID.randomUUID())
                .email("ana@teste.com")
                .addresses(new ArrayList<>())
                .build();
        Address enderecoDoDono = Address.builder()
                .id(addressId)
                .zipCode("01000-000")
                .street("Rua das Flores")
                .build();
        dono.addAddress(enderecoDoDono);

        User atacante = User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .addresses(new ArrayList<>())
                .build();

        Mockito.when(userRepository.findByEmail(email)).thenReturn(Optional.of(atacante));
        Mockito.when(addressRepository.findById(addressId)).thenReturn(Optional.of(enderecoDoDono));

        assertThrows(AccessDeniedException.class,
                () -> customerService.deleteAddressByEmail(email, addressId));

        assertEquals(1, dono.getAddresses().size(), "O endereço do outro cliente não pode ser removido");
        Mockito.verify(addressRepository, Mockito.never()).delete(any());
    }

    @Test
    @DisplayName("Deve lançar exceção ao tentar adicionar o quarto endereço")
    void shouldThrowExceptionWhenMaxAddressesReached() {
        String email = "cliente@teste.com";
        User mockUser = User.builder().email(email).addresses(new ArrayList<>()).build();

        mockUser.addAddress(new Address());
        mockUser.addAddress(new Address());
        mockUser.addAddress(new Address());

        AddressCreateDTO dto = new AddressCreateDTO("01000-000", "Rua Nova");

        Mockito.when(userRepository.findByEmail(email)).thenReturn(Optional.of(mockUser));

        assertThrows(MaxAddressesReachedException.class, () -> customerService.addAddressByEmail(email, dto));

        Mockito.verify(userRepository, Mockito.never()).save(any());
    }
}
