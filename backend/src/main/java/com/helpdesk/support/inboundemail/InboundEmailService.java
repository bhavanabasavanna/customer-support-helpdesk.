package com.helpdesk.support.inboundemail;

import java.time.Instant;
import java.util.List;

/**
 * Retrieval abstraction so ticket business logic ({@code EmailToTicketService}) never touches
 * Microsoft Graph (or any other mail provider) directly. Only {@code MicrosoftGraphInboundEmailService}
 * knows about Graph. This is also the seam used for local testing: tests exercise
 * {@code EmailToTicketService} directly against {@link InboundEmailMessage} fixtures, or mock
 * this interface, without ever needing a real mailbox or Graph credentials.
 *
 * Implementations must never let a provider outage propagate past {@link #fetchNewMessages()} -
 * returning an empty list on failure is correct; a Graph failure must never touch ticket data.
 */
public interface InboundEmailService {

    /**
     * Returns newly-arrived messages since the last successful call, or an empty list if none
     * are available or the provider is unreachable/unconfigured. Never throws.
     */
    List<InboundEmailMessage> fetchNewMessages();

    /**
     * Marks a message as handled at the provider (e.g. flips it to read) so it isn't returned
     * by {@link #fetchNewMessages()} again. This is a best-effort optimization only - the real
     * duplicate-prevention guarantee comes from EmailToTicketService's own database check, so a
     * failure here must be logged and swallowed, never thrown.
     */
    void markProcessed(InboundEmailMessage message);

    /**
     * Called once per poll, after every message returned by the preceding {@link #fetchNewMessages()}
     * call has been attempted, with the {@code receivedAt} of the newest message in that batch
     * that is fully done (ticketed/appended, or permanently discarded as malformed) and will
     * never be retried - counted contiguously from the start of the batch, so a message still
     * pending retry anywhere in it caps how far this can advance. {@code null} means nothing in
     * this batch is safe to advance past (including an empty batch).
     *
     * A no-op default: only a provider backed by a persisted checkpoint (see
     * GmailInboundEmailService, which uses this to make sure mail that pre-dates monitoring, or
     * that was already handled in an earlier run, is never re-fetched) needs to override this.
     */
    default void advanceCheckpoint(Instant handledThrough) {
    }
}
