package com.helpdesk.support.service;

import com.helpdesk.support.email.EmailContent;
import com.helpdesk.support.email.EmailService;
import com.helpdesk.support.entity.EmailLog;
import com.helpdesk.support.entity.enums.EmailStatus;
import com.helpdesk.support.repository.EmailLogRepository;
import com.helpdesk.support.repository.TicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Sends ticket notification emails and unconditionally records the attempt in
 * {@code email_log}. Every exception is caught here - this method must never throw, since
 * a Graph outage must never roll back or fail an otherwise-successful ticket operation.
 *
 * Only ever called from {@link TicketNotificationEventListener}, itself invoked AFTER_COMMIT
 * of the ticket's own transaction - so by the time this runs, the ticket is already durably
 * committed and visible to a brand new transaction. REQUIRES_NEW is required here, not just
 * a nice-to-have: an afterCommit callback still runs with the just-finished transaction's
 * synchronization context bound to the thread, and a plain @Transactional would silently
 * "join" that already-completed transaction rather than starting a fresh one - the insert
 * gets queued but nothing ever triggers its flush/commit, so it's silently dropped. Verified
 * by testing: without REQUIRES_NEW, emailLogRepository.save() returned an entity with a null
 * id and no row was ever persisted, despite no exception being thrown anywhere.
 *
 * Callers must resolve the ticket's associations (customer/assignedAgent) and build the
 * {@link EmailContent} themselves, using the ticket instance from their own live transaction,
 * before publishing the event - this method only takes a ticket id for the FK reference.
 */
@Service
public class TicketNotificationService {

    private static final Logger log = LoggerFactory.getLogger(TicketNotificationService.class);
    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;

    private final EmailService emailService;
    private final EmailLogRepository emailLogRepository;
    private final TicketRepository ticketRepository;

    public TicketNotificationService(EmailService emailService,
                                      EmailLogRepository emailLogRepository,
                                      TicketRepository ticketRepository) {
        this.emailService = emailService;
        this.emailLogRepository = emailLogRepository;
        this.ticketRepository = ticketRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notify(Long ticketId, String recipientEmail, EmailContent content) {
        try {
            EmailLog emailLog = new EmailLog();
            emailLog.setTicket(ticketRepository.getReferenceById(ticketId));
            emailLog.setRecipientEmail(recipientEmail);
            emailLog.setSubject(content.subject());
            emailLog.setBody(content.htmlBody());
            emailLog.setStatus(EmailStatus.PENDING);

            try {
                emailService.send(recipientEmail, content.subject(), content.htmlBody());
                emailLog.setStatus(EmailStatus.SENT);
                emailLog.setSentAt(Instant.now());
            } catch (Exception sendFailure) {
                emailLog.setStatus(EmailStatus.FAILED);
                emailLog.setErrorMessage(truncate(sendFailure.getMessage()));
                log.warn("Email notification failed for ticket {} to {}: {}",
                        ticketId, recipientEmail, sendFailure.getMessage());
            }

            emailLogRepository.save(emailLog);
        } catch (Exception unexpected) {
            log.error("Unexpected error while recording an email notification attempt for ticket {}", ticketId, unexpected);
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return "Unknown error";
        }
        return message.length() > MAX_ERROR_MESSAGE_LENGTH ? message.substring(0, MAX_ERROR_MESSAGE_LENGTH) : message;
    }
}
