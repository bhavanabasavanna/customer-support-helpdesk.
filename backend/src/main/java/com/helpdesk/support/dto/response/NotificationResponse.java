package com.helpdesk.support.dto.response;

import com.helpdesk.support.entity.enums.NotificationType;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String message,
        Long ticketId,
        String ticketNumber,
        boolean isRead,
        Instant createdAt
) {
}
