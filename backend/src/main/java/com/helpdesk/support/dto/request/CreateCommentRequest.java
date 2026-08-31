package com.helpdesk.support.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateCommentRequest(
        @NotNull(message = "authorId is required") Long authorId,
        @NotBlank(message = "message is required") String message,
        boolean isInternal
) {
}
