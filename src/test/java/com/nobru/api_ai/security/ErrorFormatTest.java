package com.nobru.api_ai.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.nobru.api_ai.api.service.BarberService;
import com.nobru.api_ai.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Errors rendered by the container's /error page must use the same shape as ApiErrorResponse
 * and must never leak internals. Needs a real servlet container (MockMvc skips /error).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorFormatTest extends AbstractIntegrationTest {

    private static final String EMAIL = "owner@a.test";
    private static final String PASSWORD = "correct-horse-battery";
    private static final String INTERNAL_DETAIL = "jdbc connection pool exhausted at db-host:5432";

    @Autowired
    private TestRestTemplate rest;

    @MockitoBean
    private BarberService barberService;

    @BeforeEach
    void setUp() {
        testData.owner(testData.business("Barbearia A"), EMAIL, PASSWORD);
        when(barberService.getAllBarbers(any())).thenThrow(new IllegalStateException(INTERNAL_DETAIL));
    }

    @Test
    void unexpectedExceptionBecomesGeneric500WithoutLeakingDetails() throws Exception {
        ResponseEntity<String> response = get("/api/barbers");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.get("status").asText()).isEqualTo("Internal Server Error");
        assertThat(body.get("message").asText()).isEqualTo("Erro interno do servidor");
        assertThat(body.has("timestamp")).isTrue();
        assertThat(response.getBody())
                .doesNotContain(INTERNAL_DETAIL)
                .doesNotContain("IllegalStateException")
                .doesNotContain("trace")
                .doesNotContain("\"path\"");
    }

    @Test
    void unmappedRouteUsesTheStandardErrorShape() throws Exception {
        ResponseEntity<String> response = get("/api/does-not-exist");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        JsonNode body = objectMapper.readTree(response.getBody());
        assertThat(body.get("status").asText()).isEqualTo("Not Found");
        assertThat(body.get("message").asText()).isEqualTo("Recurso não encontrado");
    }

    @Test
    void unsupportedMethodUsesTheStandardErrorShape() throws Exception {
        ResponseEntity<String> response = rest.exchange("/api/barbers/1", HttpMethod.DELETE,
                new HttpEntity<>(authHeaders()), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(objectMapper.readTree(response.getBody()).get("message").asText())
                .isEqualTo("Método não permitido para este recurso");
    }

    private ResponseEntity<String> get(String path) throws Exception {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(authHeaders()), String.class);
    }

    private HttpHeaders authHeaders() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, bearer(EMAIL, PASSWORD));
        return headers;
    }
}
