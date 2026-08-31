package com.helpdesk.support.auth;

import com.helpdesk.support.entity.enums.Role;

/**
 * The authenticated caller, resolved once per request by {@link JwtAuthFilter} and made
 * available via {@link CurrentUserContext}. Never persisted - this is a request-scoped view of
 * a {@code User} row, not the entity itself.
 */
public record CurrentUser(Long id, String name, String email, Role role) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
