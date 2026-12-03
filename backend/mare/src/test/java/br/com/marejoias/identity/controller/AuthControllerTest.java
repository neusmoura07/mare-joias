package br.com.marejoias.identity.controller;

import br.com.marejoias.identity.controller.dto.AuthenticationDTO;
import br.com.marejoias.identity.controller.dto.RegisterDTO;
import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.CpfProtectionService;
import br.com.marejoias.identity.service.TokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false) // Desligamos a segurança real para testar apenas o Controller
class AuthControllerTest {

    private static final String NORMALIZED_CPF = "12345678900";
    private static final String CPF_HASH = "a".repeat(64);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuthenticationManager authenticationManager;

    @MockBean
    private TokenService tokenService;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private PasswordEncoder passwordEncoder;

    @MockBean
    private CpfProtectionService cpfProtectionService;

    private void stubSuccessfulCpfProtection() {
        Mockito.when(cpfProtectionService.normalize(anyString())).thenReturn(NORMALIZED_CPF);
        Mockito.when(cpfProtectionService.blindIndex(NORMALIZED_CPF)).thenReturn(CPF_HASH);
    }

    @Test
    @DisplayName("Deve retornar 201 Created quando o registo for bem sucedido")
    void shouldReturn201WhenRegistrationIsSuccessful() throws Exception {
        RegisterDTO registerDTO = new RegisterDTO("Teste", "teste@teste.com", "123456", "12345678900");

        stubSuccessfulCpfProtection();
        Mockito.when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        Mockito.when(userRepository.existsByCpfHash(CPF_HASH)).thenReturn(false);
        Mockito.when(passwordEncoder.encode(anyString())).thenReturn("hashedPassword");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerDTO)))
                .andExpect(status().isCreated());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        Mockito.verify(userRepository, Mockito.times(1)).save(captor.capture());
        User savedUser = captor.getValue();
        assertEquals(Role.CUSTOMER, savedUser.getRole());
        assertEquals(NORMALIZED_CPF, savedUser.getCpf());
        assertEquals(CPF_HASH, savedUser.getCpfHash());
    }

    @Test
    @DisplayName("Deve normalizar CPF mascarado antes de verificar unicidade e salvar")
    void shouldNormalizeMaskedCpfBeforeSaving() throws Exception {
        RegisterDTO registerDTO = new RegisterDTO("Teste", "mascarado@teste.com", "123456", "123.456.789-00");

        Mockito.when(cpfProtectionService.normalize("123.456.789-00")).thenReturn(NORMALIZED_CPF);
        Mockito.when(cpfProtectionService.blindIndex(NORMALIZED_CPF)).thenReturn(CPF_HASH);
        Mockito.when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        Mockito.when(userRepository.existsByCpfHash(CPF_HASH)).thenReturn(false);
        Mockito.when(passwordEncoder.encode(anyString())).thenReturn("hashedPassword");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerDTO)))
                .andExpect(status().isCreated());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        Mockito.verify(userRepository).save(captor.capture());
        assertEquals(NORMALIZED_CPF, captor.getValue().getCpf());
        assertEquals(CPF_HASH, captor.getValue().getCpfHash());
    }

    @Test
    @DisplayName("Deve retornar 400 Bad Request quando o CPF não possuir 11 dígitos")
    void shouldReturn400WhenCpfIsInvalid() throws Exception {
        RegisterDTO registerDTO = new RegisterDTO("Teste", "cpf-invalido@teste.com", "123456", "123.456");

        Mockito.when(cpfProtectionService.normalize("123.456")).thenReturn("123456");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerDTO)))
                .andExpect(status().isBadRequest());

        Mockito.verify(userRepository, Mockito.never()).existsByCpfHash(anyString());
        Mockito.verify(userRepository, Mockito.never()).save(any(User.class));
    }

    @Test
    @DisplayName("Deve retornar 400 Bad Request quando o CPF já estiver registado")
    void shouldReturn400WhenCpfAlreadyExists() throws Exception {
        RegisterDTO registerDTO = new RegisterDTO("Teste", "cpf-duplicado@teste.com", "123456", "123.456.789-00");

        Mockito.when(cpfProtectionService.normalize("123.456.789-00")).thenReturn(NORMALIZED_CPF);
        Mockito.when(cpfProtectionService.blindIndex(NORMALIZED_CPF)).thenReturn(CPF_HASH);
        Mockito.when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        Mockito.when(userRepository.existsByCpfHash(CPF_HASH)).thenReturn(true);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerDTO)))
                .andExpect(status().isBadRequest());

        Mockito.verify(userRepository, Mockito.never()).save(any(User.class));
    }

    @Test
    @DisplayName("Deve retornar 400 Bad Request quando tentar registar um email já existente")
    void shouldReturn400WhenEmailAlreadyExists() throws Exception {
        RegisterDTO registerDTO = new RegisterDTO("Teste", "duplicado@teste.com", "123456", "12345678900");
        User existingUser = new User();

        Mockito.when(cpfProtectionService.normalize(anyString())).thenReturn(NORMALIZED_CPF);
        Mockito.when(userRepository.findByEmail("duplicado@teste.com")).thenReturn(Optional.of(existingUser));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerDTO)))
                .andExpect(status().isBadRequest());

        Mockito.verify(userRepository, Mockito.never()).save(any(User.class));
    }

    @Test
    @DisplayName("Deve atribuir sempre Role.CUSTOMER mesmo que o payload envie role ADMIN")
    void shouldAlwaysAssignCustomerRoleEvenWhenAdminRoleIsSentInPayload() throws Exception {
        String payload = """
                {
                  "name": "Admin Malicioso",
                  "email": "admin@teste.com",
                  "password": "123456",
                  "cpf": "12345678900",
                  "role": "ADMIN"
                }
                """;

        stubSuccessfulCpfProtection();
        Mockito.when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        Mockito.when(userRepository.existsByCpfHash(CPF_HASH)).thenReturn(false);
        Mockito.when(passwordEncoder.encode(anyString())).thenReturn("hashedPassword");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        Mockito.verify(userRepository, Mockito.times(1)).save(captor.capture());

        User savedUser = captor.getValue();
        assertEquals(Role.CUSTOMER, savedUser.getRole());
    }

    @Test
    @DisplayName("Deve retornar 200 OK e o Token quando o login for bem sucedido")
    void shouldReturn200AndTokenWhenLoginIsSuccessful() throws Exception {
        AuthenticationDTO authDTO = new AuthenticationDTO("teste@teste.com", "123456");
        User mockUser = new User();

        Authentication mockAuthentication = Mockito.mock(Authentication.class);
        Mockito.when(mockAuthentication.getPrincipal()).thenReturn(mockUser);
        Mockito.when(authenticationManager.authenticate(any())).thenReturn(mockAuthentication);
        Mockito.when(tokenService.generateToken(mockUser)).thenReturn("mocked-jwt-token");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(authDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("mocked-jwt-token"));
    }
}
