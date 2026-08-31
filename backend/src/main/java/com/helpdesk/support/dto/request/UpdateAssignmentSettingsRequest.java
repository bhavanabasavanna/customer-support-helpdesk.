package com.helpdesk.support.dto.request;

import com.helpdesk.support.entity.enums.AssignmentMode;
import jakarta.validation.constraints.NotNull;

public record UpdateAssignmentSettingsRequest(
        @NotNull(message = "mode is required") AssignmentMode mode
) {
}
