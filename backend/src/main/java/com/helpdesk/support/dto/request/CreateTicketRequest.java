package com.helpdesk.support.dto.request;

import com.helpdesk.support.entity.enums.TicketPriority;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateTicketRequest(
        @NotBlank(message = "subject is required") String subject,
        @NotBlank(message = "description is required") String description,
        @NotBlank(message = "requesterEmail is required") @Email(message = "requesterEmail must be a valid address") String requesterEmail,
        String requesterName,
        Long assignedAgentId,
        String category,
        @NotNull(message = "priority is required") TicketPriority priority
) {
}
