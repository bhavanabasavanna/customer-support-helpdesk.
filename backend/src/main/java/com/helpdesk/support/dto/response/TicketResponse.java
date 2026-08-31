package com.helpdesk.support.dto.response;

import com.helpdesk.support.entity.enums.TicketPriority;
import com.helpdesk.support.entity.enums.TicketSource;
import com.helpdesk.support.entity.enums.TicketStatus;

import java.time.Instant;
import java.util.List;

public record TicketResponse(
        Long id,
        String ticketNumber,
        String subject,
        String description,
        UserSummaryResponse customer,
        UserSummaryResponse assignedAgent,
        String category,
        TicketPriority priority,
        TicketStatus status,
        TicketSource source,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt,
        int additionalReporterCount,
        List<ReporterSummaryResponse> additionalReporters,
        Long possibleDuplicateOfTicketId,
        String possibleDuplicateOfTicketNumber,
        boolean isRead
) {
}
