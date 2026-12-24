package com.nobru.api_ai.security;

import com.nobru.api_ai.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityRulesTest extends AbstractIntegrationTest {

    private static final String EMAIL = "owner@a.test";
    private static final String PASSWORD = "correct-horse-battery";
    private static final String ALLOWED_ORIGIN = "https://barbahora.netlify.app";

    @BeforeEach
    void setUp() {
        testData.owner(testData.business("Barbearia A"), EMAIL, PASSWORD);
    }

    @Test
    void chatEndpointIsDeniedEvenWithValidToken() throws Exception {
        mockMvc.perform(post("/api/chat/send")
                        .header(HttpHeaders.AUTHORIZATION, bearer(EMAIL, PASSWORD))
                        .contentType("application/json")
                        .content("{\"message\":\"oi\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value("Forbidden"));
    }

    @Test
    void chatEndpointWithoutTokenIsNotReachable() throws Exception {
        mockMvc.perform(post("/api/chat/send")
                        .contentType("application/json")
                        .content("{\"message\":\"oi\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void businessEndpointsRequireToken() throws Exception {
        mockMvc.perform(get("/api/bookings/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/barbershop-services")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/schedules/barbers/1").param("date", "2030-01-01"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/barbers").contentType("application/json").content("{\"name\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthorizedResponseIsJsonWithoutRedirectOrBasicChallenge() throws Exception {
        mockMvc.perform(get("/api/barbers/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.LOCATION))
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(jsonPath("$.status").value("Unauthorized"));
    }

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void otherActuatorEndpointsAreDeniedEvenWithToken() throws Exception {
        String token = bearer(EMAIL, PASSWORD);
        mockMvc.perform(get("/actuator/info").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/env").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownRoutesAreDenied() throws Exception {
        mockMvc.perform(get("/whatever")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/whatever").header(HttpHeaders.AUTHORIZATION, bearer(EMAIL, PASSWORD)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/whatsapp/callback")).andExpect(status().is4xxClientError());
    }

    @Test
    void corsPreflightFromAllowedOriginIsAccepted() throws Exception {
        mockMvc.perform(options("/api/barbers")
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void corsPreflightFromForeignOriginIsRejected() throws Exception {
        mockMvc.perform(options("/api/barbers")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void corsSimpleRequestFromForeignOriginGetsNoCorsHeaders() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new LoginBody(EMAIL, PASSWORD))))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }
}
