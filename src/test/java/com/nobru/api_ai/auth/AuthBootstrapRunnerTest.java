package com.nobru.api_ai.auth;

import com.nobru.api_ai.auth.bootstrap.AuthBootstrapRunner;
import com.nobru.api_ai.auth.config.AuthProperties;
import com.nobru.api_ai.auth.domain.Membership;
import com.nobru.api_ai.auth.domain.Role;
import com.nobru.api_ai.auth.domain.UserAccount;
import com.nobru.api_ai.support.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class AuthBootstrapRunnerTest extends AbstractIntegrationTest {

    @Autowired
    private AuthBootstrapRunner runner;

    @Autowired
    private AuthProperties authProperties;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void clearBootstrap() {
        configure(null, null, null);
    }

    @Test
    void createsBusinessOwnerAndMembershipWhenAllVariablesAreSet() throws Exception {
        configure("Barbearia Seed", "Admin@Seed.test", "initial-password-123");

        runner.run(new DefaultApplicationArguments());

        UserAccount user = userAccountRepository.findByEmail("admin@seed.test").orElseThrow();
        assertThat(passwordEncoder.matches("initial-password-123", user.getPasswordHash())).isTrue();
        assertThat(user.getPasswordHash()).isNotEqualTo("initial-password-123");
        assertThat(businessRepository.findFirstByNameIgnoreCase("Barbearia Seed")).isPresent();
        assertThat(membershipRepository.findAllByUserIdOrderByIdAsc(user.getId()))
                .extracting(Membership::getRole)
                .containsExactly(Role.OWNER);

        // The created user can log in.
        login("admin@seed.test", "initial-password-123");
    }

    @Test
    void doesNotChangePasswordOfAnExistingUser() throws Exception {
        configure("Barbearia Seed", "admin@seed.test", "first-password-123");
        runner.run(new DefaultApplicationArguments());

        configure("Barbearia Seed", "admin@seed.test", "second-password-456");
        runner.run(new DefaultApplicationArguments());

        UserAccount user = userAccountRepository.findByEmail("admin@seed.test").orElseThrow();
        assertThat(passwordEncoder.matches("first-password-123", user.getPasswordHash())).isTrue();
        assertThat(userAccountRepository.count()).isEqualTo(1);
        assertThat(businessRepository.count()).isEqualTo(1);
        assertThat(membershipRepository.count()).isEqualTo(1);
    }

    @Test
    void skipsWhenVariablesAreIncomplete() throws Exception {
        configure("Barbearia Seed", "admin@seed.test", "");

        runner.run(new DefaultApplicationArguments());

        assertThat(userAccountRepository.count()).isZero();
        assertThat(businessRepository.count()).isZero();
    }

    private void configure(String businessName, String email, String password) {
        AuthProperties.Bootstrap bootstrap = authProperties.getBootstrap();
        bootstrap.setBusinessName(businessName);
        bootstrap.setAdminEmail(email);
        bootstrap.setAdminPassword(password);
    }
}
