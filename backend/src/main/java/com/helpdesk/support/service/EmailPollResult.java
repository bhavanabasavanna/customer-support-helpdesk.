package com.helpdesk.support.service;

/**
 * Safe summary of one {@link EmailToTicketService#processNewEmails()} run - never carries a
 * message body, sender address, or subject, so it's safe to return directly from
 * {@code POST /api/inbound-email/poll} or log at INFO without a redaction pass.
 *
 * @param discovered messages returned by the provider for this poll
 * @param processed  messages fully handled - ticketed, appended as a comment, or an idempotent
 *                    already-processed no-op
 * @param skipped    messages permanently discarded as malformed (missing sender/id) - will never
 *                    be retried
 * @param errors     messages left pending retry after a transient failure (e.g. a DB hiccup)
 */
public record EmailPollResult(int discovered, int processed, int skipped, int errors) {

    public static final EmailPollResult EMPTY = new EmailPollResult(0, 0, 0, 0);
}
