package com.helpdesk.support.dto.response;

import com.helpdesk.support.entity.enums.MessageDirection;
import com.helpdesk.support.entity.enums.MessageType;

import java.time.Instant;

public record CommentResponse(
        Long id,
        UserSummaryResponse author,
        String message,
        boolean isInternal,
        MessageDirection direction,
        MessageType messageType,
        Instant createdAt
) {
}
