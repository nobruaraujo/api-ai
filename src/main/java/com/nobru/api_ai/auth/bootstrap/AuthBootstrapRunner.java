package com.nobru.api_ai.auth.bootstrap;

import com.nobru.api_ai.auth.config.AuthProperties;
import com.nobru.api_ai.auth.domain.Business;
import com.nobru.api_ai.auth.domain.BusinessStatus;
import com.nobru.api_ai.auth.domain.Membership;
import com.nobru.api_ai.auth.domain.Role;
import com.nobru.api_ai.auth.domain.UserAccount;
import com.nobru.api_ai.auth.repository.BusinessRepository;
import com.nobru.api_ai.auth.repository.MembershipRepository;
import com.nobru.api_ai.auth.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the very first Business + OWNER user from environment variables.
 * Never overwrites an existing user and never logs the password or its hash.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuthBootstrapRunner implements ApplicationRunner {

    private final AuthProperties authProperties;
    private final BusinessRepository businessRepository;
    private final UserAccountRepository userAccountRepository;
    private final MembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AuthProperties.Bootstrap bootstrap = authProperties.getBootstrap();
        if (!bootstrap.isComplete()) {
            log.debug("Auth bootstrap skipped: AUTH_BOOTSTRAP_* variables are not fully set.");
            return;
        }

        String email = UserAccount.normalizeEmail(bootstrap.getAdminEmail());
        if (userAccountRepository.existsByEmail(email)) {
            log.info("Auth bootstrap skipped: user already exists. Password left untouched.");
            return;
        }

        String businessName = bootstrap.getBusinessName().trim();
        Business business = businessRepository.findFirstByNameIgnoreCase(businessName)
                .orElseGet(() -> businessRepository.save(Business.builder()
                        .name(businessName)
                        .segment("barbershop")
                        .timezone("America/Sao_Paulo")
                        .status(BusinessStatus.ACTIVE)
                        .build()));

        UserAccount user = userAccountRepository.save(UserAccount.builder()
                .email(email)
                .name(businessName + " Owner")
                .passwordHash(passwordEncoder.encode(bootstrap.getAdminPassword()))
                .enabled(true)
                .build());

        membershipRepository.save(Membership.builder()
                .businessId(business.getId())
                .userId(user.getId())
                .role(Role.OWNER)
                .build());

        log.info("Auth bootstrap completed: business id={} and OWNER user id={} created.",
                business.getId(), user.getId());
    }
}
