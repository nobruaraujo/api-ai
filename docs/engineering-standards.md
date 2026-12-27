# Padrões de engenharia

Valem para código novo ou alterado. Código antigo fora do padrão não precisa ser corrigido junto com outra task.
**[Obrigatório]** bloqueia o PR; o restante é a preferência do projeto.

## Isolamento entre negócios (multi-tenant)

- **[Obrigatório]** O `businessId` vem sempre do servidor: de `AuthPrincipal` nas rotas HTTP e de `DefaultBusinessResolver` nas ferramentas da IA. Nunca do corpo, da URL, de query string ou de parâmetro de ferramenta.
- **[Obrigatório]** Toda consulta a dados de um negócio filtra por ele (`findByIdAndBusinessId`, e não `findById`). Entidade nova desse tipo tem `business_id` não nulo.
- **[Obrigatório]** Recurso de outro negócio responde 404, como se não existisse.
- **[Obrigatório]** Rota nova que acessa dados de um negócio tem teste de isolamento, no modelo de `TenantIsolationTest`.

## Segurança

- **[Obrigatório]** Rotas são negadas por padrão. Uma rota pública nova em `SecurityConfig` precisa estar prevista na task.
- **[Obrigatório]** O webhook do Twilio só é processado com assinatura válida (`TwilioSignatureFilter`).
- **[Obrigatório]** Secrets vêm de variáveis de ambiente. Variável nova entra também em `.env.example`, sem valor real, e em `docker-compose.prod.yaml` se for usada em produção.
- **[Obrigatório]** Logs e respostas de erro não contêm senha, token, telefone, conteúdo de mensagens nem detalhes internos de exceção.
- **[Obrigatório]** O que o modelo de IA envia a uma ferramenta é entrada não confiável: as regras são validadas nos services.

## Estrutura

- Controller trata HTTP e delega. Regra de negócio fica no service ou no domínio. Repository só consulta.
- Controllers não recebem entidades JPA. Use `record` para requests e responses, e MapStruct para conversões.
- Injeção por construtor, com campos `final`. Caminhos de rota ficam em `URLMapping`.
- Integração externa fica atrás de uma interface, como `MessageSender`.
- Sem abstração ou configuração para necessidades futuras.

## API e erros

- **[Obrigatório]** Corpo de requisição usa `@Valid`, com anotações de `jakarta.validation` (`javax` é ignorado pelo Spring Boot 3).
- **[Obrigatório]** Erros usam o formato `ApiErrorResponse`. Erro de negócio estende `DomainException` com o status correto: 400 entrada inválida, 404 não encontrado, 409 conflito.
- Mensagens ao cliente em português.
- **[Obrigatório]** Mudou um endpoint: atualize as anotações OpenAPI e `docs/api/openapi.yaml` (passos em `docs/api/README.md`).
- Mudança que quebra clientes da API precisa estar prevista na task e destacada no PR.

## Banco de dados

- **[Obrigatório]** Regra de unicidade tem constraint no banco, não só verificação no código. Conflito por concorrência responde 409, não 500.
- **[Obrigatório]** Enquanto o projeto usar `ddl-auto=update`, o deploy altera o banco e o rollback não desfaz. Prefira mudanças aditivas e compatíveis com a versão anterior.
- **[Obrigatório]** O que o Hibernate não faz sozinho (preencher dados existentes, tornar coluna não nula, remover ou renomear) vai em script SQL idempotente em `docs/db/AAAA-MM-DD-descricao.sql`, com a ordem de execução no PR.
- Operação que grava mais de uma coisa é transacional. Não faça chamada externa dentro da transação.
- Evite N+1 em listagens (`@EntityGraph` ou fetch join).

## Testes

- **[Obrigatório]** Comportamento novo ou corrigido tem teste, incluindo erro e permissão.
- **[Obrigatório]** Testes não acessam serviços externos nem usam credenciais reais.
- Testes de API estendem `AbstractIntegrationTest`, criam dados com `TestDataFactory` e têm nome que descreve o comportamento (`barberOfAnotherBusinessReturns404`).
- Os testes usam H2. Se a mudança depende de algo específico do PostgreSQL, diga no PR como foi verificada.

## Git e PR

- Branch `tipo/descricao-curta`; commits em inglês no formato Conventional Commits; título do PR no mesmo formato, com título e descrição em português.
- Um PR por task, sem refatoração alheia a ela.
- **[Obrigatório]** Os checks `Tests` e `Docker build` passam antes do merge.
- Código, nomes e comentários em inglês. Comentário explica o porquê, não o quê.
- Dependência nova é justificada no PR.
