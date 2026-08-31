package com.helpdesk.support.dto.response;

import java.time.Instant;

public record AttachmentResponse(
        Long id,
        String fileName,
        String contentType,
        long fileSize,
        UserSummaryResponse uploadedBy,
        Instant createdAt
) {
}
