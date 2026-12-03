package br.com.marejoias.identity.domain.entity;

import br.com.marejoias.customer.domain.entity.Address;
import br.com.marejoias.identity.domain.enums.Role;
import br.com.marejoias.identity.security.CpfCryptoConverter;
import br.com.marejoias.identity.security.UserCpfEntityListener;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "users")
@EntityListeners(UserCpfEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 100, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /**
     * CPF mantido apenas em memória em texto claro enquanto a entidade está
     * carregada; na base de dados é persistido cifrado (AES-256-GCM, prefixo
     * {@code v1:}). Permanece nullable para suportar o administrador sem CPF.
     */
    @Convert(converter = CpfCryptoConverter.class)
    @Column(length = 255)
    private String cpf;

    /**
     * Blind index determinístico (HMAC-SHA256 em hexadecimal) usado para busca
     * e unicidade sem expor o CPF em claro.
     */
    @Column(name = "cpf_hash", length = 64, unique = true)
    private String cpfHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Address> addresses = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    public void addAddress(Address address) {
        addresses.add(address);
        address.setUser(this);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (this.role == Role.ADMIN) {
            return List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        }
        return List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    @Override
    public String getPassword() {
        return this.passwordHash; // Retorna o campo de hash
    }

    @Override
    public String getUsername() {
        return this.email; // No nosso sistema o login é o email
    }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return true; }
}
