package com.helpdesk.support.auth;

import com.helpdesk.support.exception.ForbiddenException;

/**
 * Thread-local holder for the current request's authenticated user. Set by {@link JwtAuthFilter}
 * at the start of every authenticated request and cleared in its {@code finally} block - never
 * leaks between requests on a pooled Tomcat thread.
 *
 * There's no Spring Security SecurityContext in this app (see JwtAuthFilter's javadoc for why);
 * this is the equivalent, minimal, purpose-built stand-in.
 */
public final class CurrentUserContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private CurrentUserContext() {
    }

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    /**
     * @throws IllegalStateException if called outside an authenticated request - a programming
     *         error (this method is only ever called from code reachable behind JwtAuthFilter),
     *         not a client-facing condition.
     */
    public static CurrentUser require() {
        CurrentUser user = HOLDER.get();
        if (user == null) {
            throw new IllegalStateException("No authenticated user in context");
        }
        return user;
    }

    /**
     * @throws ForbiddenException if the current user exists but isn't an ADMIN.
     */
    public static CurrentUser requireAdmin() {
        CurrentUser user = require();
        if (!user.isAdmin()) {
            throw new ForbiddenException("This action requires administrator access");
        }
        return user;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
