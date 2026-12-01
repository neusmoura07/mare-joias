# ADR-001: Atribuição Obrigatória de `Role.CUSTOMER` no Registro Público

- **Status:** Aceita e implementada  
- **Data:** 2026-12-01  
- **Módulo afetado:** `identity` (`backend/mare`)  
- **Referências:** [Auditoria Técnica Inicial](../auditoria-inicial.md) · [Backlog Técnico](../backlog.md)

---

## Contexto

Durante a auditoria inicial do backend, identificou-se que o endpoint público `POST /api/v1/auth/register` (liberado com `permitAll()` em `SecurityConfig`) recebia o campo `role` diretamente no `RegisterDTO` com validação `@NotNull` e o persistia sem restrição no método `AuthController.register` via `.role(data.role())`.

Como `Role` possui os valores `ADMIN` e `CUSTOMER`, qualquer usuário externo sem autenticação conseguia enviar `"role": "ADMIN"` na requisição de cadastro e obter um token JWT com privilégios administrativos completos sobre o catálogo e pedidos.

---

## Decisão

1. **Remover `role` do contrato público de registro (`RegisterDTO.java`):** o DTO de entrada passa a aceitar exclusivamente `name`, `email`, `password` e `cpf`.
2. **Fixar `Role.CUSTOMER` no servidor (`AuthController.java`):** todo usuário criado via `POST /api/v1/auth/register` recebe obrigatoriamente `Role.CUSTOMER` diretamente na camada de aplicação.
3. **Tolerar campos desconhecidos na desserialização:** mantém-se o comportamento padrão do Jackson no Spring Boot (`FAIL_ON_UNKNOWN_PROPERTIES = false`), garantindo que, mesmo se um payload JSON contiver `"role": "ADMIN"`, o campo seja ignorado e a conta criada seja sempre `Role.CUSTOMER`.
4. **Alinhar os testes unitários/WebMvc e especificações BDD:** atualizados `AuthControllerTest` (incluindo teste dedicado com `"role": "ADMIN"` no JSON bruto e verificação via `ArgumentCaptor<User>`), `AuthStepDefs` e `authentication.feature`.

### Alternativas consideradas
- **Manter `role` no `RegisterDTO` e apenas ignorar no controller:** rejeitada porque manteria `@NotNull Role role` obrigatório no contrato público da API, obrigando clientes legítimos a enviar um campo sem efeito e gerando ambiguidade na documentação/testes.
- **Validar `role == CUSTOMER` retornando `400`/`403`:** rejeitada por manter acoplamento desnecessário do cliente público com detalhes internos de autorização; o registro público de loja deve possuir um único papel implícito.

---

## Consequências

### Positivas
- Elimina a vulnerabilidade crítica de escalação de privilégio no cadastro público.
- Simplifica e torna mais seguro o contrato da API pública de registro.
- Previne regressões por meio de teste automatizado específico em `AuthControllerTest`.

### Negativas / Pontos de atenção
- Clientes ou testes que enviavam o campo `role` no payload continuam funcionando (campo ignorado pelo Jackson), mas DTOs/instanciações em código Java (como em `AuthStepDefs`) precisam usar o construtor de 4 argumentos.
- A criação futura de novos usuários `ADMIN` não poderá usar `/api/v1/auth/register`, devendo ocorrer por mecanismo administrativo dedicado (endpoint protegido por `ADMIN`, CLI/script operacional ou provisionamento seguro fora de migrations públicas).
