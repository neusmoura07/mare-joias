package br.com.marejoias.identity.controller;

import br.com.marejoias.identity.controller.dto.AuthenticationDTO;
import br.com.marejoias.identity.controller.dto.LoginResponseDTO;
import br.com.marejoias.identity.controller.dto.RegisterDTO;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.CpfProtectionService;
import br.com.marejoias.identity.service.TokenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final TokenService tokenService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CpfProtectionService cpfProtectionService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(@RequestBody @Valid AuthenticationDTO data) {
        var usernamePassword = new UsernamePasswordAuthenticationToken(data.email(), data.password());
        var auth = this.authenticationManager.authenticate(usernamePassword);
        var token = tokenService.generateToken((User) auth.getPrincipal());

        return ResponseEntity.ok(new LoginResponseDTO(  token));
    }

    @PostMapping("/register")
    public ResponseEntity<Void> register(@RequestBody @Valid RegisterDTO data) {
        // Normaliza o CPF (remove pontos/hífen) e exige exatamente 11 dígitos.
        String normalizedCpf = cpfProtectionService.normalize(data.cpf());
        if (normalizedCpf == null || normalizedCpf.length() != 11) {
            return ResponseEntity.badRequest().build();
        }

        // Resposta genérica (400) para não enumerar se o conflito foi email ou CPF.
        if (this.userRepository.findByEmail(data.email()).isPresent()) {
            return ResponseEntity.badRequest().build();
        }

        String cpfHash = cpfProtectionService.blindIndex(normalizedCpf);
        if (this.userRepository.existsByCpfHash(cpfHash)) {
            return ResponseEntity.badRequest().build();
        }

        // Criptografa a senha com BCrypt antes de salvar
        String encryptedPassword = passwordEncoder.encode(data.password());

        User newUser = User.builder()
                .name(data.name())
                .email(data.email())
                .passwordHash(encryptedPassword) // Salvando o hash, e não a senha pura!
                .cpf(normalizedCpf)
                .cpfHash(cpfHash)
                .role(Role.CUSTOMER)
                .build();

        this.userRepository.save(newUser);

        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
