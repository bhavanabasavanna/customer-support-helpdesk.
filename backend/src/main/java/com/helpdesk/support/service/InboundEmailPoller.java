package com.helpdesk.support.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The only scheduled entry point into inbound email processing. Runs on a fixed delay
 * (configurable via MAIL_POLL_INTERVAL_MS, default 60s) rather than a provider push/webhook
 * notification - see docs/inbound-email.md for why polling is the right choice for this stage,
 * and how this would be swapped for a webhook later without touching EmailToTicketService at all.
 *
 * Wrapped in its own try/catch as a last line of defense: EmailToTicketService.processNewEmails
 * already isolates per-message failures, but if something still escapes (a bug, an unexpected
 * runtime error), it must never crash the scheduler thread or take down the application - it
 * just gets logged and tried again on the next tick.
 */
@Component
public class InboundEmailPoller {

    private static final Logger log = LoggerFactory.getLogger(InboundEmailPoller.class);

    private final EmailToTicketService emailToTicketService;

    public InboundEmailPoller(EmailToTicketService emailToTicketService) {
        this.emailToTicketService = emailToTicketService;
    }

    @Scheduled(
            initialDelayString = "${app.mail.poll-interval-ms:60000}",
            fixedDelayString = "${app.mail.poll-interval-ms:60000}")
    public void poll() {
        log.debug("Inbound email poll started.");
        try {
            EmailPollResult result = emailToTicketService.processNewEmails();
            if (result.discovered() == 0) {
                log.info("Inbound email poll completed: 0 new messages.");
            } else {
                log.info("Inbound email poll completed: {} message(s) discovered, {} skipped, {} processed, {} error(s).",
                        result.discovered(), result.skipped(), result.processed(), result.errors());
            }
        } catch (Exception e) {
            log.error("Inbound email poll failed unexpectedly - will retry on the next tick", e);
        }
    }
}
