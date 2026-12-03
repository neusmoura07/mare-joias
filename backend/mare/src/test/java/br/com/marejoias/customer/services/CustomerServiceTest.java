package br.com.marejoias.customer.services;

import br.com.marejoias.customer.controller.dto.AddressCreateDTO;
import br.com.marejoias.customer.controller.dto.CustomerUpdateDTO;
import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.customer.exception.MaxAddressesReachedException;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private UserRepository userRepository;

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
