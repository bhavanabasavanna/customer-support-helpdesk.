package com.helpdesk.support.service;

/**
 * Published by TicketService inside its own transaction, handled only after that transaction
 * commits (see TicketAutoAssignmentEventListener and TicketService.applyAutoAssignmentAfterCommit
 * for why) - same pattern as TicketNotificationEvent.
 */
public record TicketAutoAssignmentEvent(Long ticketId) {
}
