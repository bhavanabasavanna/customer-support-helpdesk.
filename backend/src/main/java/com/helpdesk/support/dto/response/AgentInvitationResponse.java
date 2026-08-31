package com.helpdesk.support.dto.response;

/**
 * Returned by both "create agent" and "resend invite" - the agent row itself, plus whether the
 * invitation email actually went out just now. {@code invitationEmailSent = false} means the
 * agent account was still created/updated successfully (see AgentService's javadoc on why a mail
 * outage must never roll that back) - the frontend must surface {@code emailError} rather than
 * claim success, and the admin can retry via "Resend Invite".
 */
public record AgentInvitationResponse(
        AgentResponse agent,
        boolean invitationEmailSent,
        String emailError
) {
}
