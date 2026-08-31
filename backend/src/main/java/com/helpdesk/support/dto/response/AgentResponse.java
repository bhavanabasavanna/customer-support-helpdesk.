package com.helpdesk.support.dto.response;

import com.helpdesk.support.entity.enums.AgentStatus;
import com.helpdesk.support.entity.enums.Role;

import java.time.Instant;

public record AgentResponse(
        Long id,
        String name,
        String email,
        Role role,
        boolean active,
        AgentStatus status,
        long openTicketCount,
        Instant createdAt
) {
}
