package com.nobru.api_ai.auth.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "auth")
@Getter
@Setter
public class AuthProperties {

    public static final int MIN_SECRET_BYTES = 32;

    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private RefreshCookie refreshCookie = new RefreshCookie();
    private Bootstrap bootstrap = new Bootstrap();
    private Duration accessTokenTtl = Duration.ofMinutes(15);
    private Duration refreshTokenTtl = Duration.ofDays(30);

    @PostConstruct
    void validate() {
        String secret = jwt.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "AUTH_JWT_SECRET is required but was not provided. "
                            + "Set the AUTH_JWT_SECRET environment variable with at least "
                            + MIN_SECRET_BYTES + " bytes of random data "
                            + "(e.g. `openssl rand -base64 48`).");
        }
        int length = secret.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "AUTH_JWT_SECRET is too short: " + length + " bytes. "
                            + "HS256 requires at least " + MIN_SECRET_BYTES + " bytes "
                            + "(e.g. `openssl rand -base64 48`).");
        }
    }

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private String issuer = "api-ai";
    }

    @Getter
    @Setter
    public static class Cors {
        private List<String> allowedOrigins = List.of();
    }

    @Getter
    @Setter
    public static class RefreshCookie {
        private boolean secure = true;
        private String sameSite = "None";
    }

    @Getter
    @Setter
    public static class Bootstrap {
        private String businessName;
        private String adminEmail;
        private String adminPassword;

        public boolean isComplete() {
            return isFilled(businessName) && isFilled(adminEmail) && isFilled(adminPassword);
        }

        private static boolean isFilled(String value) {
            return value != null && !value.isBlank();
        }
    }
}
