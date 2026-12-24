# Documentação da API (OpenAPI / Swagger)

`openapi.yaml` é a especificação OpenAPI 3.1 de todos os endpoints públicos da api-ai, gerada a partir
do código pelo springdoc.

## Como visualizar

- **Sem rodar nada:** abra https://editor.swagger.io e cole o conteúdo de `openapi.yaml`
  (ou *File → Import file*).
- **Postman / Insomnia:** *Import* → selecione `openapi.yaml`. A coleção já vem com as rotas, os exemplos
  e a autenticação Bearer.
- **Swagger UI interativo (local):** suba o app com `API_DOCS_ENABLED=true` e abra
  http://localhost:8080/swagger-ui.html. Faça o login em `POST /api/auth/login`, copie o `accessToken`
  e cole em **Authorize** para testar as rotas protegidas.

Em produção a documentação fica **desligada** (`API_DOCS_ENABLED=false`) e o Nginx também não expõe
`/swagger-ui` nem `/v3/api-docs`.

## Como atualizar

A especificação vem das anotações nos controllers e DTOs (`@Operation`, `@ApiResponse`, `@Schema`).
Depois de mudar um endpoint:

```bash
./mvnw test -Dtest=OpenApiDocsTest     # gera target/openapi.yaml
cp target/openapi.yaml docs/api/openapi.yaml
```

e faça commit junto com a mudança do código.

## O que não está na especificação

- `POST /api/chat/send`: bloqueado no app e no Nginx; uso interno da IA.
- `GET /actuator/health`: health check público, sem corpo relevante (`{"status":"UP"}`).
