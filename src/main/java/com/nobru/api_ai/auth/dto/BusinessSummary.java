package com.nobru.api_ai.auth.dto;

import com.nobru.api_ai.auth.domain.Role;

public record BusinessSummary(Long id, String name, Role role) {
}
