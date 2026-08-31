package com.helpdesk.support.dto.response;

public record LoginResponse(String token, UserSummaryResponse user) {
}
