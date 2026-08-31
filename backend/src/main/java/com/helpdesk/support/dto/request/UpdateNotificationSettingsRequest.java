package com.helpdesk.support.dto.request;

import jakarta.validation.constraints.NotNull;

public record UpdateNotificationSettingsRequest(
        @NotNull(message = "notifyAgentOnAssignment is required") Boolean notifyAgentOnAssignment,
        @NotNull(message = "notifyCustomerOnTicketCreated is required") Boolean notifyCustomerOnTicketCreated,
        @NotNull(message = "notifyCustomerOnAgentReply is required") Boolean notifyCustomerOnAgentReply,
        @NotNull(message = "notifyCustomerOnResolved is required") Boolean notifyCustomerOnResolved,
        @NotNull(message = "notifyCustomerOnClosed is required") Boolean notifyCustomerOnClosed,
        @NotNull(message = "notifyReporterOnLinkedReport is required") Boolean notifyReporterOnLinkedReport
) {
}
