package com.nobru.api_ai.support;

import com.nobru.api_ai.auth.domain.Business;
import com.nobru.api_ai.auth.domain.BusinessStatus;
import com.nobru.api_ai.auth.domain.Membership;
import com.nobru.api_ai.auth.domain.Role;
import com.nobru.api_ai.auth.domain.UserAccount;
import com.nobru.api_ai.auth.repository.BusinessRepository;
import com.nobru.api_ai.auth.repository.MembershipRepository;
import com.nobru.api_ai.auth.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TestDataFactory {

    private final BusinessRepository businessRepository;
    private final UserAccountRepository userAccountRepository;
    private final MembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;

    public Business business(String name) {
        return businessRepository.save(Business.builder()
                .name(name)
                .segment("barbershop")
                .timezone("America/Sao_Paulo")
                .status(BusinessStatus.ACTIVE)
                .build());
    }

    public UserAccount owner(Business business, String email, String rawPassword) {
        UserAccount user = userAccountRepository.save(UserAccount.builder()
                .email(email)
                .name("Owner of " + business.getName())
                .passwordHash(passwordEncoder.encode(rawPassword))
                .enabled(true)
                .build());

        membershipRepository.save(Membership.builder()
                .businessId(business.getId())
                .userId(user.getId())
                .role(Role.OWNER)
                .build());

        return user;
    }
}
