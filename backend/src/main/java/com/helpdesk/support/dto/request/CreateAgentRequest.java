package com.helpdesk.support.dto.request;

import com.helpdesk.support.entity.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * No password field, deliberately - agent accounts are created via invitation now (see
 * AgentService.createAgent / InvitationService): the admin never sees or sets the agent's
 * password, it's chosen by the agent themselves when they redeem the emailed invitation link.
 */
public record CreateAgentRequest(
        @NotBlank(message = "name is required") String name,
        @NotBlank(message = "email is required") @Email(message = "email must be a valid address") String email,
        @NotNull(message = "role is required") Role role
) {
}
