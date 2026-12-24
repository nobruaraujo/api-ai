package com.nobru.api_ai.auth;

import com.nobru.api_ai.auth.config.AuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class AuthPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withBean(AuthProperties.class);

    @Test
    void failsToStartWhenSecretIsMissing() {
        runner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("AUTH_JWT_SECRET is required");
        });
    }

    @Test
    void failsToStartWhenSecretIsShorterThan32Bytes() {
        runner.withPropertyValues("auth.jwt.secret=too-short-secret")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessageContaining("AUTH_JWT_SECRET is too short");
                });
    }

    @Test
    void startsWithA32ByteSecret() {
        runner.withPropertyValues("auth.jwt.secret=0123456789abcdef0123456789abcdef")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
