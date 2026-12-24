package com.nobru.api_ai.api.docs;

import com.nobru.api_ai.api.exception.ApiErrorResponse;
import com.nobru.api_ai.auth.web.AuthPrincipal;
import com.nobru.api_ai.auth.web.RefreshCookieFactory;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI description of the public HTTP contract.
 *
 * <p>Served at /v3/api-docs and /swagger-ui.html only when API_DOCS_ENABLED=true (off in production).
 * The exported copy lives in docs/api/openapi.yaml.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";
    public static final String REFRESH_COOKIE = "refreshCookie";

    static {
        // Resolved from the validated JWT, never sent by the client: keep it out of the contract.
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(AuthPrincipal.class);
    }

    @Bean
    public OpenAPI apiAiOpenApi() {
        Components components = new Components()
                .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Access token returned by POST /api/auth/login or /api/auth/refresh. "
                                + "Valid for 15 minutes. Send as `Authorization: Bearer <token>`."))
                .addSecuritySchemes(REFRESH_COOKIE, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.COOKIE)
                        .name(RefreshCookieFactory.COOKIE_NAME)
                        .description("HttpOnly refresh cookie set by the login. Browsers send it automatically "
                                + "with `credentials: 'include'`; JavaScript cannot read it."));

        ModelConverters.getInstance().read(ApiErrorResponse.class).forEach(components::addSchemas);

        return new OpenAPI()
                .info(new Info()
                        .title("api-ai")
                        .version("v1")
                        .description("""
                                Backend da Barba & Hora: barbeiros, serviços, agendas e agendamentos, \
                                com autenticação JWT e escopo por negócio (multi-tenant).

                                **Fluxo de autenticação**
                                1. `POST /api/auth/login` → `accessToken` (15 min) + cookie HttpOnly `refresh_token`.
                                2. Demais chamadas: `Authorization: Bearer <accessToken>`.
                                3. Ao receber `401`, chame `POST /api/auth/refresh` (com `credentials: 'include'`) \
                                e repita a chamada com o novo token.
                                4. `POST /api/auth/logout` revoga o refresh e apaga o cookie.

                                **Multi-tenant**: o negócio vem do token. O cliente nunca envia `businessId`; \
                                um recurso de outro negócio responde `404`.

                                **Erros** seguem sempre o schema `ApiErrorResponse`. Login tem limite de \
                                5 tentativas/min por IP (`429`, aplicado pelo Nginx).

                                Health check público: `GET /actuator/health`.
                                """))
                .servers(List.of(
                        new Server().url("https://novak.dev.br").description("Produção"),
                        new Server().url("http://localhost:8080").description("Local")))
                .components(components)
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
