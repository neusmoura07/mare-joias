# Backlog Técnico — Maré Joias

> Origem: [Auditoria Técnica Inicial](./auditoria-inicial.md)  
> Última atualização: 2026-12-01

---

## P0 — Crítico (Segurança & Quebras de Contrato)

- [x] **Tarefa #1 — Corrigir escalação de privilégio em `POST /api/v1/auth/register`**
  - **Resumo do que foi alterado:** removido o campo `role` (e `@NotNull`) de `RegisterDTO.java`; `AuthController.register` passou a atribuir obrigatoriamente `Role.CUSTOMER`; atualizados `AuthStepDefs.java`, `authentication.feature` e `AuthControllerTest.java` (com novo teste anti-escalação enviando `"role": "ADMIN"` no payload JSON e validando persistência de `Role.CUSTOMER` via `ArgumentCaptor`).
  - **Validação:** `.\mvnw.cmd test-compile test -Dtest=AuthControllerTest,AuthorizationServiceTest` — `BUILD SUCCESS` (`6/6` testes passando: `AuthControllerTest` 4/4, `AuthorizationServiceTest` 2/2; JDK 21).
- [x] **Tarefa #2 — Corrigir IDOR em Clientes e Checkout**
  - **Resumo do que foi alterado:** `CustomerController.updateCustomer` passou a repassar `Principal` para `CustomerService.updateCustomer`, validando que o `Customer` alvo pertence ao e-mail autenticado; `CheckoutService.processCheckout` passou a validar que `address.getCustomer().getId()` coincide com `user.getId()` antes de baixar estoque, criar pedido ou chamar o Mercado Pago; `GlobalExceptionHandler` passou a tratar `AccessDeniedException` retornando `403 Forbidden` com `ErrorResponse` padronizado (e `EntityNotFoundException` nos lookups de cliente/endereço retornando `404`). Testes atualizados/criados em `CustomerControllerTest`, `CustomerServiceTest`, `CheckoutControllerTest` e `CheckoutServiceTest`.
  - **Validação:** `.\mvnw.cmd test-compile test -Dtest=CustomerControllerTest,CustomerServiceTest,CheckoutControllerTest,CheckoutServiceTest` — `BUILD SUCCESS` (`13/13` testes passando: `CustomerControllerTest` 3/3, `CustomerServiceTest` 4/4, `CheckoutControllerTest` 2/2, `CheckoutServiceTest` 4/4; JDK 21; QA Reviewer: **APROVADO**). ([T02](./tasks/concluidas/T02-corrigir-idor-clientes-checkout.md) · [ADR-002](./adr/002-validacao-posse-idor-clientes-checkout.md))
- [x] **Tarefa #3 — Proteger Webhook de Pagamento (`POST /api/v1/payments/webhook`)**
  - **Resumo do que foi alterado:** substituído `PaymentWebhookDTO` aberto pelo payload oficial do Mercado Pago e removido `PaymentResult`; criado `MercadoPagoWebhookVerifier` validando assinatura `x-signature` (HMAC-SHA256 com comparação constante `MessageDigest.isEqual` usando `mercadopago.webhook-secret`); `MercadoPagoPaymentService` passou a consultar o pagamento real via `PaymentClient.get(paymentId)` (`MercadoPagoPaymentDetails`) e preencher `paymentGatewayId`; `CheckoutService` persiste o `paymentGatewayId` da preferência; `PaymentService`/`PaymentController` validam assinatura antes de qualquer consulta (`401`), ignoram eventos != `payment` (`200`), bloqueiam pagamento duplo (`422`), mapeiam status reais (`approved` → `PAID`, recusados/cancelados → `CANCELLED`) e gravam `orders.payment_gateway_id`. Atualizados testes unitários/WebMvc e cenários BDD (`payment_webhook.feature`, `PaymentWebhookStepDefs`, `CucumberSpringConfiguration`).
  - **Validação:** `.\mvnw.cmd test-compile test` — `BUILD SUCCESS` (**76/76** testes unitários/`@WebMvcTest` passando com JDK 21: `MercadoPagoWebhookVerifierTest` 8/8, `PaymentServiceTest` 10/10, `PaymentControllerTest` 5/5 e demais suítes 53/53; `test-compile` OK para BDD; runtime do `CucumberTestRunner` pendente de PostgreSQL ativo em `localhost:5432`; QA Reviewer: **APROVADO**). ([T03](./tasks/concluidas/T03-proteger-webhook-mercadopago.md) · [ADR-003](./adr/003-protecao-webhook-mercadopago.md))
- [x] **Tarefa #4 — Corrigir divergências de contrato Backend ↔ Frontend no Admin**
  - **Resumo do que foi alterado:** ajustado `<option value="CANCELLED">` em `frontend/src/routes/admin.vendas.tsx` (alinhado a `OrderStatus.CANCELLED`); atualizada a interface `Product` (`categoryName: string | null`, `imageUrl: string | null`), a renderização `{produto.categoryName || 'Sem categoria'}` e a tipagem do `<Link to="/admin/produtos/$id/editar" params={{ id: produto.id }}>` em `frontend/src/components/admin/ProductTable.tsx` (alinhado a `ProductSummaryDTO` e ao TanStack Router).
  - **Validação:** `tsc --noEmit` (zero erros nos 2 arquivos), `eslint --rule "prettier/prettier: off"` nos 2 arquivos (`0` erros/warnings), `npm run build` (`exit code 0`) e teste interativo no navegador via Portal Maestri confirmando `/admin/produtos` e `PATCH {"status":"CANCELLED"}` em `/admin/vendas` sem erros no console (QA Reviewer: **APROVADO**). ([T04](./tasks/concluidas/T04-corrigir-contrato-admin-frontend.md))
- [x] **Tarefa #5 — Alinhar `back-urls` do Mercado Pago e rotas de retorno**
  - **Resumo do que foi alterado:** ajustado `mercadopago.back-urls` em `backend/mare/src/main/resources/application.yml` para `http://localhost:3000/checkout/{sucesso,pendente,erro}` com suporte a `MP_BACK_URL_SUCCESS/PENDING/FAILURE`; criados `frontend/src/components/checkout-return-view.tsx` (`parseMercadoPagoReturnSearch` aceitando `string | number` finito em chaves snake_case e fallback `mare_last_order_id` via `useEffect` pós-hidratação) e as rotas non-nested `checkout_.sucesso.tsx`, `checkout_.pendente.tsx` e `checkout_.erro.tsx` (regenerando `routeTree.gen.ts`).
  - **Validação:** Backend `.\mvnw.cmd test-compile test` (`76/76` passando, JDK 21); Frontend `npm run build`, `tsc --noEmit` (zero erros nos arquivos novos/`routeTree.gen.ts`), `eslint --rule "prettier/prettier: off"` (`0` erros/warnings) e validação interativa no navegador via Portal Maestri nas 3 rotas (QA Reviewer: **APROVADO** após correção do parsing numérico de `payment_id`). ([T05](./tasks/concluidas/T05-alinhar-back-urls-mercadopago.md) · [ADR-004](./adr/004-alinhamento-back-urls-rotas-retorno-checkout.md))
- [x] **Tarefa #6 — Isolar seed de Admin com senha fixa (`V3__Insert_Initial_Data.sql`) e hardening de `application.yml`**
  - **Resumo do que foi alterado:** movido `V3__Insert_Initial_Data.sql` de `db/migration/` para `db/dev/`; endurecido `application.yml` como base fail-fast sem fallbacks hardcoded para `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, `CLOUDINARY_URL`, `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET` e `MP_BACK_URL_*` (com `show-sql: false`, `include-message: never`, `include-binding-errors: never`, `baseline-on-migrate: false` e sem `spring.profiles.default: dev`); criados `application-prod.yml` e `application-dev.yml` (`classpath:db/dev`); isolado `src/test/resources/application.properties`; adicionados `ProductionHardeningConfigTest` (`5/5`) e cenário BDD em `security_policies.feature` / `SecurityPoliciesStepDefs`.
  - **Validação:** `.\mvnw.cmd test-compile test` (JDK 21) — `BUILD SUCCESS` (**81/81** testes passando; QA Reviewer: **APROVADO**; Security Reviewer: **APROVADO EM SEGURANÇA**). ([T06](./tasks/concluidas/T06-isolar-seed-admin-e-hardening-prod.md) · [ADR-005](./adr/005-isolamento-seed-dev-e-hardening-configuracao.md))

---

## P1 — Alto (Fluxo E2E, Regras de Negócio & Qualidade de Testes)

- [x] **Implementar autenticação e conta de usuário no Frontend**
  - Criar rotas de Login, Cadastro e Minha Conta (conectando o ícone de conta no `site-header.tsx`), além do dashboard index `/admin` (`admin.index.tsx`) e validação real de expiração/role no acesso administrativo.
  - **Concluído em T07 (`feat/auth-minha-conta-frontend`) — Aprovado pelo QA Reviewer (estático + navegador Portal) e Security Reviewer (AppSec):** criados `auth.ts`, `login.tsx`, `cadastro.tsx`, `minha-conta.tsx` e `admin.index.tsx`; atualizados `api.ts`, `site-header.tsx`, `admin.tsx` (guarda com validação real via `GET /api/v1/admin/orders` tratando `401`/`403` sem renderizar `<Outlet />` antes da checagem), `checkout.tsx` e `routeTree.gen.ts`. (ADR-006 registrado.
- [x] **Centralizar cliente HTTP e variáveis de ambiente no Frontend**
  - Extrair URLs `http://localhost:8080/api/v1` hardcoded para `VITE_API_URL` e cliente HTTP compartilhado com tratamento de `401`/`403`.
  - **Concluído em T08 (`refactor/frontend-http-client-env`) — Aprovado pelo QA Reviewer:** criados `src/lib/http.ts` (`API_BASE_URL` via `VITE_API_URL`, `ApiHttpError`, suporte a JSON/`FormData`, limpeza de token em `401` autenticado e preservação em `403`), `src/vite-env.d.ts` e `.env.example`; migrados `services/api.ts`, `services/productService.ts`, `components/admin/*` e `routes/admin.*`. Validado com `npm run build`, `tsc --noEmit` (0 erros) e `eslint` (0 erros/warnings).
- [x] **Conectar filtros e busca no catálogo (`catalogo.tsx`)**
  - Ligar checkboxes de categoria, filtro de preço e busca do header (`?busca=`) aos query parameters de `GET /api/v1/products`.
  - **Concluído em T09 (`feat/catalogo-filtros-busca-frontend`) — Aprovado pelo QA Reviewer (estático + navegador Portal):** evoluído `getProducts` em `productService.ts` (com retrocompatibilidade), configurado `validateSearch` opcional (`busca?`, `categoria?`) em `catalogo.tsx`, conectados checkboxes de categoria (`categorySlug` único ou paralelo para multi-seleção), filtro interativo de preço, ordenação e busca/links no `site-header.tsx`. Validado com `npm run build`, `tsc --noEmit` (0 erros), `eslint` e Portal.
- [x] **Implementar estorno, controle concorrente de estoque e conferência de valor pago**
  - Devolver estoque de `ProductSize` quando pagamento falhar/cancelar (`PaymentService`), adicionar lock/controle transacional na baixa de estoque (`CheckoutService`) e validar `transactionAmount` e `currencyId` (`BRL`) do Mercado Pago contra `order.totalAmountCents` no webhook (defesa em profundidade).
  - **Concluído em T10 (`fix/estoque-concorrencia-estorno-pagamento`) — Aprovado por QA Reviewer e Security Reviewer (AppSec):** `ProductSizeRepository` com `PESSIMISTIC_WRITE`, `CheckoutService` com ordenação determinística por `sizeId` e cache transacional em `Map<UUID, ProductSize>`, `MercadoPagoPaymentDetails`/`MercadoPagoPaymentService` propagando `transactionAmount` e `currencyId`, e `PaymentService` validando `BRL` + valor exato em centavos (incluindo frete), bloqueando `approved` em `CANCELLED` e estornando estoque de forma idempotente. Maven JDK 21: `128/128` testes (`94` unitários/contexto + `34` BDD), `0` falhas. ADR-007 registrado.
- [x] **Evitar exposição de entidade JPA no `ProductController.createProduct`**
  - Retornar DTO (`ProductDetailDTO` ou `ProductSummaryDTO`) em vez da entidade `Product` com proxy `LAZY`.
  - **Concluído em T11 (`refactor/product-create-dto`) — Aprovado pelo QA Reviewer:** `ProductController.createProduct` passou a retornar `ResponseEntity<ProductSummaryDTO>` (`201 Created`) via `ProductSummaryDTO.from(product)` sem importar/expor a entidade `Product`; atualizados `ProductControllerTest` (`@WebMvcTest`) e cenário BDD em `catalog_management.feature`/`CatalogManagementStepDefs`. Maven JDK 21: `129/129` testes (`94` unitários/contexto + `35` BDD), `0` falhas.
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
