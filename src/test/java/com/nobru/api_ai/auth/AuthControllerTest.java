package com.nobru.api_ai.auth;

import com.nobru.api_ai.auth.domain.Business;
import com.nobru.api_ai.auth.domain.UserAccount;
import com.nobru.api_ai.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerTest extends AbstractIntegrationTest {

    private static final String EMAIL = "owner@barbearia-a.test";
    private static final String PASSWORD = "correct-horse-battery";

    private Business business;
    private UserAccount owner;

    @BeforeEach
    void setUp() {
        business = testData.business("Barbearia A");
        owner = testData.owner(business, EMAIL, PASSWORD);
    }

    @Test
    void loginWithValidCredentialsReturnsAccessTokenAndRefreshCookie() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new LoginBody(EMAIL, PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.id").value(owner.getId()))
                .andExpect(jsonPath("$.user.email").value(EMAIL))
                .andExpect(jsonPath("$.business.id").value(business.getId()))
                .andExpect(jsonPath("$.business.name").value("Barbearia A"))
                .andExpect(jsonPath("$.business.role").value("OWNER"))
                .andReturn();

        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie)
                .startsWith("refresh_token=")
                .contains("Path=/api/auth")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=None")
                .contains("Max-Age=" + 30L * 24 * 60 * 60);
        assertThat(refreshTokenRepository.count()).isEqualTo(1);
    }

    @Test
    void loginEmailIsCaseInsensitive() throws Exception {
        login(EMAIL.toUpperCase(), PASSWORD);
    }

    @Test
    void wrongPasswordAndUnknownEmailReturnTheSameGeneric401() throws Exception {
        MvcResult wrongPassword = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new LoginBody(EMAIL, "wrong-password"))))
                .andExpect(status().isUnauthorized())
                .andReturn();

        MvcResult unknownEmail = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new LoginBody("nobody@nowhere.test", PASSWORD))))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertThat(messageOf(wrongPassword)).isEqualTo(messageOf(unknownEmail));
        assertThat(wrongPassword.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(unknownEmail.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(refreshTokenRepository.count()).isZero();
    }

    @Test
    void meReturnsUserBusinessAndRoleFromToken() throws Exception {
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(EMAIL, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.id").value(owner.getId()))
                .andExpect(jsonPath("$.business.id").value(business.getId()))
                .andExpect(jsonPath("$.business.role").value("OWNER"));
    }

    @Test
    void meWithoutTokenReturns401Json() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("Unauthorized"));
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = bearer(EMAIL, PASSWORD);
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, tampered))
                .andExpect(status().isUnauthorized());
    }

    private String messageOf(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("message").asText();
    }
}
