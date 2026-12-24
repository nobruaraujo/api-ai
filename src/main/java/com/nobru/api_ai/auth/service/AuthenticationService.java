package com.nobru.api_ai.auth.service;

import com.nobru.api_ai.auth.domain.Business;
import com.nobru.api_ai.auth.domain.Membership;
import com.nobru.api_ai.auth.domain.RefreshToken;
import com.nobru.api_ai.auth.domain.Role;
import com.nobru.api_ai.auth.domain.UserAccount;
import com.nobru.api_ai.auth.dto.AuthenticationResponse;
import com.nobru.api_ai.auth.dto.BusinessSummary;
import com.nobru.api_ai.auth.dto.LoginRequest;
import com.nobru.api_ai.auth.dto.MeResponse;
import com.nobru.api_ai.auth.dto.UserSummary;
import com.nobru.api_ai.auth.repository.BusinessRepository;
import com.nobru.api_ai.auth.repository.MembershipRepository;
import com.nobru.api_ai.auth.repository.UserAccountRepository;
import com.nobru.api_ai.auth.web.AuthPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class AuthenticationService {

    private final UserAccountRepository userAccountRepository;
    private final MembershipRepository membershipRepository;
    private final BusinessRepository businessRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;

    /**
     * Hash of a random throwaway password, matched when the e-mail does not exist so the
     * response time of "unknown e-mail" and "wrong password" stays comparable.
     */
    private final String dummyPasswordHash;

    public AuthenticationService(UserAccountRepository userAccountRepository,
                                 MembershipRepository membershipRepository,
                                 BusinessRepository businessRepository,
                                 PasswordEncoder passwordEncoder,
                                 AccessTokenService accessTokenService,
                                 RefreshTokenService refreshTokenService) {
        this.userAccountRepository = userAccountRepository;
        this.membershipRepository = membershipRepository;
        this.businessRepository = businessRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
        this.dummyPasswordHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    public record AuthenticationResult(AuthenticationResponse response, String refreshToken) {
    }

    @Transactional
    public AuthenticationResult login(LoginRequest request) {
        String email = UserAccount.normalizeEmail(request.email());
        Optional<UserAccount> maybeUser = userAccountRepository.findByEmail(email);

        if (maybeUser.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            throw new AuthenticationFailedException();
        }

        UserAccount user = maybeUser.get();
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash()) || !user.isEnabled()) {
            throw new AuthenticationFailedException();
        }

        Membership membership = primaryMembership(user.getId());
        Business business = businessRepository.findById(membership.getBusinessId())
                .orElseThrow(AuthenticationFailedException::new);

        RefreshTokenService.IssuedRefreshToken refresh =
                refreshTokenService.issueNewFamily(user.getId(), business.getId());

        return buildResult(user, business, membership.getRole(), refresh.rawToken());
    }

    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public AuthenticationResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new AuthenticationFailedException();
        }

        RefreshTokenService.IssuedRefreshToken rotated = refreshTokenService.rotate(rawRefreshToken);
        RefreshToken token = rotated.entity();

        UserAccount user = userAccountRepository.findById(token.getUserId())
                .orElseThrow(AuthenticationFailedException::new);
        if (!user.isEnabled()) throw new AuthenticationFailedException();

        Business business = businessRepository.findById(token.getBusinessId())
                .orElseThrow(AuthenticationFailedException::new);
        Membership membership = membershipRepository
                .findByBusinessIdAndUserId(business.getId(), user.getId())
                .orElseThrow(AuthenticationFailedException::new);

        return buildResult(user, business, membership.getRole(), rotated.rawToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    @Transactional(readOnly = true)
    public MeResponse me(AuthPrincipal principal) {
        UserAccount user = userAccountRepository.findById(principal.userId())
                .orElseThrow(AuthenticationFailedException::new);
        Business business = businessRepository.findById(principal.businessId())
                .orElseThrow(AuthenticationFailedException::new);
        return new MeResponse(toUserSummary(user), new BusinessSummary(business.getId(), business.getName(), principal.role()));
    }

    /**
     * Picks the business used by the issued token.
     * TODO(SaaS): when a user belongs to more than one business, the frontend must be able
     * to select the active business (and re-issue the token for it). For now the OWNER
     * membership wins, falling back to the oldest membership.
     */
    private Membership primaryMembership(Long userId) {
        List<Membership> memberships = membershipRepository.findAllByUserIdOrderByIdAsc(userId);
        return memberships.stream()
                .min(Comparator.comparingInt(m -> m.getRole() == Role.OWNER ? 0 : 1))
                .orElseThrow(AuthenticationFailedException::new);
    }

    private AuthenticationResult buildResult(UserAccount user, Business business, Role role, String rawRefreshToken) {
        String accessToken = accessTokenService.issue(user.getId(), business.getId(), role);
        AuthenticationResponse response = AuthenticationResponse.bearer(
                accessToken,
                accessTokenService.accessTokenTtlSeconds(),
                toUserSummary(user),
                new BusinessSummary(business.getId(), business.getName(), role));
        return new AuthenticationResult(response, rawRefreshToken);
    }

    private static UserSummary toUserSummary(UserAccount user) {
        return new UserSummary(user.getId(), user.getName(), user.getEmail());
    }
}
