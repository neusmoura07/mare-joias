# Auditoria Técnica Inicial — Projeto Maré Joias

> **Data:** 2026-12-01  
> **Escopo:** `backend/mare` e `frontend/`  
> **Natureza:** Diagnóstico inicial de arquitetura, funcionalidades, testes, integrações externas e dívidas técnicas.

---

## 1. Arquitetura Atual e Principais Dependências

### 1.1 Estrutura do Monorepo e Repositórios
- O repositório raiz contém a aplicação dividida em `backend/mare` e `frontend/`.
- Existe um repositório Git legado aninhado em `backend/.git` (divergente do repositório raiz) e uma pasta residual `mare/target` na raiz do projeto.
- O arquivo `.idea/workspace.xml` está versionado no repositório raiz.

### 1.2 Backend (`backend/mare/pom.xml`)
Arquitetura modular por domínio sob `br.com.marejoias` (`MareApplication.java`):
- **Stack base:** Java 21, Spring Boot `3.3.4`, Maven Wrapper (`mvnw` / `mvnw.cmd`).
- **Persistência & Migrações:** Spring Data JPA (`ddl-auto: validate` em `application.yml`), PostgreSQL (`16-alpine` + `pgadmin` em `docker-compose.yml`) e Flyway (`flyway-core`, `flyway-database-postgresql` com `V1__create_initial_tables.sql`, `V2__create_addresses_table.sql`, `V3__Insert_Initial_Data.sql`).
- **Segurança:** Spring Security stateless (`SessionCreationPolicy.STATELESS`) + `@EnableMethodSecurity` (`SecurityConfig.java`), filtro JWT (`SecurityFilter.java`) usando `com.auth0:java-jwt` `4.4.0` (`TokenService.java`).
- **Módulos de negócio:**
  - `identity`: registro, login, `User`, `Role` (`ADMIN` / `CUSTOMER`), autenticação JWT (`AuthController`, `AuthorizationService`, `TokenService`).
  - `catalog`: `Category`, `Product`, `ProductSize`, paginação/filtros e upload de imagens (`ImageStorageService` / `CloudinaryStorageService`).
  - `customer`: `Customer` e `Address` (limite de 3 endereços por cliente).
  - `checkout`: `Order`, `OrderItem`, `OrderStatus`, criação de pedidos e consulta de histórico/gestão admin (`CheckoutService`, `OrderQueryService`).
  - `payment`: integração Checkout Pro (`MercadoPagoPaymentService`) e webhook (`PaymentController` / `PaymentService`).
  - `infra`: tratamento global de exceções (`GlobalExceptionHandler`), Rate Limit em memória por IP (`RateLimitConfig`, `RateLimitFilter`, `RateLimitService`) e setup do Mercado Pago (`MercadoPagoSetup`).
- **Integrações SDK:** `com.mercadopago:sdk-java` (`2.1.27`), `com.cloudinary:cloudinary-http44` (`1.36.0`).
- **Testes:** `spring-boot-starter-test`, `spring-security-test` (declarada em duplicidade no `pom.xml`), Cucumber `7.15.0` (`cucumber-java`, `cucumber-spring`, `cucumber-junit-platform-engine`) e `junit-platform-suite`.

### 1.3 Frontend (`frontend/package.json`)
Aplicação React + TypeScript com SSR e file-based routing via TanStack Start + configuração Lovable:
- **Stack base:** React `19.2.0`, TypeScript `5.8.3`, Vite `8.1.5` via `@lovable.dev/vite-tanstack-config` (`2.23.1`) e `nitro` (`3.0.260603-beta`, com Cloudflare como target padrão segundo comentário em `vite.config.ts`).
- **Roteamento e Estado:** `@tanstack/react-router` (`1.170.18`), `@tanstack/react-start` (`1.168.32`), `@tanstack/react-query` (`5.101.1`) e contexto local de carrinho (`src/contexts/cart-context.tsx`).
- **UI & Formulários:** Tailwind CSS `4.2.1` (`@tailwindcss/vite`), componentes Radix UI / shadcn (`src/components/ui/`), `lucide-react`, `react-hook-form`, `zod`, `@hookform/resolvers`, `sonner`, `recharts`.

---

## 2. Funcionalidades Já Implementadas

### 2.1 Backend
- **Identidade e Acesso:** `POST /api/v1/auth/register` e `POST /api/v1/auth/login` com BCrypt e JWT (expiração de 2h em `-03:00`) em `AuthController.java`.
- **Catálogo Público e Admin:**
  - Público: listagem paginada de ativos com filtro opcional por `name` e `categorySlug` (`GET /api/v1/products`) e detalhe por slug (`GET /api/v1/products/{slug}`).
  - Admin (`@PreAuthorize("hasRole('ADMIN')")`): listagem de todos os produtos ativos/inativos (`GET /api/v1/products/todos`), detalhe por ID (`GET /api/v1/products/id/{id}`), criação/edição/ativação/inativação de produtos (`ProductController`), criação/edição/inativação em cascata de categorias (`CategoryController`), cadastro de tamanhos (`POST /api/v1/products/{productId}/sizes`), atualização de estoque por tamanho com recálculo do estoque global (`PATCH /api/v1/products/{productId}/sizes/{sizeId}/stock`) e upload de imagem para Cloudinary (`POST /api/v1/products/{productId}/image`).
- **Clientes e Endereços:** `PUT /api/v1/customers/{id}` e `POST /api/v1/customers/me/addresses` com limite de até 3 endereços (`CustomerService`).
- **Checkout, Pedidos e Pagamentos:**
  - `POST /api/v1/checkout` cria `Order` (`PENDING`) + `OrderItem` com snapshot de nome/preço, deduz estoque por `ProductSize` e gera link Checkout Pro do Mercado Pago (`CheckoutService`).
  - `GET /api/v1/orders/my-orders` (histórico do cliente), `GET /api/v1/admin/orders` e `PATCH /api/v1/admin/orders/{orderId}/status` (`OrderQueryController`).
  - `POST /api/v1/payments/webhook` atualiza status (`SUCCESS` -> `PAID`, `FAILED` -> `CANCELLED`) com bloqueio HTTP `422` para pedidos já pagos (`PaymentService`).
- **Infraestrutura:** CORS configurável, Rate Limiting (`100` req/min padrão por IP em `/api/*`) e tratamento padronizado de exceções (`GlobalExceptionHandler`, `CatalogExceptionHandler`, `CustomerExceptionHandler`).

### 2.2 Frontend
- **Loja Pública:**
  - Home (`src/routes/index.tsx`) consumindo os 4 primeiros produtos da API.
  - Catálogo (`src/routes/catalogo.tsx`) buscando até 50 produtos da API com ordenação por preço (`featured`, `low`, `high`).
  - Detalhe da joia (`src/routes/produto.$slug.tsx`) com SSR loader, seleção de tamanho, trava visual de estoque, alerta de baixo estoque (`<= 3`) e vitrine de sugestões.
  - Carrinho global persistido em `localStorage` (`mare_cart_items`) com `CartDrawer` (`src/components/cart-drawer.tsx`).
  - Checkout (`src/routes/checkout.tsx`) integrado ao fluxo: cria endereço -> cria sessão de checkout -> limpa carrinho -> redireciona para `paymentUrl`.
  - Página estática de confirmação (`src/routes/pedido-confirmado.tsx`).
- **Painel Admin (`src/routes/admin.tsx`):**
  - Listagem e ativação/inativação de produtos (`src/routes/admin.produtos.index.tsx`).
  - Criação de produto (`src/routes/admin.produtos.novo.tsx`) e edição completa com upload de imagem e gestão de tamanhos/estoque (`src/routes/admin.produtos.$id.editar.tsx`).
  - Gestão de vendas/pedidos (`src/routes/admin.vendas.tsx`).

---

## 3. Estado Atual dos Testes

### 3.1 Backend — Unitários e Slice (`*Test.java`)
- Existem **16 classes `*Test.java`** em `backend/mare/src/test/java` (8 unitários com Mockito e 8 `@WebMvcTest`).
- Conforme os relatórios existentes em `backend/mare/target/surefire-reports` (executados em `12/11/2026`), os 16 conjuntos totalizam **55 testes executados com 0 falhas, 0 erros e 0 ignorados**.
- **Limitação observada:** todos os `@WebMvcTest` utilizam `@AutoConfigureMockMvc(addFilters = false)`, desabilitando o `SecurityFilter` e a cadeia de segurança real, além de não validarem `@EnableMethodSecurity` ou persistência real em PostgreSQL.

### 3.2 Backend — Integração / Cucumber BDD
- Existem **11 arquivos `.feature`** em `backend/mare/src/test/resources/features` cobrindo catálogo, paginação/filtros, upload de imagem, checkout, histórico de pedidos, perfil de cliente, autenticação, exceções globais, CORS/rate limit e webhook.
- **Problemas estruturais na suíte BDD:**
  1. **Não executa no `mvn test` padrão:** `CucumberTestRunner.java` não segue o padrão `*Test.java` e não há configuração do `maven-surefire-plugin` no `pom.xml` para incluí-lo; `target/cucumber-reports.html` não existe.
  2. **Dependência de banco externo:** não há H2 nem Testcontainers no `pom.xml`. O perfil `test` (`src/test/resources/application.properties`) herda o PostgreSQL `localhost:5432/joalheria_db` de `application.yml`.
  3. **Mock incompleto de integrações externas:** `CucumberSpringConfiguration.java` mocka `ImageStorageService` (Cloudinary), mas **não mocka `MercadoPagoPaymentService`**, fazendo o cenário de sucesso de `checkout_api.feature` depender de chamada real à API do Mercado Pago.
  4. Há um arquivo de dump do Surefire (`target/surefire-reports/2026-11-12T21-26-23_988.dumpstream`) apontando alerta de manifest-jar com caminhos absolutos no Windows.

### 3.3 Frontend
- **Ausência total de testes:** não há arquivos de teste em `frontend/src/` nem script `test` em `frontend/package.json` (apenas `lint` e `format`).

---

## 4. Integrações Externas

1. **Mercado Pago (`sdk-java:2.1.27`):**
   - Configurado via `MercadoPagoSetup.java` e consumido em `MercadoPagoPaymentService.java` (Checkout Pro `PreferenceClient`).
   - **Gaps críticos:**
     - `mercadopago.back-urls` em `application.yml` aponta para `https://localhost:3000/checkout/{sucesso,pendente,erro}`, mas o frontend roda em `http://localhost:3000` e nenhuma dessas rotas existe (há apenas `/pedido-confirmado`).
     - A coluna `orders.payment_gateway_id` nunca é preenchida após criar a preferência.
     - `POST /api/v1/payments/webhook` é público (`permitAll()`), aceita um DTO customizado (`orderId`, `paymentStatus`) incompatível com o payload oficial IPN/Webhook do Mercado Pago e **não valida assinatura (`x-signature`) nem consulta o pagamento na API do Mercado Pago**.
2. **Cloudinary (`cloudinary-http44:1.36.0`):**
   - Implementado atrás da interface `ImageStorageService` em `CloudinaryStorageService.java`.
   - Não possui validação explícita de extensão, tipo MIME ou tamanho de arquivo no controller/service além do limite padrão do Spring Multipart.
3. **Lovable (`frontend/AGENTS.md`):**
   - O frontend mantém vínculo ativo com o Lovable: `AGENTS.md` proíbe reescrita de histórico Git publicado (`force push`, `rebase`, `amend`, `squash`).
   - O build/dev depende de `@lovable.dev/vite-tanstack-config`, existe telemetria de erros em `src/lib/lovable-error-reporting.ts` e exclusão da janela de supply-chain (`24h`) para pacotes `@lovable.dev/*` em `bunfig.toml`.

---

## 5. Riscos, Inconsistências e Dívidas Técnicas Encontradas

### 5.1 Segurança (Severidade Alta)
1. **Escalação de privilégio no cadastro (`AuthController.register`):** `POST /api/v1/auth/register` é `permitAll()` e atribui `.role(data.role())` diretamente a partir de `RegisterDTO` — qualquer usuário pode se cadastrar como `ADMIN`.
2. **IDOR em Clientes e Checkout:**
   - `CustomerController.updateCustomer` (`PUT /api/v1/customers/{id}`) não valida se `id` pertence ao usuário autenticado.
   - `CheckoutService.processCheckout` busca `addressRepository.findById(request.addressId())` sem verificar se o endereço pertence ao `user` autenticado.
3. **Webhook de pagamento sem autenticação/assinatura:** qualquer requisição anônima para `/api/v1/payments/webhook` pode alterar o status de um pedido para `PAID` ou `CANCELLED`.
4. **Admin com senha padrão em migration de produção:** `V3__Insert_Initial_Data.sql` insere `admin@marejoias.com` com hash fixo da senha de desenvolvimento.
5. **Fallback de segredos e LGPD:** `application.yml` define fallbacks locais para `JWT_SECRET`, `CLOUDINARY_URL` e `MP_ACCESS_TOKEN`. A coluna `users.cpf` na V1 comenta sobre criptografia AES-256, mas o CPF é persistido em texto plano.
6. **Proteção client-side frágil no `/admin`:** `src/routes/admin.tsx` apenas verifica se `localStorage.getItem('mare_token')` existe no cliente (sem validar role `ADMIN` ou expiração, e ignorado durante SSR).

### 5.2 Bugs Funcionais e Quebras de Contrato (Backend <-> Frontend)
1. **Divergência no enum de cancelamento (`CANCELLED` vs `CANCELED`):** `OrderStatus.java` define `CANCELLED`, enquanto `admin.vendas.tsx` envia `"CANCELED"`, causando falha de desserialização no `PATCH /api/v1/admin/orders/{orderId}/status`.
2. **Categoria quebrada na tabela administrativa:** `/api/v1/products/todos` retorna `ProductSummaryDTO` com `categoryName` plano, mas `ProductTable.tsx` lê `produto?.category?.name`, exibindo sempre `"Sem categoria"`.
3. **Fluxos e rotas ausentes no Frontend:**
   - Não há rotas de login, cadastro ou área "Minha Conta" (o botão `Minha conta` em `site-header.tsx` não possui ação, embora `checkout.tsx` e `admin.tsx` dependam de `mare_token` no `localStorage`).
   - Não há rota index `/admin` (`admin.index.tsx`) nem rotas `/checkout/sucesso`, `/checkout/pendente` e `/checkout/erro`.
   - Em `catalogo.tsx`, checkboxes de categoria, barra de preço e parâmetro `busca` do header não aplicam filtros (`const filtered = products;`).
4. **Baixa de estoque sem reserva/estorno e sem controle de concorrência:** o estoque é decrementado na criação do pedido `PENDING` (`CheckoutService`), sem lock de concorrência, e não é devolvido quando o pagamento falha/cancela (`PaymentService`). Além disso, `shippingFeeCents` está fixo em `0` e `shippingAddress` grava apenas `street` sem `zipCode`.
5. **Exposição direta de entidade JPA:** `ProductController.createProduct` retorna a entidade `Product` diretamente (que possui `Category` com `FetchType.LAZY`).

### 5.3 Dívidas Técnicas de Engenharia e Repositório
1. **Gerenciadores de pacote duplicados no frontend:** `frontend/` possui simultaneamente `bun.lock` (+ `bunfig.toml`) e `package-lock.json`, enquanto o `README.md` instrui `npm i`. Isso gera risco de versões divergentes entre ambiente local/CI e Lovable.
2. **Git aninhado e arquivos residuais:** `backend/.git` existe dentro do monorepo raiz, gerando falso status de modificações em `backend/`. Também há a pasta residual `mare/target` na raiz e `.idea/workspace.xml` versionado.
3. **Duplicações e código morto:**
   - `spring-security-test` declarado duas vezes no `pom.xml`.
   - Classe vazia `br.com.marejoias.checkout.domain.entity.ProductSize`.
   - Duas entidades JPA (`User` e `Customer`) mapeando a mesma tabela `users`, com `Customer.cpf` marcado como `nullable = false` apesar da tabela permitir `NULL` na V1.
   - Tipos legados de mock em `frontend/src/types/index.ts` coexistindo com os tipos reais em `frontend/src/types/product.ts`.
   - URL `http://localhost:8080/api/v1` hardcoded em pelo menos 7 arquivos do frontend, sem variável de ambiente (`VITE_API_URL`) nem client HTTP centralizado.
   - `System.out.println` no tratamento de erro do Mercado Pago e `RateLimitService` apenas em memória local com `synchronized` global e uso de `request.getRemoteAddr()` (sem suporte a proxy reverso).

---

## 6. Sugestões de Próximos Passos Priorizados

1. **Prioridade P0 — Correções críticas de segurança e contrato:**
   - Forçar `Role.CUSTOMER` no `AuthController.register` (removendo `role` do `RegisterDTO`) e corrigir validações de posse (IDOR) em `CustomerController.updateCustomer` e `CheckoutService.processCheckout`.
   - Corrigir `CANCELED` -> `CANCELLED` em `admin.vendas.tsx` e `produto?.category?.name` -> `produto.categoryName` em `ProductTable.tsx`.
   - Proteger o endpoint de webhook do Mercado Pago (validação de assinatura `x-signature` + consulta do status real na API do Mercado Pago) e alinhar `back-urls` com rotas reais do frontend.
   - Remover/isolar o seed de admin com senha fixa em `V3__Insert_Initial_Data.sql` para perfil exclusivo de desenvolvimento.
2. **Prioridade P1 — Completar o fluxo E2E e confiabilidade dos testes:**
   - Implementar telas de Login/Cadastro e Minha Conta no frontend (além de dashboard `/admin` index e rotas de retorno do checkout), centralizando chamadas HTTP com `VITE_API_URL` e tratamento de `401`.
   - Conectar os filtros/busca de `catalogo.tsx` aos query params de `GET /api/v1/products`.
   - Implementar estorno de estoque em cancelamento/falha de pagamento e lock/validação transacional de estoque.
   - Configurar o `pom.xml` para executar `CucumberTestRunner` (e mockar `MercadoPagoPaymentService` nos testes BDD), além de adicionar testes de `SecurityConfig` real e testes iniciais no frontend.
3. **Prioridade P2 — Higiene de repositório e infraestrutura:**
   - Padronizar um único gerenciador de pacotes no frontend (alinhando `bun` com Lovable ou removendo o lockfile redundante).
   - Remover o `.git` obsoleto de `backend/` (após conferência de histórico), limpar `mare/target` e retirar `.idea/workspace.xml` do rastreamento.
   - Limpar código morto (`checkout/.../ProductSize.java`, `types/index.ts`, dependência duplicada no `pom.xml`) e unificar a modelagem `User`/`Customer`.

---

## Síntese Final

### Fatos confirmados
- Backend em Java 21 / Spring Boot 3.3.4 com PostgreSQL + Flyway (V1–V3), JWT stateless, Cloudinary e Mercado Pago Checkout Pro.
- Frontend em React 19 / TanStack Start / Vite 8 / Tailwind v4 conectado ao Lovable (`AGENTS.md`, `@lovable.dev/vite-tanstack-config`).
- Existem 16 suites `*Test.java` (55 testes nos relatórios de `target/surefire-reports` de 12/11/2026) com filtros de segurança desabilitados (`addFilters = false`), 11 features Cucumber não integradas ao `mvn test` padrão (sem `target/cucumber-reports.html`), e nenhum teste no frontend.
- Falhas confirmadas no código: auto-registro como `ADMIN` em `AuthController.register`, IDOR em `CustomerController.updateCustomer` e `CheckoutService`, webhook sem validação de assinatura/origem, `CANCELED` vs `CANCELLED` em `admin.vendas.tsx`, `category.name` vs `categoryName` em `ProductTable.tsx`, ausência de telas de login/retorno de checkout e filtros inoperantes em `catalogo.tsx`, além de `bun.lock` + `package-lock.json` coexistindo no frontend e `.git` aninhado em `backend/`.

### Hipóteses
- O `backend/.git` parece ser o repositório original do backend antes da unificação em monorepo na raiz, permanecendo esquecido no diretório.
- A pasta `mare/target` na raiz provavelmente resultou de uma execução acidental de build Maven fora de `backend/mare`.
- As `back-urls` em `https://localhost:3000/checkout/...` sugerem que o fluxo de retorno pós-Mercado Pago ainda estava em fase inicial de desenho quando o redirect foi conectado.

### Dúvidas
- Qual gerenciador de pacotes deve ser o oficial no pipeline de deploy e no time: **Bun** (padrão Lovable, conforme `bun.lock`/`bunfig.toml`) ou **npm** (conforme `README.md` e `package-lock.json`)?
- O backend já possui ambiente de homologação/produção provisionado ou ainda roda apenas localmente via Docker Compose?
- O frete grátis fixo (`shippingFeeCents = 0`) é regra de negócio temporária ou já existe integração de cálculo de frete prevista?
- O webhook do Mercado Pago será migrado para o padrão oficial da API v2 (`data.id` + `x-signature`) ou há algum proxy intermediário?

### Riscos
- **Crítico:** Qualquer usuário externo pode criar uma conta `ADMIN` via `/api/v1/auth/register` e assumir controle do catálogo e pedidos.
- **Crítico:** Webhook `/api/v1/payments/webhook` aberto permite fraude de confirmação de pagamento sem passar pelo Mercado Pago.
- **Alto:** Divergências de contrato (`CANCELED`, `back-urls`, ausência de tela de login) impedem o fluxo completo de compra e gestão sem intervenção manual no `localStorage`/API.
- **Alto:** Ausência de execução automática dos testes BDD e de testes de integração de segurança dá falsa sensação de cobertura no `mvn test`.
- **Médio:** Lockfiles duplicados (`bun.lock` e `package-lock.json`) e `.git` aninhado em `backend/` aumentam o risco de inconsistências em builds e commits (além do cuidado exigido pelo `AGENTS.md` para não reescrever histórico no Lovable).

### Recomendações
1. **Tratar imediatamente os achados de segurança P0** (`register` fixado em `CUSTOMER`, validação de posse nos endpoints de cliente/checkout, autenticação/assinatura no webhook e remoção de credencial admin fixa em migration produtiva).
2. **Fechar os contratos Backend <-> Frontend** corrigindo `CANCELLED`, `categoryName`, rotas de retorno do checkout e implementando autenticação real na UI (login/registro/minha conta).
3. **Reorganizar a pirâmide de testes** configurando a execução da suíte Cucumber no Maven (com mock do Mercado Pago e banco isolado), testando o `SecurityConfig` real e criando testes smoke/E2E no frontend.
4. **Limpar a governança do repositório** padronizando um único package manager no frontend, removendo o `.git` aninhado de `backend/` e eliminando arquivos residuais e duplicados.
