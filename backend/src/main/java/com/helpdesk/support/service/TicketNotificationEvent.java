package com.helpdesk.support.service;

import com.helpdesk.support.email.EmailContent;

/**
 * Published by TicketService inside its own transaction, handled only after that
 * transaction commits (see TicketNotificationEventListener) - see that listener for why.
 */
public record TicketNotificationEvent(Long ticketId, String recipientEmail, EmailContent content) {
}
