package com.helpdesk.support.dto.request;

import jakarta.validation.constraints.NotNull;

public record UpdateReadStatusRequest(
        @NotNull(message = "read is required") Boolean read
) {
}
