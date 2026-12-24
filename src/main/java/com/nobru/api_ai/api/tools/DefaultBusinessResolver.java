package com.nobru.api_ai.api.tools;

import com.nobru.api_ai.auth.config.AuthProperties;
import com.nobru.api_ai.auth.domain.Business;
import com.nobru.api_ai.auth.repository.BusinessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Resolves the tenant used by the AI assistant while the product is single-tenant (MVP).
 *
 * <p>The AI never chooses the tenant: it is resolved from the bootstrap configuration
 * (AUTH_BOOTSTRAP_BUSINESS_NAME) or, as a fallback, from the first registered business.
 *
 * <p>TODO(SaaS): once multi-tenant, the business must be resolved from the WhatsApp channel,
 * i.e. by looking up the Twilio "To" number of the incoming message, and propagated through
 * the chat conversation instead of being inferred here.
 */
@Component
@RequiredArgsConstructor
public class DefaultBusinessResolver {

    private final BusinessRepository businessRepository;
    private final AuthProperties authProperties;

    public Long resolveBusinessId() {
        String configuredName = authProperties.getBootstrap().getBusinessName();
        if (configuredName != null && !configuredName.isBlank()) {
            return businessRepository.findFirstByNameIgnoreCase(configuredName.trim())
                    .map(Business::getId)
                    .orElseThrow(DefaultBusinessResolver::noBusiness);
        }
        return businessRepository.findFirstByOrderByIdAsc()
                .map(Business::getId)
                .orElseThrow(DefaultBusinessResolver::noBusiness);
    }

    private static IllegalStateException noBusiness() {
        return new IllegalStateException(
                "No business configured. Run the application once with AUTH_BOOTSTRAP_* variables set.");
    }
}
