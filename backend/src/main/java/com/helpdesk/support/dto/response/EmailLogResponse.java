package com.helpdesk.support.dto.response;

import com.helpdesk.support.entity.enums.EmailStatus;

import java.time.Instant;

public record EmailLogResponse(
        Long id,
        String recipientEmail,
        String subject,
        EmailStatus status,
        String errorMessage,
        Instant createdAt,
        Instant sentAt
) {
}
