package com.nobru.api_ai.auth.dto;

public record AuthenticationResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserSummary user,
        BusinessSummary business
) {
    public static AuthenticationResponse bearer(String accessToken, long expiresIn, UserSummary user, BusinessSummary business) {
        return new AuthenticationResponse(accessToken, "Bearer", expiresIn, user, business);
    }
}
