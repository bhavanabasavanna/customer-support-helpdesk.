package com.helpdesk.support.dto.response;

import java.time.Instant;

public record TicketHistoryResponse(
        Long id,
        String fieldChanged,
        String oldValue,
        String newValue,
        UserSummaryResponse changedBy,
        Instant changedAt
) {
}
