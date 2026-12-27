# Arquitetura de Produção — SaaS Chatbot Java

## 1. Objetivo

Este documento descreve uma arquitetura de produção enxuta, segura e escalável para o SaaS de chatbot em Java/Spring Boot, com foco em:

- baixo custo inicial;
- deploy automatizado;
- Docker;
- PostgreSQL;
- Redis opcional;
- HTTPS;
- Cloudflare;
- integração com WhatsApp/Twilio;
- processamento assíncrono;
- backups;
- observabilidade;
- segurança;
- caminho de migração para AWS quando o produto crescer.

A recomendação inicial é **uma VPS Linux com Docker Compose**. Docker documenta o uso de Compose em servidor único como uma estratégia válida para produção, inclusive com políticas de restart e arquivos Compose específicos para produção.

---

# 2. Arquitetura recomendada

```text
                         INTERNET
                            |
                            v
                    +---------------+
                    |   Cloudflare  |
                    | DNS / WAF /   |
                    | DDoS / TLS    |
                    +-------+-------+
                            |
                            v
                  +-------------------+
                  |       VPS         |
                  |     Ubuntu LTS    |
                  |                   |
                  | +---------------+ |
                  | | Nginx/Caddy   | |
                  | +-------+-------+ |
                  |         |         |
                  |         v         |
                  | +---------------+ |
                  | | Spring Boot   | |
                  | | Chatbot API   | |
                  | +---+-------+---+ |
                  |     |       |     |
                  |     v       v     |
                  | PostgreSQL Redis  |
                  |                   |
                  +-------------------+
                       |
             +---------+---------+
             |                   |
             v                   v
          Twilio              LLM/API
        WhatsApp             OpenAI etc.
```

Para o primeiro estágio do SaaS, isso é suficiente.

---

# 3. Dimensionamento inicial da VPS

## Recomendação

Comece com:

- 2 vCPU;
- 4 GB RAM;
- 50–80 GB NVMe/SSD;
- Ubuntu LTS;
- IPv4 público;
- snapshots/backups;
- firewall;
- Docker Engine + Docker Compose.

### Por que 4 GB?

Java/Spring Boot pode consumir uma quantidade relevante de memória, principalmente quando há:

- JVM;
- PostgreSQL;
- Redis;
- Nginx;
- Docker;
- logs;
- processos auxiliares.

2 GB pode funcionar para um MVP extremamente pequeno, mas 4 GB oferece uma margem muito melhor.

## Quando aumentar

Considere 4 vCPU / 8 GB quando houver:

- muitos clientes simultâneos;
- múltiplos workers;
- processamento frequente de áudio;
- muitas chamadas de LLM;
- crescimento do PostgreSQL;
- utilização sustentada de CPU/RAM acima de aproximadamente 70%.

---

# 4. Provedores de VPS

A escolha do provedor não precisa ser definitiva.

Critérios importantes:

1. preço;
2. localização do datacenter;
3. qualidade da rede;
4. snapshots;
5. backups;
6. facilidade de upgrade;
7. IPv4;
8. SLA;
9. firewall;
10. console de recuperação.

Exemplos de provedores que podem ser considerados:

- Hetzner;
- DigitalOcean;
- Vultr;
- Linode/Akamai;
- Contabo;
- AWS Lightsail.

Para o início, compare principalmente **preço + RAM + CPU + armazenamento + backup**.

Não é necessário começar com Kubernetes, ECS, EKS ou múltiplas máquinas.

---

# 5. Sistema operacional

Use uma distribuição Linux LTS.

Exemplo:

```text
Ubuntu Server LTS
```

Evite instalar Java, PostgreSQL e Redis diretamente no host.

A ideia é:

```text
Host
 |
 +-- Docker
      |
      +-- chatbot
      +-- postgres
      +-- redis
      +-- reverse-proxy
```

Isso deixa o ambiente reproduzível.

---

# 6. Estrutura do projeto

Sugestão:

```text
chatbot/
├── src/
├── pom.xml
├── Dockerfile
├── compose.yaml
├── compose.production.yaml
├── .dockerignore
├── .gitignore
│
├── infra/
│   ├── nginx/
│   │   └── nginx.conf
│   ├── backup/
│   │   └── backup.sh
│   └── scripts/
│       ├── deploy.sh
│       └── healthcheck.sh
│
└── .github/
    └── workflows/
        └── deploy.yml
```

Separar o Compose de desenvolvimento do de produção é uma boa prática. O Docker recomenda inclusive utilizar arquivos Compose adicionais para alterações específicas de produção.

---

# 7. Dockerfile do Spring Boot

Exemplo:

```dockerfile
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY target/*.jar app.jar

RUN useradd --system --create-home appuser
USER appuser

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
```

Para produção, prefira uma imagem JRE em vez de uma imagem contendo o JDK completo.

Também é interessante configurar limites de memória da JVM.

Exemplo:

```text
JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70
```

Isso evita que a JVM tente consumir memória demais em relação ao container.

---

# 8. Docker Compose

Exemplo conceitual:

```yaml
services:

  app:
    image: ghcr.io/seu-usuario/chatbot:latest
    restart: unless-stopped

    environment:
      SPRING_PROFILES_ACTIVE: prod

      SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/chatbot
      SPRING_DATASOURCE_USERNAME: ${POSTGRES_USER}
      SPRING_DATASOURCE_PASSWORD: ${POSTGRES_PASSWORD}

      SPRING_DATA_REDIS_HOST: redis
      SPRING_DATA_REDIS_PORT: 6379

      OPENAI_API_KEY: ${OPENAI_API_KEY}
      TWILIO_ACCOUNT_SID: ${TWILIO_ACCOUNT_SID}
      TWILIO_AUTH_TOKEN: ${TWILIO_AUTH_TOKEN}

    depends_on:
      postgres:
        condition: service_healthy
      redis:
        condition: service_healthy

    expose:
      - "8080"

  postgres:
    image: postgres:18

    restart: unless-stopped

    environment:
      POSTGRES_DB: chatbot
      POSTGRES_USER: ${POSTGRES_USER}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD}

    volumes:
      - postgres_data:/var/lib/postgresql/data

    healthcheck:
      test:
        [
          "CMD-SHELL",
          "pg_isready -U $${POSTGRES_USER} -d chatbot"
        ]
      interval: 10s
      timeout: 5s
      retries: 5

  redis:
    image: redis:8-alpine

    restart: unless-stopped

    volumes:
      - redis_data:/data

    healthcheck:
      test: ["CMD", "redis-cli", "ping"]
      interval: 10s
      timeout: 5s
      retries: 5

  nginx:
    image: nginx:alpine

    restart: unless-stopped

    ports:
      - "80:80"
      - "443:443"

    volumes:
      - ./infra/nginx/nginx.conf:/etc/nginx/nginx.conf:ro

    depends_on:
      - app

volumes:
  postgres_data:
  redis_data:
```

O ponto importante é que PostgreSQL e Redis não devem depender apenas de `depends_on` simples. O Compose pode aguardar `service_healthy` quando há healthcheck configurado.

---

# 9. Variáveis de ambiente

Nunca coloque secrets diretamente no Git.

Crie no servidor:

```text
/opt/chatbot/.env
```

Exemplo:

```env
POSTGRES_USER=chatbot
POSTGRES_PASSWORD=UMA_SENHA_FORTE

OPENAI_API_KEY=...

TWILIO_ACCOUNT_SID=...
TWILIO_AUTH_TOKEN=...

JWT_SECRET=...

SPRING_PROFILES_ACTIVE=prod
```

Permissões:

```bash
chmod 600 /opt/chatbot/.env
```

E:

```text
.env
```

deve estar no `.gitignore`.

---

# 10. Banco PostgreSQL

No começo, PostgreSQL dentro da mesma VPS é aceitável.

Estrutura:

```text
PostgreSQL
   |
   +-- tenants
   +-- users
   +-- customers
   +-- conversations
   +-- messages
   +-- chatbot_configs
   +-- subscriptions
   +-- usage
```

Como é SaaS, pense desde cedo em **multi-tenancy**.

Uma abordagem simples:

```text
tenant_id
```

nas entidades relacionadas ao cliente.

Exemplo:

```text
messages
---------
id
tenant_id
conversation_id
direction
content
created_at
```

Isso evita ter que redesenhar toda a arquitetura posteriormente.

---

# 11. PostgreSQL não deve ficar exposto

Não faça:

```yaml
ports:
  - "5432:5432"
```

A menos que exista uma necessidade específica.

O PostgreSQL deve ser acessível apenas pela rede Docker.

```text
Internet
   X
   |
PostgreSQL:5432

App
 |
 +----> PostgreSQL
```

Isso reduz muito a superfície de ataque.

---

# 12. Redis

Redis é útil para:

- cache;
- rate limiting;
- sessões;
- locks;
- estado temporário;
- filas simples;
- controle de idempotência.

Porém, **não coloque dados críticos somente no Redis**.

O PostgreSQL deve ser a fonte de verdade.

Se Redis for perdido:

```text
Aplicação continua funcionando
```

de preferência.

---

# 13. Processamento do WhatsApp

Esse é um ponto especialmente importante para o seu SaaS.

O webhook deve ser rápido.

Fluxo recomendado:

```text
Twilio
   |
   v
POST /webhook/whatsapp
   |
   +-- valida webhook
   |
   +-- registra mensagem
   |
   +-- cria job
   |
   +-- retorna HTTP 200
            |
            v
        Worker
            |
            +-- transcrição
            +-- LLM
            +-- regras do bot
            +-- banco
            +-- resposta
            |
            v
          Twilio
```

Não faça:

```text
Twilio
 |
 v
Webhook
 |
 +-- transcrição de áudio
 +-- OpenAI
 +-- banco
 +-- processamento
 +-- resposta
 |
 v
HTTP 200
```

Isso aumenta o risco de timeout e duplicação.

---

# 14. Idempotência

Webhooks podem ser reenviados.

Portanto, salve um identificador único da mensagem/evento.

Exemplo:

```text
twilio_message_sid
```

Crie uma constraint:

```sql
UNIQUE (twilio_message_sid)
```

Fluxo:

```text
recebe evento
    |
    v
já processado?
  /       \
sim       não
 |         |
200      processa
```

Isso evita respostas duplicadas.

---

# 15. Filas

Para o início, existem duas opções.

## Opção A — Redis

Mais simples.

```text
Webhook
   |
   v
Redis Queue
   |
   v
Worker
```

## Opção B — Kafka

Mais robusto, mas provavelmente exagerado inicialmente.

Como você já conhece Kafka, pode ser tentador utilizá-lo.

Eu **não começaria com Kafka apenas porque você sabe usar**.

Começaria com Redis ou uma fila gerenciada.

Quando houver necessidade real:

```text
Redis
   ↓
Kafka
```

---

# 16. API REST

Estrutura sugerida:

```text
/api/v1/auth
/api/v1/tenants
/api/v1/users
/api/v1/customers
/api/v1/conversations
/api/v1/messages
/api/v1/chatbots
/api/v1/subscriptions

/webhooks/twilio/whatsapp
```

Webhooks devem ficar separados conceitualmente das APIs públicas.

---

# 17. Spring Boot Actuator

Adicione:

```text
spring-boot-starter-actuator
```

Exponha somente endpoints necessários.

Exemplo:

```text
/actuator/health
```

O healthcheck do container pode verificar:

```text
GET /actuator/health
```

Não exponha:

```text
/actuator/env
/actuator/beans
/actuator/configprops
```

publicamente.

---

# 18. Nginx

O Nginx fica na frente do Spring Boot.

```text
Internet
   |
   v
Nginx :443
   |
   v
Spring Boot :8080
```

O Spring Boot não precisa ficar exposto diretamente na Internet.

Exemplo:

```nginx
server {
    listen 443 ssl;
    server_name api.seudominio.com;

    location / {
        proxy_pass http://app:8080;

        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

---

# 19. Cloudflare

Configure:

```text
api.seudominio.com
```

apontando para o IP da VPS.

Para HTTP/HTTPS, o proxy da Cloudflare pode fornecer uma camada adicional de proteção, incluindo WAF e proteção DDoS.

Uma arquitetura interessante:

```text
Cliente
   |
   v
Cloudflare
   |
   v
Nginx
   |
   v
Spring Boot
```

SSH não deve passar pela Cloudflare Proxy normal.

SSH continua:

```text
ssh IP_DA_VPS
```

ou por um mecanismo específico de acesso seguro.

---

# 20. Atenção ao webhook do Twilio

Existe uma consideração importante:

Se o provedor externo validar o IP de origem do webhook, o proxy Cloudflare pode fazer o servidor enxergar os IPs da Cloudflare em vez do IP original.

Portanto:

```text
Twilio
  |
  v
Cloudflare
  |
  v
VPS
```

é ótimo quando a validação é baseada em assinatura/header.

Se houver exigência de validação por IP, considere:

```text
Twilio
   |
   v
api.seudominio.com
DNS-only
   |
   v
VPS
```

ou outra estratégia de validação.

Para Twilio, priorize validação criptográfica da assinatura do webhook em vez de confiar simplesmente no IP.

---

# 21. HTTPS

Nunca rode produção apenas com:

```text
http://
```

Use:

```text
https://api.seudominio.com
```

Opções:

- Cloudflare SSL;
- Let's Encrypt;
- certificado gerenciado pelo Nginx/Caddy.

Uma configuração simples é:

```text
Cloudflare
    |
    | HTTPS
    v
Nginx
    |
    | HTTPS ou HTTP interno
    v
Spring Boot
```

Se quiser simplificar inicialmente, Cloudflare + certificado válido no origin é a abordagem mais segura.

---

# 22. Firewall

No host:

```text
22    SSH
80    HTTP
443   HTTPS
```

Não exponha:

```text
5432 PostgreSQL
6379 Redis
8080 Spring Boot
```

Firewall conceitual:

```text
ALLOW 22
ALLOW 80
ALLOW 443

DENY EVERYTHING ELSE
```

Se possível, restrinja SSH por IP ou use uma solução de acesso administrativo mais segura.

---

# 23. Usuário SSH

Não trabalhe como `root` diariamente.

Crie:

```text
deploy
```

ou:

```text
ubuntu
```

com acesso administrativo via `sudo`.

Use chave SSH:

```bash
ssh-keygen -t ed25519
```

Evite autenticação SSH por senha.

---

# 24. Deploy automático

Minha recomendação:

```text
Developer
    |
    | git push
    v
GitHub
    |
    v
GitHub Actions
    |
    +-- test
    +-- build
    +-- docker build
    +-- push image
    |
    v
GHCR
    |
    v
VPS
    |
    +-- docker compose pull
    +-- docker compose up -d
```

Você pode utilizar GitHub Container Registry para armazenar a imagem.

---

# 25. GitHub Actions

Fluxo conceitual:

```yaml
name: Deploy

on:
  push:
    branches:
      - main

jobs:

  test:
    runs-on: ubuntu-latest

    steps:
      - uses: actions/checkout@v4

      - name: Setup Java
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'

      - name: Test
        run: ./mvnw test

  build:
    needs: test
    runs-on: ubuntu-latest

    steps:
      - checkout

      - docker login

      - docker build

      - docker push

  deploy:
    needs: build
    runs-on: ubuntu-latest

    steps:
      - SSH into VPS

      - docker compose pull

      - docker compose up -d
```

Guarde a chave privada SSH nos secrets do GitHub.

Nunca coloque a chave no repositório.

---

# 26. Estratégia de deploy

Evite:

```bash
docker compose down
docker compose up
```

a cada deploy.

Prefira atualizar apenas o serviço necessário.

Exemplo:

```bash
docker compose pull app
docker compose up -d app
```

Isso reduz indisponibilidade.

O Docker documenta esse padrão de reconstrução/recriação de serviços específicos em produção.

---

# 27. Rollback

Você precisa conseguir voltar para a versão anterior.

Não use somente:

```text
latest
```

como referência da versão.

Prefira tags:

```text
chatbot:1.4.0
chatbot:1.4.1
chatbot:1.4.2
```

ou SHA:

```text
chatbot:git-a81f92d
```

Se a versão nova quebrar:

```bash
docker compose pull
```

e volte para a imagem anterior.

Idealmente mantenha pelo menos algumas versões anteriores disponíveis.

---

# 28. Banco e migrations

Como você usa Spring Boot, uma ótima opção é:

```text
Flyway
```

ou:

```text
Liquibase
```

Sugestão:

```text
src/main/resources/db/migration/
```

Exemplo:

```text
V1__create_tenant.sql
V2__create_users.sql
V3__create_conversations.sql
V4__create_messages.sql
```

Nunca faça alterações manuais no banco de produção sem controle de migration.

---

# 29. Backup PostgreSQL

Backup é obrigatório.

Uma estratégia mínima:

```text
PostgreSQL
    |
    v
pg_dump
    |
    v
backup comprimido
    |
    v
Storage externo
```

Não deixe o único backup na mesma VPS.

Se a VPS morrer:

```text
VPS perdida
+
backup perdido
=
SaaS perdido
```

O backup precisa estar fora do servidor.

---

# 30. Estratégia de backup

Recomendação inicial:

```text
Diário:
    PostgreSQL dump

Semanal:
    backup completo

Mensal:
    retenção de backup
```

Exemplo de retenção:

```text
7 backups diários
4 backups semanais
3 backups mensais
```

Mais importante que fazer backup:

**teste a restauração.**

Faça periodicamente:

```text
backup
  ↓
servidor temporário
  ↓
restore
  ↓
validar banco
```

---

# 31. Logs

No mínimo:

```text
docker logs chatbot
```

Mas para produção, recomendo estruturar logs.

Exemplo:

```text
timestamp
level
service
tenant_id
request_id
message
exception
```

Evite colocar:

```text
OPENAI_API_KEY
TWILIO_AUTH_TOKEN
JWT
senha
conteúdo sensível
```

nos logs.

---

# 32. Observabilidade

Inicialmente:

```text
Spring Actuator
+
Docker logs
+
Uptime monitoring
```

Depois:

```text
Prometheus
Grafana
Loki
```

ou uma solução SaaS de observabilidade.

Métricas interessantes:

```text
CPU
RAM
disk
HTTP latency
HTTP errors
webhook failures
LLM latency
LLM cost
messages/hour
messages/day
tokens/client
active tenants
```

---

# 33. Monitoramento

Tenha um monitor externo verificando:

```text
https://api.seudominio.com/actuator/health
```

Se retornar:

```text
200
```

está saudável.

Se falhar:

```text
alerta
```

Não dependa apenas de monitoramento dentro da própria VPS.

Se a VPS estiver completamente fora do ar, o monitor interno também estará.

---

# 34. Rate limiting

Seu SaaS precisa de proteção contra abuso.

Exemplo:

```text
IP
tenant
usuário
webhook
```

Limites diferentes.

Redis pode ajudar:

```text
tenant:123
requests/minute
```

Também considere limites específicos para LLM:

```text
tenant_id
tokens/dia
tokens/mês
```

Isso é especialmente importante porque chamadas para LLM representam custo variável.

---

# 35. Controle de custo de IA

Não permita que um cliente consiga gerar uma conta enorme.

Tenha:

```text
usage
------
tenant_id
date
tokens_input
tokens_output
requests
estimated_cost
```

E limites:

```text
FREE
    1.000 mensagens

BASIC
    10.000 mensagens

PRO
    50.000 mensagens
```

Os números são apenas exemplos.

---

# 36. Segurança do Spring Boot

Recomendo:

- Spring Security;
- JWT ou sessão segura;
- BCrypt/Argon2 para senha;
- CORS restritivo;
- CSRF conforme o tipo de aplicação;
- validação de input;
- rate limiting;
- logs sem secrets;
- headers de segurança;
- validação de assinatura dos webhooks;
- idempotência.

---

# 37. Segurança do banco

Use um usuário específico para a aplicação:

```text
chatbot_app
```

Não utilize:

```text
postgres
```

como usuário da aplicação.

Conceda apenas permissões necessárias.

---

# 38. Docker security

Evite executar:

```text
root
```

dentro do container da aplicação.

No Dockerfile:

```dockerfile
RUN useradd --system --create-home appuser
USER appuser
```

Também:

- não monte `/var/run/docker.sock` na aplicação;
- não monte o filesystem inteiro do host;
- mantenha imagens atualizadas;
- não use `privileged: true` sem necessidade.

---

# 39. PostgreSQL na mesma VPS: risco

No início:

```text
VPS
├── App
└── PostgreSQL
```

é aceitável.

Porém existe um problema:

```text
VPS morreu
   |
   +-- App morreu
   |
   +-- DB morreu
```

Por isso o backup externo é obrigatório.

---

# 40. Quando tirar o PostgreSQL da VPS

Eu migraria para PostgreSQL gerenciado quando:

- o SaaS começar a gerar receita relevante;
- houver muitos clientes;
- downtime ficar caro;
- o banco ficar grande;
- precisar de alta disponibilidade;
- quiser backups automáticos mais robustos;
- não quiser administrar PostgreSQL manualmente.

Arquitetura:

```text
VPS
 |
 +-- Spring Boot
 |
 +-- Redis

Managed PostgreSQL
```

---

# 41. Quando migrar para AWS

Não migre para AWS simplesmente porque "produção precisa ser AWS".

Migre quando houver uma razão.

Exemplo:

```text
VPS
 |
 | crescimento
 v
AWS
 |
 +-- ECS/Fargate
 +-- RDS PostgreSQL
 +-- ElastiCache Redis
 +-- ALB
 +-- CloudWatch
 +-- S3
```

Isso seria uma evolução natural.

---

# 42. Arquitetura futura

Estágio 1:

```text
VPS
├── Nginx
├── Spring Boot
├── PostgreSQL
└── Redis
```

Estágio 2:

```text
VPS
├── Nginx
├── Spring Boot
└── Redis

Managed PostgreSQL
```

Estágio 3:

```text
Load Balancer
      |
 +----+----+
 |         |
App 1     App 2
 |
 +---- Redis
 |
 +---- Managed PostgreSQL
```

Estágio 4:

```text
AWS
 |
 +-- ALB
 |
 +-- ECS
 |    +-- API
 |    +-- Worker
 |
 +-- RDS
 |
 +-- ElastiCache
 |
 +-- S3
 |
 +-- CloudWatch
```

---

# 43. Separação API / Worker

Quando o processamento crescer:

```text
API
 |
 +-- recebe webhook
 |
 +-- salva evento
 |
 +-- coloca job
 |
 v
Queue
 |
 +---- Worker 1
 +---- Worker 2
 +---- Worker 3
```

Isso permite escalar workers independentemente.

Exemplo:

```text
10 requisições/s
        |
        v
API x2
        |
        v
Queue
        |
        v
Worker x5
```

---

# 44. Áudio do WhatsApp

Como seu chatbot também trabalha com áudio, o fluxo ideal é:

```text
WhatsApp
   |
   v
Twilio
   |
   v
Webhook
   |
   +-- registra evento
   |
   +-- baixa mídia
   |
   +-- salva referência
   |
   v
Queue
   |
   v
Audio Worker
   |
   +-- download
   +-- valida MIME
   +-- limite de tamanho
   +-- transcrição
   |
   v
texto
   |
   v
LLM
   |
   v
resposta
```

Evite armazenar grandes arquivos de áudio permanentemente no filesystem da VPS.

Quando necessário, use:

```text
S3
```

ou storage compatível.

---

# 45. Domínios

Sugestão:

```text
seudominio.com
```

Site:

```text
https://seudominio.com
```

API:

```text
https://api.seudominio.com
```

Dashboard:

```text
https://app.seudominio.com
```

Webhooks:

```text
https://api.seudominio.com/webhooks/twilio/whatsapp
```

Isso deixa a arquitetura organizada desde o início.

---

# 46. Ambientes

Tenha pelo menos:

```text
development
staging
production
```

Idealmente:

```text
Local
  ↓
Staging
  ↓
Production
```

Você não deveria testar migrations novas diretamente na produção.

---

# 47. Staging

Inicialmente pode ser barato:

```text
VPS pequena
```

ou até um ambiente temporário.

Fluxo:

```text
PR
 |
 v
Tests
 |
 v
Staging
 |
 v
Smoke tests
 |
 v
Production
```

---

# 48. CI

O pipeline deveria executar:

```text
mvn test
mvn verify
```

Depois:

```text
docker build
```

Opcionalmente:

```text
dependency scan
container scan
SAST
```

---

# 49. Healthcheck da aplicação

No Spring Boot:

```text
/actuator/health
```

Resposta esperada:

```json
{
  "status": "UP"
}
```

Docker:

```yaml
healthcheck:
  test:
    [
      "CMD-SHELL",
      "wget --spider -q http://localhost:8080/actuator/health || exit 1"
    ]
  interval: 30s
  timeout: 5s
  retries: 3
```

---

# 50. Graceful shutdown

Configure:

```properties
server.shutdown=graceful
spring.lifecycle.timeout-per-shutdown-phase=30s
```

Isso permite que o Spring termine requisições em andamento antes de encerrar.

---

# 51. Connection pool

Configure HikariCP conscientemente.

Não simplesmente coloque:

```text
maximumPoolSize=100
```

em uma VPS pequena.

Comece com algo conservador.

Exemplo:

```properties
spring.datasource.hikari.maximum-pool-size=10
spring.datasource.hikari.minimum-idle=2
```

Ajuste com métricas.

---

# 52. JVM

Para uma VPS de 4 GB, não deixe a JVM consumir tudo.

Exemplo:

```text
-XX:MaxRAMPercentage=65
```

O restante fica disponível para:

```text
PostgreSQL
Redis
Nginx
Docker
SO
```

---

# 53. Disco

Monitore:

```text
df -h
```

Principalmente:

```text
/var/lib/docker
```

e:

```text
PostgreSQL
```

Logs ilimitados podem destruir o disco.

Configure rotação de logs.

---

# 54. Atualizações

Atualize:

```text
Ubuntu
Docker
PostgreSQL
Redis
Nginx
Java
Spring Boot
```

mas não faça upgrades críticos sem testar.

Use:

```text
staging
```

antes de:

```text
production
```

---

# 55. Backup da aplicação

O código não precisa ser backup da VPS se estiver no Git.

O que precisa ser protegido:

```text
PostgreSQL
.env/secrets
certificados, se não forem regeneráveis
arquivos enviados
configurações
```

Secrets devem existir em um gerenciador seguro ou backup criptografado.

---

# 56. Disaster Recovery

Defina:

## RPO

Quanto de dados você aceita perder?

Exemplo:

```text
RPO = 24h
```

significa que você aceita perder até 24 horas.

## RTO

Quanto tempo aceita ficar fora?

Exemplo:

```text
RTO = 2h
```

significa que quer restaurar o serviço em até duas horas.

Para um SaaS pequeno:

```text
RPO: 24h
RTO: 2–4h
```

é um objetivo inicial razoável.

---

# 57. Checklist de produção

Antes de abrir para clientes:

- [ ] VPS criada
- [ ] Ubuntu atualizado
- [ ] usuário não-root criado
- [ ] SSH por chave
- [ ] firewall configurado
- [ ] Docker instalado
- [ ] Docker Compose instalado
- [ ] domínio configurado
- [ ] Cloudflare configurado
- [ ] HTTPS funcionando
- [ ] PostgreSQL configurado
- [ ] Redis configurado
- [ ] volumes persistentes configurados
- [ ] `.env` protegido
- [ ] secrets fora do Git
- [ ] Spring Actuator configurado
- [ ] healthcheck configurado
- [ ] logs configurados
- [ ] backup PostgreSQL configurado
- [ ] backup externo configurado
- [ ] restore testado
- [ ] migrations configuradas
- [ ] webhook Twilio configurado
- [ ] assinatura do webhook validada
- [ ] idempotência implementada
- [ ] processamento assíncrono implementado
- [ ] rate limiting configurado
- [ ] limite de uso da IA configurado
- [ ] monitoramento externo configurado
- [ ] GitHub Actions configurado
- [ ] rollback testado
- [ ] staging validado

---

# 58. Ordem de implementação

Eu faria nesta ordem:

## Fase 1 — Infraestrutura

1. contratar VPS;
2. instalar Ubuntu;
3. criar usuário;
4. configurar SSH;
5. configurar firewall;
6. instalar Docker;
7. configurar domínio.

## Fase 2 — Aplicação

8. criar Dockerfile;
9. criar Compose;
10. configurar PostgreSQL;
11. configurar Redis;
12. configurar Actuator;
13. configurar healthchecks.

## Fase 3 — HTTPS

14. configurar Cloudflare;
15. configurar DNS;
16. configurar Nginx;
17. configurar TLS;
18. testar webhook.

## Fase 4 — Dados

19. adicionar Flyway;
20. configurar migrations;
21. configurar backup;
22. testar restore.

## Fase 5 — CI/CD

23. criar GitHub Actions;
24. criar imagem Docker;
25. publicar no GHCR;
26. configurar SSH de deploy;
27. fazer deploy automático;
28. testar rollback.

## Fase 6 — Produção

29. configurar monitoramento;
30. configurar alertas;
31. configurar logs;
32. implementar idempotência;
33. implementar rate limiting;
34. implementar limites de uso da IA.

---

# 59. Custo mensal estimado

Uma configuração inicial pode ser aproximadamente:

```text
VPS 4 GB       ~ R$ 30–100
Domínio        ~ R$ variável/anual
Cloudflare     ~ R$ 0 inicialmente
Backup         ~ R$ 5–30
Storage        ~ R$ 5–30
Monitoramento  ~ R$ 0–50
```

O custo mais imprevisível será:

```text
LLM
+
WhatsApp/Twilio
+
transcrição de áudio
```

Portanto, para o seu SaaS, infraestrutura provavelmente não será o maior custo inicialmente.

---

# 60. Arquitetura final recomendada para começar

```text
                         INTERNET
                             |
                             v
                      +-------------+
                      | Cloudflare  |
                      +------+------+
                             |
                             v
                     +---------------+
                     |     Nginx     |
                     +-------+-------+
                             |
                             v
                     +---------------+
                     | Spring Boot   |
                     | Java 21       |
                     +-------+-------+
                             |
               +-------------+-------------+
               |                           |
               v                           v
        +-------------+              +-------------+
        | PostgreSQL  |              |    Redis    |
        +-------------+              +-------------+
               |
               v
          Backup externo


WhatsApp
   |
   v
Twilio
   |
   v
Webhook
   |
   v
Spring Boot
   |
   v
Queue
   |
   v
Worker
   |
   +------> LLM
   |
   +------> Transcrição
   |
   +------> PostgreSQL
   |
   v
Twilio
   |
   v
WhatsApp
```

---

# 61. Minha recomendação específica para o seu projeto

Como você já trabalha com Java/Spring e conhece AWS, eu **não complicaria o primeiro deploy**.

Começaria com:

```text
1 VPS
2 vCPU
4 GB RAM
Ubuntu LTS
Docker Compose
Spring Boot Java 21
PostgreSQL
Redis
Nginx
Cloudflare
GitHub Actions
GHCR
Flyway
Actuator
Backup externo
```

E desenharia o código de forma que a migração futura seja simples:

```text
VPS
  ↓
Managed PostgreSQL
  ↓
App separada de Worker
  ↓
Load Balancer
  ↓
ECS/Fargate
```

Assim você não está construindo uma arquitetura descartável. Está construindo uma **arquitetura pequena que pode evoluir**.

---

# 62. Referências oficiais

Docker — Compose em produção:
https://docs.docker.com/compose/how-tos/production/

Docker — healthchecks e ordem de inicialização:
https://docs.docker.com/compose/how-tos/startup-order/

Cloudflare — proxy DNS:
https://developers.cloudflare.com/dns/proxy-status/

Cloudflare — casos de uso do proxy:
https://developers.cloudflare.com/dns/proxy-status/use-cases/

GitHub Actions — documentação:
https://docs.github.com/actions

---

## Conclusão

Para o estágio atual do SaaS, **VPS + Docker Compose é a escolha que eu faria**.

Não porque seja a arquitetura mais sofisticada, mas porque oferece a melhor relação entre:

```text
Custo
   +
Simplicidade
   +
Controle
   +
Velocidade de desenvolvimento
   +
Possibilidade de evolução
```

O ponto mais importante é não confundir "VPS" com "produção improvisada".

Uma VPS com:

```text
Docker
+ HTTPS
+ Firewall
+ Secrets
+ PostgreSQL persistente
+ Backup externo
+ Healthcheck
+ Monitoring
+ CI/CD
+ Rollback
+ Idempotência
```

é uma infraestrutura de produção perfeitamente legítima para um SaaS pequeno/médio.

Quando o negócio justificar, você migra os componentes individualmente para serviços gerenciados/cloud em vez de reescrever tudo.
