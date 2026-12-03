package br.com.marejoias.customer.controller;

import br.com.marejoias.customer.controller.dto.AddressCreateDTO;
import br.com.marejoias.customer.controller.dto.AddressResponseDTO;
import br.com.marejoias.customer.controller.dto.CustomerUpdateDTO;
import br.com.marejoias.customer.services.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    @PutMapping("/{id}")
    public ResponseEntity<Void> updateCustomer(@PathVariable UUID id,
                                               Principal principal,
                                               @RequestBody CustomerUpdateDTO dto) {
        customerService.updateCustomer(id, principal.getName(), dto);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me/addresses")
    public ResponseEntity<List<AddressResponseDTO>> listAddresses(Principal principal) {
        return ResponseEntity.ok(customerService.listAddressesByEmail(principal.getName()));
    }

    @DeleteMapping("/me/addresses/{addressId}")
    public ResponseEntity<Void> deleteAddress(@PathVariable UUID addressId, Principal principal) {
        customerService.deleteAddressByEmail(principal.getName(), addressId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/me/addresses")
    public ResponseEntity<Map<String, UUID>> addAddress(Principal principal, @RequestBody AddressCreateDTO dto) {
        UUID novoAddressId = customerService.addAddressByEmail(principal.getName(), dto);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("addressId", novoAddressId));
    }
}