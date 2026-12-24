package com.nobru.api_ai.auth.service;

import com.nobru.api_ai.auth.config.AuthProperties;
import com.nobru.api_ai.auth.domain.RefreshToken;
import com.nobru.api_ai.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Opaque refresh tokens with rotation and reuse detection.
 * Only the SHA-256 of the token is persisted; the raw value exists solely inside the cookie.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 48;

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthProperties authProperties;
    private final SecureRandom secureRandom = new SecureRandom();

    public record IssuedRefreshToken(String rawToken, RefreshToken entity) {
    }

    @Transactional
    public IssuedRefreshToken issueNewFamily(Long userId, Long businessId) {
        return persist(userId, businessId, UUID.randomUUID().toString());
    }

    /**
     * Validates and rotates a refresh token. Reusing an already rotated/revoked token
     * revokes the whole family and fails.
     */
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public IssuedRefreshToken rotate(String rawToken) {
        RefreshToken current = refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(AuthenticationFailedException::new);

        Instant now = Instant.now();
        if (current.isRevoked()) {
            log.warn("Refresh token reuse detected for family {}. Revoking the whole family.", current.getFamilyId());
            refreshTokenRepository.revokeFamily(current.getFamilyId(), now);
            throw new AuthenticationFailedException();
        }
        if (current.isExpired(now)) {
            throw new AuthenticationFailedException();
        }

        IssuedRefreshToken next = persist(current.getUserId(), current.getBusinessId(), current.getFamilyId());

        current.setRevokedAt(now);
        current.setReplacedById(next.entity().getId());
        refreshTokenRepository.save(current);

        return next;
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        refreshTokenRepository.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevokedAt(Instant.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    public RefreshToken requireUsable(String rawToken) {
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(AuthenticationFailedException::new);
        if (!token.isUsable(Instant.now())) throw new AuthenticationFailedException();
        return token;
    }

    public long refreshTokenTtlSeconds() {
        return authProperties.getRefreshTokenTtl().toSeconds();
    }

    private IssuedRefreshToken persist(Long userId, Long businessId, String familyId) {
        byte[] raw = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(raw);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        RefreshToken saved = refreshTokenRepository.saveAndFlush(RefreshToken.builder()
                .userId(userId)
                .businessId(businessId)
                .tokenHash(hash(rawToken))
                .familyId(familyId)
                .expiresAt(Instant.now().plus(authProperties.getRefreshTokenTtl()))
                .build());

        return new IssuedRefreshToken(rawToken, saved);
    }

    public static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
