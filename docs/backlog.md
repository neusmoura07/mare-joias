# Backlog Técnico — Maré Joias

> Origem: [Auditoria Técnica Inicial](./auditoria-inicial.md)  
> Última atualização: 2026-12-01

---

## P0 — Crítico (Segurança & Quebras de Contrato)

- [x] **Tarefa #1 — Corrigir escalação de privilégio em `POST /api/v1/auth/register`**
  - **Resumo do que foi alterado:** removido o campo `role` (e `@NotNull`) de `RegisterDTO.java`; `AuthController.register` passou a atribuir obrigatoriamente `Role.CUSTOMER`; atualizados `AuthStepDefs.java`, `authentication.feature` e `AuthControllerTest.java` (com novo teste anti-escalação enviando `"role": "ADMIN"` no payload JSON e validando persistência de `Role.CUSTOMER` via `ArgumentCaptor`).
  - **Validação:** `.\mvnw.cmd test-compile test -Dtest=AuthControllerTest,AuthorizationServiceTest` — `BUILD SUCCESS` (`6/6` testes passando: `AuthControllerTest` 4/4, `AuthorizationServiceTest` 2/2; JDK 21).
- [ ] **Tarefa #2 — Corrigir IDOR em Clientes e Checkout**
  - Validar em `CustomerController.updateCustomer` (`PUT /api/v1/customers/{id}`) que o recurso pertence ao usuário autenticado (ou usar `/me`).
  - Validar em `CheckoutService.processCheckout` que o `addressId` informado pertence ao `User` autenticado.
- [ ] **Tarefa #3 — Proteger Webhook de Pagamento (`POST /api/v1/payments/webhook`)**
  - Substituir payload aberto sem autenticação pela verificação oficial do Mercado Pago (assinatura `x-signature` + consulta do pagamento na API do Mercado Pago) e gravar `orders.payment_gateway_id`.
- [ ] **Tarefa #4 — Corrigir divergências de contrato Backend ↔ Frontend no Admin**
  - Ajustar `CANCELED` → `CANCELLED` em `frontend/src/routes/admin.vendas.tsx`.
  - Ajustar `produto?.category?.name` → `produto.categoryName` em `frontend/src/components/admin/ProductTable.tsx`.
- [ ] **Tarefa #5 — Alinhar `back-urls` do Mercado Pago e rotas de retorno**
  - Ajustar `mercadopago.back-urls` em `application.yml` e criar/conectar as rotas equivalentes no frontend.
- [ ] **Tarefa #6 — Isolar seed de Admin com senha fixa (`V3__Insert_Initial_Data.sql`)**
  - Remover credencial fixa de ambiente produtivo, restringindo dados iniciais de desenvolvimento a perfil local/dev e removendo fallbacks inseguros de segredos.

---

## P1 — Alto (Fluxo E2E, Regras de Negócio & Qualidade de Testes)

- [ ] **Implementar autenticação e conta de usuário no Frontend**
  - Criar rotas de Login, Cadastro e Minha Conta (conectando o ícone de conta no `site-header.tsx`), além do dashboard index `/admin` (`admin.index.tsx`) e validação real de expiração/role no acesso administrativo.
- [ ] **Centralizar cliente HTTP e variáveis de ambiente no Frontend**
  - Extrair URLs `http://localhost:8080/api/v1` hardcoded para `VITE_API_URL` e cliente HTTP compartilhado com tratamento de `401`/`403`.
- [ ] **Conectar filtros e busca no catálogo (`catalogo.tsx`)**
  - Ligar checkboxes de categoria, filtro de preço e busca do header (`?busca=`) aos query parameters de `GET /api/v1/products`.
- [ ] **Implementar estorno e controle concorrente de estoque**
  - Devolver estoque de `ProductSize` quando pagamento falhar/cancelar (`PaymentService`) e adicionar lock/controle transacional na baixa de estoque (`CheckoutService`).
- [ ] **Evitar exposição de entidade JPA no `ProductController.createProduct`**
  - Retornar DTO (`ProductDetailDTO` ou `ProductSummaryDTO`) em vez da entidade `Product` com proxy `LAZY`.
- [ ] **Habilitar execução da suíte BDD (Cucumber) e testes de segurança real**
  - Configurar `maven-surefire-plugin` no `pom.xml` para incluir `CucumberTestRunner`, mockar `MercadoPagoPaymentService` em `CucumberSpringConfiguration`, prover banco isolado para testes e cobrir `SecurityConfig`/`SecurityFilter` sem `addFilters = false`.
- [ ] **Adicionar testes automatizados no Frontend**
  - Configurar runner de testes e cobrir fluxos críticos (carrinho, catálogo, checkout, admin).

---

## P2 — Médio (Higiene de Repositório, Arquitetura & Evolução)

- [ ] **Padronizar gerenciador de pacotes no Frontend**
  - Definir entre Bun (`bun.lock`/`bunfig.toml`, padrão Lovable) ou npm (`package-lock.json`) e remover o lockfile redundante.
- [ ] **Limpar estrutura Git e resíduos na raiz**
  - Remover o `.git` obsoleto aninhado em `backend/`, excluir a pasta residual `mare/target` da raiz e remover `.idea/workspace.xml` do rastreamento Git.
- [ ] **Remover duplicações e código morto**
  - Remover declaração duplicada de `spring-security-test` no `pom.xml`, apagar classe vazia `checkout/domain/entity/ProductSize.java` e limpar tipos legados de mock em `frontend/src/types/index.ts`.
- [ ] **Unificar modelagem `User` / `Customer` e adequar CPF à LGPD**
  - Eliminar mapeamento duplicado da tabela `users` (resolvendo divergência `nullable = false` em `Customer.cpf`) e implementar proteção/criptografia de CPF conforme previsto na `V1`.
- [ ] **Melhorar observabilidade, upload e Rate Limit**
  - Substituir `System.out.println` por logger estruturado em `MercadoPagoPaymentService`, validar tipo/tamanho MIME no upload para Cloudinary e evoluir `RateLimitService` para suportar proxy reverso (`X-Forwarded-For`) e armazenamento distribuído se necessário.
