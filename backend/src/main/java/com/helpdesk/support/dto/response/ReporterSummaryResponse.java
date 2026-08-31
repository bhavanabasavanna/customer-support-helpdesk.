package com.helpdesk.support.dto.response;

import java.time.Instant;

public record ReporterSummaryResponse(
        Long id,
        String name,
        String email,
        Instant reportedAt
) {
}
