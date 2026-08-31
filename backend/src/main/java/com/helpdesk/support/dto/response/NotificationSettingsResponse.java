package com.helpdesk.support.dto.response;

public record NotificationSettingsResponse(
        boolean notifyAgentOnAssignment,
        boolean notifyCustomerOnTicketCreated,
        boolean notifyCustomerOnAgentReply,
        boolean notifyCustomerOnResolved,
        boolean notifyCustomerOnClosed,
        boolean notifyReporterOnLinkedReport
) {
}
