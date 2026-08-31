package com.helpdesk.support.dto.request;

import com.helpdesk.support.entity.enums.TicketStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(
        @NotNull(message = "status is required") TicketStatus status,
        Long changedByUserId
) {
}
