package com.nobru.api_ai.auth;

import com.nobru.api_ai.auth.domain.RefreshToken;
import com.nobru.api_ai.auth.service.RefreshTokenService;
import com.nobru.api_ai.auth.web.RefreshCookieFactory;
import com.nobru.api_ai.support.AbstractIntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RefreshTokenFlowTest extends AbstractIntegrationTest {

    private static final String EMAIL = "owner@barbearia-a.test";
    private static final String PASSWORD = "correct-horse-battery";
    private static final String ALLOWED_ORIGIN = "https://barbahora.netlify.app";

    @BeforeEach
    void setUp() {
        testData.owner(testData.business("Barbearia A"), EMAIL, PASSWORD);
    }

    @Test
    void refreshRotatesTokenWithinTheSameFamily() throws Exception {
        String first = refreshCookieOf(login(EMAIL, PASSWORD));

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .cookie(new Cookie(RefreshCookieFactory.COOKIE_NAME, first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        String second = refreshCookieOf(refreshed);
        assertThat(second).isNotBlank().isNotEqualTo(first);

        RefreshToken old = tokenFor(first);
        RefreshToken current = tokenFor(second);
        assertThat(old.isRevoked()).isTrue();
        assertThat(old.getReplacedById()).isEqualTo(current.getId());
        assertThat(current.isRevoked()).isFalse();
        assertThat(current.getFamilyId()).isEqualTo(old.getFamilyId());
    }

    @Test
    void reusingARotatedRefreshTokenRevokesTheWholeFamily() throws Exception {
        String first = refreshCookieOf(login(EMAIL, PASSWORD));
        String second = refreshCookieOf(refresh(first).andExpect(status().isOk()).andReturn());

        // Attacker replays the old token.
        refresh(first).andExpect(status().isUnauthorized());

        String familyId = tokenFor(first).getFamilyId();
        List<RefreshToken> family = refreshTokenRepository.findAll().stream()
                .filter(t -> t.getFamilyId().equals(familyId))
                .toList();
        assertThat(family).hasSize(2).allMatch(RefreshToken::isRevoked);

        // The legitimate (latest) token is no longer usable either.
        refresh(second).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshWithoutCookieReturns401() throws Exception {
        mockMvc.perform(post("/api/auth/refresh").header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshWithUnknownTokenReturns401() throws Exception {
        refresh("not-a-real-token").andExpect(status().isUnauthorized());
    }

    @Test
    void refreshFromForeignOriginIsRejected() throws Exception {
        String first = refreshCookieOf(login(EMAIL, PASSWORD));

        mockMvc.perform(post("/api/auth/refresh")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .cookie(new Cookie(RefreshCookieFactory.COOKIE_NAME, first)))
                .andExpect(status().isForbidden());

        assertThat(tokenFor(first).isRevoked()).isFalse();
    }

    @Test
    void logoutRevokesRefreshTokenAndClearsCookie() throws Exception {
        String token = refreshCookieOf(login(EMAIL, PASSWORD));

        MvcResult logout = mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .cookie(new Cookie(RefreshCookieFactory.COOKIE_NAME, token)))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(logout.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .startsWith("refresh_token=;")
                .contains("Max-Age=0")
                .contains("Path=/api/auth");
        assertThat(tokenFor(token).isRevoked()).isTrue();

        refresh(token).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutFromForeignOriginIsRejected() throws Exception {
        String token = refreshCookieOf(login(EMAIL, PASSWORD));

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .cookie(new Cookie(RefreshCookieFactory.COOKIE_NAME, token)))
                .andExpect(status().isForbidden());

        assertThat(tokenFor(token).isRevoked()).isFalse();
    }

    private org.springframework.test.web.servlet.ResultActions refresh(String rawToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                .cookie(new Cookie(RefreshCookieFactory.COOKIE_NAME, rawToken)));
    }

    private RefreshToken tokenFor(String rawToken) {
        return refreshTokenRepository.findByTokenHash(RefreshTokenService.hash(rawToken)).orElseThrow();
    }

    private static String refreshCookieOf(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie(RefreshCookieFactory.COOKIE_NAME);
        assertThat(cookie).as("refresh cookie").isNotNull();
        return cookie.getValue();
    }
}
