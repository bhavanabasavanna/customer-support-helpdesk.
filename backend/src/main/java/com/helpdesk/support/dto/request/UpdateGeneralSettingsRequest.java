package com.helpdesk.support.dto.request;

import jakarta.validation.constraints.NotBlank;

public record UpdateGeneralSettingsRequest(
        @NotBlank(message = "supportDeskName is required") String supportDeskName,
        @NotBlank(message = "organizationName is required") String organizationName,
        String supportEmail,
        @NotBlank(message = "defaultTimezone is required") String defaultTimezone
) {
}
