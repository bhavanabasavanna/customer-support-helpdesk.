package com.helpdesk.support.dto.response;

/**
 * Safe-to-expose preview of a pending invitation, returned to an unauthenticated caller (the
 * invitee has no account/session yet) - deliberately carries only {@code name}/{@code email} for
 * the Accept-Invite page's greeting, never the numeric user id. {@code reason} is one of
 * "invalid" | "expired" | "used", populated only when {@code valid} is false.
 */
public record InvitationValidationResponse(
        boolean valid,
        String name,
        String email,
        String reason
) {
    public static InvitationValidationResponse invalid(String reason) {
        return new InvitationValidationResponse(false, null, null, reason);
    }

    public static InvitationValidationResponse valid(String name, String email) {
        return new InvitationValidationResponse(true, name, email, null);
    }
}
