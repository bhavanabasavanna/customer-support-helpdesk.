package com.helpdesk.support.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges "a ticket operation just happened" to "try to send its notification email" -
 * deliberately AFTER_COMMIT, so the ticket's own transaction has already durably succeeded
 * before any notification code runs at all. That's what guarantees a problem in the
 * notification path (Graph down, or even a failure while writing email_log itself) can
 * never roll back or fail the ticket operation that triggered it - by the time this runs,
 * there is nothing left for it to roll back.
 */
@Component
public class TicketNotificationEventListener {

    private final TicketNotificationService notificationService;

    public TicketNotificationEventListener(TicketNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTicketNotification(TicketNotificationEvent event) {
        notificationService.notify(event.ticketId(), event.recipientEmail(), event.content());
    }
}
