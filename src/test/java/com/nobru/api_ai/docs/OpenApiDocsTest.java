package com.nobru.api_ai.docs;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiDocsTest {

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    class Enabled {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ObjectMapper objectMapper;

        private JsonNode spec() throws Exception {
            String json = mockMvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            return objectMapper.readTree(json);
        }

        @Test
        void documentsEveryPublicEndpoint() throws Exception {
            JsonNode paths = spec().get("paths");

            assertThat(paths.has("/api/auth/login")).isTrue();
            assertThat(paths.has("/api/auth/refresh")).isTrue();
            assertThat(paths.has("/api/auth/logout")).isTrue();
            assertThat(paths.has("/api/auth/me")).isTrue();
            assertThat(paths.get("/api/barbers").has("post")).isTrue();
            assertThat(paths.get("/api/barbers").has("get")).isTrue();
            assertThat(paths.get("/api/bookings").has("get")).isTrue();
            assertThat(paths.get("/api/barbershop-services").has("get")).isTrue();
            assertThat(paths.get("/api/barbers/{id}").has("get")).isTrue();
            assertThat(paths.get("/api/bookings").has("post")).isTrue();
            assertThat(paths.get("/api/bookings/{id}").has("get")).isTrue();
            assertThat(paths.get("/api/schedules/barbers/{barberId}").has("get")).isTrue();
            assertThat(paths.get("/api/schedules/barbers/{barberId}").has("post")).isTrue();
            assertThat(paths.get("/api/barbershop-services").has("post")).isTrue();
            assertThat(paths.get("/api/barbershop-services/{id}").has("get")).isTrue();
            assertThat(paths.get("/whatsapp/callback").has("post")).isTrue();
        }

        @Test
        void hidesTheBlockedChatEndpoint() throws Exception {
            assertThat(spec().get("paths").has("/api/chat/send")).isFalse();
        }

        @Test
        void neverExposesTheTenantPrincipalOrBusinessIdAsInput() throws Exception {
            List<String> parameterNames = new ArrayList<>();
            spec().get("paths").forEach(path -> path.forEach(operation -> {
                JsonNode parameters = operation.get("parameters");
                if (parameters != null) parameters.forEach(p -> parameterNames.add(p.get("name").asText()));
            }));

            assertThat(parameterNames).doesNotContain("principal", "userId", "businessId", "role", "params");
        }

        @Test
        void securitySchemesMatchTheAuthenticationFlow() throws Exception {
            JsonNode spec = spec();
            JsonNode schemes = spec.at("/components/securitySchemes");
            assertThat(schemes.at("/bearerAuth/scheme").asText()).isEqualTo("bearer");
            assertThat(schemes.at("/refreshCookie/in").asText()).isEqualTo("cookie");
            assertThat(schemes.at("/refreshCookie/name").asText()).isEqualTo("refresh_token");

            // Bearer by default...
            assertThat(spec.at("/security/0").has("bearerAuth")).isTrue();
            // ...but login and the webhook are public, refresh/logout use the cookie.
            assertThat(spec.at("/paths/~1api~1auth~1login/post/security")).hasSize(0);
            assertThat(spec.at("/paths/~1whatsapp~1callback/post/security")).hasSize(0);
            assertThat(spec.at("/paths/~1api~1auth~1refresh/post/security/0").has("refreshCookie")).isTrue();
            assertThat(spec.at("/paths/~1api~1barbers~1{id}/get/responses").has("404")).isTrue();
            assertThat(spec.at("/components/schemas").has("ApiErrorResponse")).isTrue();
        }

        @Test
        void swaggerUiIsServed() throws Exception {
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        }

        /** Writes target/openapi.yaml, the source of docs/api/openapi.yaml. */
        @Test
        void exportsYamlSpec() throws Exception {
            String yaml = mockMvc.perform(get("/v3/api-docs.yaml"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(yaml).startsWith("openapi:");
            Files.writeString(Path.of("target", "openapi.yaml"), yaml, StandardCharsets.UTF_8);
        }
    }

    @Nested
    @SpringBootTest(properties = {"springdoc.api-docs.enabled=false", "springdoc.swagger-ui.enabled=false"})
    @AutoConfigureMockMvc
    class Disabled {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void docsDoNotExistWhenDisabled() throws Exception {
            mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
        }
    }
}
