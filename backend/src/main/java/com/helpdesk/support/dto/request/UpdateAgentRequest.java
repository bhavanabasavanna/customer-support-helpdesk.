package com.helpdesk.support.dto.request;

import com.helpdesk.support.entity.enums.Role;

/**
 * Every field optional/PATCH-style: only non-null (and, for strings, non-blank) fields are
 * applied. {@code password} is only rehashed when provided - this is also how an admin resets
 * another agent's password.
 */
public record UpdateAgentRequest(
        String name,
        String email,
        Role role,
        Boolean active,
        String password
) {
}
