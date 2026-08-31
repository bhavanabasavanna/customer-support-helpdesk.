package com.helpdesk.support.dto.response;

public record GeneralSettingsResponse(
        String supportDeskName,
        String organizationName,
        String supportEmail,
        String defaultTimezone
) {
}
