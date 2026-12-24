package com.nobru.api_ai.auth.web;

import com.nobru.api_ai.auth.domain.Role;

/**
 * Tenant-scoped identity extracted from the validated access token.
 * Controllers receive it as a handler argument; the client never supplies the business id.
 */
public record AuthPrincipal(Long userId, Long businessId, Role role) {
}
