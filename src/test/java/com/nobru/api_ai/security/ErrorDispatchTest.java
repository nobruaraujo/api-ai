package com.nobru.api_ai.security;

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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs on a real servlet container: MockMvc does not perform the container's forward to /error,
 * which is exactly what used to turn every 404/405/500 into a misleading 403.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorDispatchTest extends AbstractIntegrationTest {

    private static final String EMAIL = "owner@a.test";
    private static final String PASSWORD = "correct-horse-battery";

    @Autowired
    private TestRestTemplate rest;

    @BeforeEach
    void setUp() {
        testData.owner(testData.business("Barbearia A"), EMAIL, PASSWORD);
    }

    @Test
    void unsupportedMethodOnExistingRouteReturns405InsteadOf403() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, bearer(EMAIL, PASSWORD));
        ResponseEntity<String> response = rest.exchange("/api/barbershop-services", HttpMethod.DELETE,
                new HttpEntity<>(headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }

    @Test
    void unmappedApiRouteWithTokenReturns404InsteadOf403() throws Exception {
        ResponseEntity<String> response = get("/api/does-not-exist", bearer(EMAIL, PASSWORD));
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void errorDispatchDoesNotBypassAuthentication() {
        assertThat(get("/api/barbershop-services", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get("/api/does-not-exist", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(get("/error", null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void routesOutsideApiStayDeniedForAuthenticatedUsers() throws Exception {
        assertThat(get("/whatever", bearer(EMAIL, PASSWORD)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private ResponseEntity<String> get(String path, String authorization) {
        HttpHeaders headers = new HttpHeaders();
        if (authorization != null) headers.set(HttpHeaders.AUTHORIZATION, authorization);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }
}
