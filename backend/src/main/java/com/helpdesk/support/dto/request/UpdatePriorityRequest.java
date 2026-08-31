package com.helpdesk.support.dto.request;

import com.helpdesk.support.entity.enums.TicketPriority;
import jakarta.validation.constraints.NotNull;

public record UpdatePriorityRequest(
        @NotNull(message = "priority is required") TicketPriority priority,
        Long changedByUserId
) {
}
