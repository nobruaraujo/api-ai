# api-ai

Backend multi-tenant de agendamento para barbearias, com atendente de IA no WhatsApp.
Java 25, Spring Boot 3.5, Spring AI (OpenAI), PostgreSQL, Twilio.

**Antes de escrever ou revisar código, leia `docs/engineering-standards.md`.**

## Comandos

O build exige JDK 25. Verificação completa, a mesma do CI (testes em H2, sem serviços externos nem secrets):

```bash
./mvnw -B -ntp verify
```

Sem JDK 25 instalado, o JDK 24 serve para testar localmente (o CI confirma no 25). Aponte `JAVA_HOME`
para ele, por exemplo em `~/.jdks`:

```bash
JAVA_HOME=<jdk-24> ./mvnw -B -ntp -Djava.version=24 verify
```

## Onde está cada coisa

- `api/`: agenda, barbeiros, serviços e agendamentos. `api/tools/`: ferramentas que a IA pode chamar.
- `auth/`: JWT, refresh token, negócios e usuários.
- `whatsapp/`: webhook do Twilio e envio de mensagens.
- `ai/`: chat, memória e persona do atendente.
- `docs/`: API, banco, deploy e Nginx. O `README.md` da raiz está desatualizado (cita MySQL).

## Cuidados

- **Merge na `main` pode publicar em produção automaticamente.** Só o dono do projeto faz merge.
- **O repositório é público.** Nada de secrets, dados de clientes ou vulnerabilidades ainda não corrigidas em commits, PRs ou issues.
- Tasks ficam em `.tasks/`, fora do git, e são espelhadas no Jira: site `novak-dev.atlassian.net`, projeto `IRM` (Irmandade Bot).
