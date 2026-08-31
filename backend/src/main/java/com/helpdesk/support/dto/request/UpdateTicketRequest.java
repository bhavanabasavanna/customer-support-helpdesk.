package com.helpdesk.support.dto.request;

import com.helpdesk.support.entity.enums.TicketPriority;
import com.helpdesk.support.entity.enums.TicketStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateTicketRequest(
        @NotBlank(message = "subject is required") String subject,
        @NotBlank(message = "description is required") String description,
        String category,
        @NotNull(message = "priority is required") TicketPriority priority,
        @NotNull(message = "status is required") TicketStatus status,
        Long assignedAgentId
) {
}
