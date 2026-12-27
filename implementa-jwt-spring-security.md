# Passo a passo para o Claude implementar a autenticação do backend api-ai

Preparado em 24/12/2026 para o Bruno colar no Claude (Claude Code ou similar) dentro do repositório `api-ai`.

## Como usar

1. Abra o Claude na raiz do repositório `api-ai`, com a branch `main` atualizada.
2. Cole o prompt abaixo inteiro.
3. Revise o plano que ele apresentar antes de autorizar a implementação, se ele pedir confirmação.
4. Ao final, confira o resumo, os testes e a lista de variáveis de ambiente novas antes de mergear/deployar.

---

## Prompt para colar no Claude

```text
Você vai implementar a autenticação do backend do projeto api-ai (Spring Boot 3.5.4, Java 24, JPA + Postgres, Lombok, MapStruct, Spring AI, Twilio).

Contexto do produto:
- Hoje é uma barbearia só (MVP), mas o objetivo futuro é um SaaS multi-tenant de atendimento ao cliente para vários negócios.
- O frontend (Barba & Hora, no Netlify) será integrado depois. Nesta tarefa, SOMENTE backend. Não crie nem altere frontend.
- A api-ai roda numa VPS atrás de Nginx/Cloudflare em https://novak.dev.br. Não altere Nginx, Cloudflare nem faça deploy. Só código do repositório.
- Endpoints atuais: POST/GET /api/barbers, POST/GET /api/bookings, GET/POST /api/schedules/barbers/{barberId}, POST/GET /api/barbershop-services, POST /api/chat/send, POST /whatsapp/callback, GET /actuator/health.
- Os services de barber/booking/schedule/service-type são usados tanto pelos controllers quanto pelas tools da IA (BarberTools). Não quebre esse uso interno.
- Hoje não há Spring Security, não há validação da assinatura da Twilio e Barber.name é único globalmente.

Regras gerais:
- Trabalhe numa branch nova chamada feature/backend-auth. Não commite direto na main.
- Antes de codificar, leia o código existente e siga o estilo do projeto (pacotes, Lombok, records para DTO, tratamento de exceções existente).
- Não invente segredos nem commite valores reais. Toda configuração sensível vem de variável de ambiente, documentada no .env.example sem valor real.
- Não adicione cadastro público, reset de senha por e-mail, login social, MFA ou IdP externo. Fora de escopo.
- Faça commits pequenos e lógicos por fase. Ao final, rode os testes e me entregue um resumo com: arquivos criados/alterados, variáveis de ambiente novas, como criar o primeiro usuário, como testar manualmente com curl e qualquer decisão ou limitação que você tenha assumido.
- Se algo no código atual contradisser este prompt, pare e me mostre a contradição antes de improvisar.

Fase 0 — Preparação
- Confirme a estrutura atual: controllers, services, repositories, entidades, application.properties, pom.xml, docker-compose.prod.yaml e .env.example.
- Rode os testes existentes para registrar o estado inicial.

Fase 1 — Dependências e configuração
- Adicione ao pom.xml: spring-boot-starter-security, spring-boot-starter-oauth2-resource-server e spring-security-test (test).
- Adicione propriedades com valores vindos de env:
  auth.jwt.secret=${AUTH_JWT_SECRET}
  auth.jwt.issuer=${AUTH_JWT_ISSUER:api-ai}
  auth.access-token-ttl=${AUTH_ACCESS_TOKEN_TTL:15m}
  auth.refresh-token-ttl=${AUTH_REFRESH_TOKEN_TTL:30d}
  auth.cors.allowed-origins=${AUTH_CORS_ALLOWED_ORIGINS:https://barbahora.netlify.app}
  auth.refresh-cookie.secure=${AUTH_REFRESH_COOKIE_SECURE:true}
  auth.refresh-cookie.same-site=${AUTH_REFRESH_COOKIE_SAME_SITE:None}
  twilio.webhook.url=${TWILIO_WEBHOOK_URL:https://novak.dev.br/whatsapp/callback}
- Atualize .env.example e docker-compose.prod.yaml com os nomes das variáveis novas, sem valores reais.
- A aplicação deve falhar na subida com mensagem clara se AUTH_JWT_SECRET estiver ausente ou tiver menos de 32 bytes.

Fase 2 — Modelo de identidade e tenant
Crie as entidades e repositories:
- Business: id, name, segment, timezone, status, createdAt, updatedAt.
- UserAccount: id, email único normalizado em minúsculas, passwordHash, name, enabled, createdAt, updatedAt.
- Membership: id, businessId, userId, role (OWNER, ADMIN, STAFF), único em (business_id, user_id).
- RefreshToken: id, userId, businessId, tokenHash único, familyId, expiresAt, revokedAt, replacedById, createdAt.
Bootstrap do primeiro negócio/usuário:
- Se as envs AUTH_BOOTSTRAP_BUSINESS_NAME, AUTH_BOOTSTRAP_ADMIN_EMAIL e AUTH_BOOTSTRAP_ADMIN_PASSWORD estiverem preenchidas e ainda não existir usuário com esse e-mail, crie Business + UserAccount (senha com BCrypt) + Membership OWNER.
- Se o usuário já existir, não altere a senha.
- Nunca logue a senha nem o hash.

Fase 3 — business_id nas tabelas atuais
- Adicione businessId em Barber, ServiceType, Schedule e Booking.
- Barber: a unicidade de name deixa de ser global e passa a ser (business_id, name).
- Como o projeto usa spring.jpa.hibernate.ddl-auto=update e isso não remove constraint antiga nem faz backfill, entregue um script SQL versionado em docs/db/ (ex.: 2026-12-24-auth-tenant-migration.sql) que: cria as tabelas novas se necessário, adiciona business_id, faz backfill para o negócio seed, troca a constraint de barbers e só então aplica NOT NULL. O script deve ser idempotente ou deixar claro a ordem e os pré-requisitos.
- Não introduza Flyway nesta tarefa, a menos que consiga testar a baseline num banco já existente; se introduzir, justifique e teste.
- Repositories: troque consultas genéricas por consultas escopadas por negócio (findByIdAndBusinessId, existsByBusinessIdAndName, findAllByBusinessId, findByBusinessIdAndBarberIdAndDate etc.). Nenhum fluxo de negócio pode usar findById/findAll sem businessId.
- Services: métodos públicos recebem businessId explicitamente (ex.: createBarber(businessId, request), getBarberById(businessId, id), createBooking(businessId, request)).
- Controllers: extraem businessId e role do JWT autenticado e repassam ao service. O cliente nunca envia businessId confiável no corpo/query.
- BarberTools (IA): resolva o negócio padrão a partir do bootstrap/configuração (ex.: primeiro Business ou AUTH_BOOTSTRAP_BUSINESS_NAME), com um comentário TODO indicando que no SaaS o tenant virá do canal de WhatsApp resolvido pelo número To da Twilio. A IA nunca escolhe o tenant.
- Recurso de outro negócio retorna 404, não 403, para não vazar existência.

Fase 4 — Autenticação
Endpoints:
- POST /api/auth/login (público): body {email, password}. Sucesso: 200 com {accessToken, tokenType: "Bearer", expiresIn, user: {id, name, email}, business: {id, name, role}} e cookie de refresh. Falha: 401 genérico idêntico para e-mail inexistente e senha errada; compare com um hash BCrypt dummy quando o usuário não existir.
- POST /api/auth/refresh (público com cookie): valida o refresh, rotaciona (revoga o antigo, emite novo na mesma família) e devolve novo access token + novo cookie. Se um refresh já rotacionado/revogado for reusado, revogue a família inteira e retorne 401.
- POST /api/auth/logout: revoga o refresh apresentado e limpa o cookie.
- GET /api/auth/me (autenticado): devolve usuário, negócio e role do token.
Tokens:
- Access token JWT HS256 emitido e validado com o suporte do Spring Security OAuth2 Resource Server (Nimbus), claims: iss, sub=userId, business_id, role, iat, exp, jti. TTL padrão 15 minutos.
- Refresh token opaco aleatório; no banco guarde só o SHA-256 dele. Cookie: HttpOnly, Secure configurável, SameSite configurável, Path=/api/auth, Max-Age igual ao TTL do refresh.
- Como refresh/logout dependem de cookie cross-site, valide o header Origin contra as origens permitidas nesses endpoints (ou exija um header customizado) para mitigar CSRF.
- Se o usuário tiver mais de uma Membership, nesta fase use a primeira/OWNER e deixe TODO para seleção de negócio. Não implemente troca de negócio agora.

Fase 5 — SecurityConfig
Deny-by-default, stateless, sem form login, sem HTTP Basic:
- Públicos: POST /api/auth/login, POST /api/auth/refresh, POST /api/auth/logout, POST /whatsapp/callback, GET /actuator/health.
- /api/chat/**: negado para todos, inclusive autenticado.
- /actuator/** (exceto health): negado ou restrito a OWNER/ADMIN. Escolha a opção mais fechada que não quebre o healthcheck do Docker.
- Restante de /api/**: autenticado.
- Qualquer outra rota: negada.
- CORS apenas para auth.cors.allowed-origins, com allowCredentials=true só nessas origens, métodos GET/POST/PUT/PATCH/DELETE/OPTIONS e headers Authorization, Content-Type e o header customizado se você usar um.
- PasswordEncoder BCrypt.
- Erros 401/403 em JSON consistente com o padrão do projeto, sem redirect.

Fase 6 — Assinatura da Twilio no webhook
- Crie um validador usando com.twilio.security.RequestValidator com o Auth Token já configurado, conferindo: header X-Twilio-Signature, URL pública exata de twilio.webhook.url, AccountSid igual ao configurado e To igual ao número de WhatsApp configurado.
- Assinatura inválida ou ausente: 403, sem processar a mensagem e sem logar o corpo/telefone do remetente. Logue no máximo o MessageSid.
- Assinatura válida: fluxo atual inalterado.

Fase 7 — Testes
Escreva e rode testes cobrindo no mínimo:
- Login válido devolve access token e cookie; senha errada e e-mail inexistente devolvem o mesmo 401.
- GET /api/barbers/{id} sem token retorna 401; com token do negócio dono retorna 200.
- Token do negócio A acessando barbeiro/agendamento do negócio B retorna 404.
- Nome de barbeiro repetido no mesmo negócio conflita; mesmo nome em negócios diferentes é permitido.
- Refresh rotaciona; reusar refresh antigo revoga a família inteira.
- Logout revoga o refresh.
- Webhook sem assinatura retorna 403; com assinatura válida processa (mock do processamento).
- /api/chat/send com token válido é negado.
- CORS não libera origem fora da lista.
Use mocks/fakes onde o banco real não for necessário e não dependa de OpenAI/Twilio reais nos testes.

Critérios de aceite:
- ./mvnw test passa.
- Nenhum segredo real no diff.
- Nenhum endpoint de negócio acessível sem token.
- Nenhuma consulta de negócio sem escopo de businessId.
- Resumo final com variáveis novas, passo a passo para criar o primeiro usuário, comandos curl de teste manual (login, me, barbers com e sem token, refresh, logout, webhook forjado) e o que ficou como TODO.
```

---

## Checklist do Bruno ao receber o resultado

- [ ] Branch `feature/backend-auth`, sem commit direto na `main`.
- [ ] `./mvnw test` verde, incluindo os testes cross-tenant e de refresh.
- [ ] Diff sem segredo real e sem alteração de frontend/Nginx.
- [ ] Variáveis novas no `.env` da VPS: `AUTH_JWT_SECRET` forte, bootstrap do primeiro usuário, origens CORS.
- [ ] Script SQL de migração revisado antes de rodar em produção; backup do Postgres antes.
- [ ] Deploy ainda com `/api/**` fechado no Nginx; validar login via túnel SSH.
- [ ] Remover `AUTH_BOOTSTRAP_ADMIN_PASSWORD` do `.env` depois do primeiro login.
- [ ] Só então abrir `/api/` no Nginx, com rate limit no login e `/api/chat/send` em 404.
- [ ] Validar de fora: sem token 401, com token 200, chat 404, webhook forjado 403, health 200.
