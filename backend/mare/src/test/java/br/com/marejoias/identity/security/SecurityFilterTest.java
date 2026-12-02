package br.com.marejoias.identity.security;

import br.com.marejoias.identity.domain.entity.User;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.repository.UserRepository;
import br.com.marejoias.identity.service.TokenService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityFilterTest {

    @Mock
    private TokenService tokenService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private FilterChain filterChain;

    @AfterEach
    void limparContextoDeSeguranca() {
        SecurityContextHolder.clearContext();
    }

    private SecurityFilter newFilter() {
        return new SecurityFilter(tokenService, userRepository);
    }

    private User customer() {
        return User.builder()
                .id(UUID.randomUUID())
                .name("Cliente Teste")
                .email("cliente@teste.com")
                .passwordHash("hash")
                .role(Role.CUSTOMER)
                .build();
    }

    @Test
    @DisplayName("Deve seguir a cadeia sem autenticar quando não existe header Authorization")
    void shouldContinueWithoutAuthenticationWhenAuthorizationHeaderIsMissing() throws Exception {
        SecurityFilter filter = newFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(tokenService, userRepository);
    }

    @Test
    @DisplayName("Deve seguir a cadeia sem autenticar quando o token é inválido")
    void shouldNotAuthenticateWhenTokenIsInvalid() throws Exception {
        SecurityFilter filter = newFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer token-invalido");
        when(tokenService.validateToken("token-invalido")).thenReturn("");

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(userRepository, never()).findByEmail(anyString());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("Deve seguir a cadeia sem autenticar quando o token está expirado")
    void shouldNotAuthenticateWhenTokenIsExpired() throws Exception {
        SecurityFilter filter = newFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer token-expirado");
        // TokenService.validateToken devolve string vazia para tokens inválidos ou expirados
        when(tokenService.validateToken("token-expirado")).thenReturn("");

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(userRepository, never()).findByEmail(anyString());
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("Deve seguir a cadeia sem autenticar quando o token válido não tem utilizador associado")
    void shouldNotAuthenticateWhenUserDoesNotExist() throws Exception {
        SecurityFilter filter = newFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer token-valido");
        when(tokenService.validateToken("token-valido")).thenReturn("fantasma@teste.com");
        when(userRepository.findByEmail("fantasma@teste.com")).thenReturn(Optional.empty());

        RuntimeException exception = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> filter.doFilter(request, response, filterChain));

        assertEquals("Usuário não encontrado.", exception.getMessage());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    @DisplayName("Deve popular o SecurityContextHolder com o utilizador e as authorities do token válido")
    void shouldPopulateSecurityContextWhenTokenIsValid() throws Exception {
        SecurityFilter filter = newFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        User user = customer();
        request.addHeader("Authorization", "Bearer token-valido");
        when(tokenService.validateToken("token-valido")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        filter.doFilter(request, response, filterChain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertEquals(user, authentication.getPrincipal());
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_CUSTOMER".equals(authority.getAuthority())));
        verify(filterChain).doFilter(request, response);
    }
}
