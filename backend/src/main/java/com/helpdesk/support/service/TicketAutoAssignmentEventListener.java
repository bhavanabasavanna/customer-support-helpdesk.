package com.helpdesk.support.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges "a ticket was just created" to "try to auto-assign it" - deliberately AFTER_COMMIT,
 * for the same reason TicketNotificationEventListener is: see
 * TicketService.applyAutoAssignmentAfterCommit's javadoc.
 */
@Component
public class TicketAutoAssignmentEventListener {

    private final TicketService ticketService;

    public TicketAutoAssignmentEventListener(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTicketCreated(TicketAutoAssignmentEvent event) {
        ticketService.applyAutoAssignmentAfterCommit(event.ticketId());
    }
}
