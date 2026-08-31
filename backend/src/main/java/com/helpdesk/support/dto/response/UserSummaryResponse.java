package com.helpdesk.support.dto.response;

import com.helpdesk.support.entity.enums.Role;

public record UserSummaryResponse(
        Long id,
        String name,
        String email,
        Role role
) {
}
