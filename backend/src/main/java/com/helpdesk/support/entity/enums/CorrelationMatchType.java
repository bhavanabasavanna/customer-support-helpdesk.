package com.helpdesk.support.entity.enums;

/**
 * Outcome of a same-issue correlation decision (see {@code TicketCorrelationService}).
 * {@code SAME_THREAD} is produced upstream by {@code EmailToTicketService.findTargetTicket}
 * (Gmail conversationId / ticket-number-in-subject matching) and never by
 * {@code TicketCorrelationService} itself - it is kept here so every correlation-related
 * decision, wherever it is made, can be represented and logged with the same vocabulary.
 */
public enum CorrelationMatchType {
    SAME_THREAD,
    SAME_BUSINESS_ISSUE,
    POSSIBLE_DUPLICATE,
    NO_MATCH
}
