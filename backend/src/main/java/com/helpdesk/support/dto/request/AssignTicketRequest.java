package com.helpdesk.support.dto.request;

import jakarta.validation.constraints.NotNull;

public record AssignTicketRequest(
        @NotNull(message = "assignedAgentId is required") Long assignedAgentId,
        Long changedByUserId
) {
}
