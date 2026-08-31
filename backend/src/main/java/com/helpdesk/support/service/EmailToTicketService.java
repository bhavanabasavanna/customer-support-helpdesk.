package com.helpdesk.support.service;

import com.helpdesk.support.entity.ProcessedInboundEmail;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.CorrelationMatchType;
import com.helpdesk.support.inboundemail.InboundAttachment;
import com.helpdesk.support.inboundemail.InboundEmailMessage;
import com.helpdesk.support.inboundemail.InboundEmailService;
import com.helpdesk.support.repository.ProcessedInboundEmailRepository;
import com.helpdesk.support.repository.TicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Turns inbound support emails into tickets/comments. Never touches Microsoft Graph directly -
 * only depends on {@link InboundEmailService}, so it's fully testable against
 * {@link InboundEmailMessage} fixtures with no mailbox or Graph credentials at all.
 *
 * <h2>Transaction shape - read before changing</h2>
 * {@link #processMessage} is one atomic unit: dedup check, find-or-create customer, create the
 * ticket (or add a comment to an existing one), and record the {@link ProcessedInboundEmail} row
 * all commit or roll back together. Attachments are deliberately handled OUTSIDE that transaction,
 * by the plain (non-@Transactional) {@link #processNewEmails} loop calling {@link #attachFiles}
 * afterward - not as a nested call from inside processMessage. This isn't a style preference:
 * {@code TicketAttachmentService} is itself {@code @Transactional}, and if it were called from
 * inside processMessage's own transaction, Spring's advice marks the *shared* transaction
 * rollback-only the instant it throws - catching that exception one frame up does not undo the
 * marking, and processMessage's own commit would then fail with UnexpectedRollbackException,
 * losing the ticket and comment over nothing more than an unconfigured Blob Storage account.
 * Calling it from a non-transactional caller instead means every attachment gets its own fresh,
 * independent transaction, so one bad or unreachable attachment can never take the ticket down
 * with it. (This is the same class of propagation pitfall already found and fixed twice in the
 * Phase 6 notification path - see TicketNotificationService's javadoc.)
 *
 * <h2>Checkpoint advancement - read before changing {@link #processNewEmails()}</h2>
 * After attempting every message in a batch, this method calls {@link InboundEmailService#advanceCheckpoint}
 * exactly once, with the {@code receivedAt} of the newest message that is safe to never look at
 * again - counted CONTIGUOUSLY from the start of the (oldest-first) batch. The moment a message
 * is left pending retry (a transient failure, not a permanent/malformed one), the watermark stops
 * advancing right there, even if later messages in the same batch went on to succeed. This is
 * deliberate: a provider with a persisted checkpoint (Gmail) stops re-fetching anything at or
 * before that checkpoint, so advancing past a message still pending retry would mean it is never
 * retried again - silently losing it. Re-attempting a handful of already-succeeded later messages
 * on the next poll instead is safe and cheap, since the existing {@link ProcessedInboundEmailRepository}
 * dedup check below makes that a no-op.
 */
@Service
public class EmailToTicketService {

    private static final Logger log = LoggerFactory.getLogger(EmailToTicketService.class);
    private static final Pattern TICKET_REFERENCE_PATTERN = Pattern.compile("\\[TKT-(\\d+)]");

    private final InboundEmailService inboundEmailService;
    private final TicketRepository ticketRepository;
    private final UserService userService;
    private final ProcessedInboundEmailRepository processedInboundEmailRepository;
    private final TicketService ticketService;
    private final TicketAttachmentService ticketAttachmentService;
    private final EmailSummaryService emailSummaryService;
    private final TicketCorrelationService ticketCorrelationService;
    private final Set<String> sharedSenderAddresses;

    public EmailToTicketService(InboundEmailService inboundEmailService,
                                 TicketRepository ticketRepository,
                                 UserService userService,
                                 ProcessedInboundEmailRepository processedInboundEmailRepository,
                                 TicketService ticketService,
                                 TicketAttachmentService ticketAttachmentService,
                                 EmailSummaryService emailSummaryService,
                                 TicketCorrelationService ticketCorrelationService,
                                 @Value("${app.mail.shared-sender-addresses:messaging-digest-noreply@linkedin.com}")
                                 String sharedSenderAddressesRaw) {
        this.inboundEmailService = inboundEmailService;
        this.ticketRepository = ticketRepository;
        this.userService = userService;
        this.processedInboundEmailRepository = processedInboundEmailRepository;
        this.ticketService = ticketService;
        this.ticketAttachmentService = ticketAttachmentService;
        this.emailSummaryService = emailSummaryService;
        this.ticketCorrelationService = ticketCorrelationService;
        this.sharedSenderAddresses = Arrays.stream(sharedSenderAddressesRaw.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Fetches and processes everything currently available. Deliberately not {@code @Transactional}
     * - see the class javadoc for why that matters for attachment handling. Returns a safe
     * (no message bodies/addresses) summary - see {@link EmailPollResult} - so both the scheduled
     * poller and the manual {@code POST /api/inbound-email/poll} endpoint can report exactly what
     * happened without either one duplicating this counting logic.
     */
    public EmailPollResult processNewEmails() {
        List<InboundEmailMessage> messages;
        try {
            messages = inboundEmailService.fetchNewMessages();
        } catch (Exception e) {
            // InboundEmailService's contract says this never throws - the real Graph
            // implementation already catches everything - but this call is the one place a
            // provider outage could otherwise reach out into ticket processing, so it's
            // defended here too rather than trusting every implementation to honor that.
            log.error("Inbound email provider failed to fetch messages - skipping this poll", e);
            return EmailPollResult.EMPTY;
        }
        int processed = 0;
        int skipped = 0;
        int errors = 0;
        Instant safeCheckpoint = null;
        boolean sawMessagePendingRetry = false;
        for (InboundEmailMessage message : messages) {
            boolean handled;
            try {
                Ticket ticket = processMessage(message);
                if (ticket != null) {
                    attachFiles(ticket.getId(), message.attachments());
                }
                inboundEmailService.markProcessed(message);
                processed++;
                handled = true;
            } catch (MalformedInboundEmailException e) {
                log.warn("Discarding an unprocessable inbound email (Graph id {}): {}",
                        message.providerMessageId(), e.getMessage());
                // Permanently broken input (no sender, no message id) will never succeed on
                // retry, so mark it processed rather than re-fetching and re-failing forever.
                inboundEmailService.markProcessed(message);
                skipped++;
                handled = true;
            } catch (Exception e) {
                log.error("Failed to process inbound email (Graph id {}) - it will be retried on the next poll",
                        message.providerMessageId(), e);
                // Deliberately NOT marked processed: left unread so a transient failure
                // (DB hiccup, unexpected bug) has a chance to self-heal on the next poll.
                errors++;
                handled = false;
            }

            if (handled && !sawMessagePendingRetry && message.receivedAt() != null) {
                safeCheckpoint = message.receivedAt();
            } else if (!handled) {
                sawMessagePendingRetry = true;
            }
        }
        inboundEmailService.advanceCheckpoint(safeCheckpoint);
        return new EmailPollResult(messages.size(), processed, skipped, errors);
    }

    /**
     * The atomic core: dedup, resolve customer, create-or-append, record the processed-email
     * row. Returns the ticket the message was filed under, or {@code null} if this exact message
     * was already processed (idempotent no-op). Public so tests can drive it directly with
     * fixtures, without a real or mocked {@link InboundEmailService}.
     *
     * @throws MalformedInboundEmailException if the message is missing data required to process
     *         it at all (no sender address, no message id) - the caller should not retry these.
     */
    @Transactional
    public Ticket processMessage(InboundEmailMessage message) {
        String fromEmail = normalize(message.fromEmail());
        if (fromEmail == null || !fromEmail.contains("@")) {
            throw new MalformedInboundEmailException("missing or invalid sender address");
        }
        String internetMessageId = blankToNull(message.internetMessageId());
        String providerMessageId = blankToNull(message.providerMessageId());
        if (providerMessageId == null) {
            throw new MalformedInboundEmailException("missing provider message id");
        }

        boolean alreadyProcessed = (internetMessageId != null && processedInboundEmailRepository.existsByInternetMessageId(internetMessageId))
                || processedInboundEmailRepository.existsByProviderMessageId(providerMessageId);
        if (alreadyProcessed) {
            log.debug("Skipping already-processed inbound email (Graph id {})", providerMessageId);
            return null;
        }

        Ticket targetTicket = findTargetTicket(message, fromEmail);
        User customer = userService.findOrCreateCustomer(fromEmail, message.fromName());
        String senderDisplayName = resolveSenderDisplayName(fromEmail, message.fromName());

        Ticket ticket;
        if (targetTicket != null) {
            // SCENARIO A (same Gmail thread) - highest confidence, decided entirely upstream by
            // findTargetTicket. Always a reply on the same ticket; correlation is never consulted.
            ticket = targetTicket;
            String content = blankToPlaceholder(message.body(), "(no message body)");
            ticketService.recordInboundEmailMessage(ticket.getId(), customer, content, providerMessageId,
                    message.conversationId(), senderDisplayName);
        } else {
            // SCENARIO B (different/no thread) - this message would otherwise become a brand-new
            // ticket. Clean+summarize first (both for the ticket's own description and so
            // correlation compares against normalized text, not raw boilerplate-laden bodies),
            // then check whether it's actually the same underlying issue as a recently-active
            // ticket before deciding to create anything.
            String subject = blankToPlaceholder(message.subject(), "(no subject)");
            String rawBody = blankToPlaceholder(message.body(), "(no message body)");
            String summary = emailSummaryService.summarize(subject, rawBody);

            CorrelationResult correlation = ticketCorrelationService.correlate(subject, summary);
            ticketCorrelationService.recordDecision(providerMessageId, correlation);

            if (correlation.matchType() == CorrelationMatchType.SAME_BUSINESS_ISSUE) {
                ticket = ticketService.linkAdditionalReporter(correlation.matchedTicketId(), customer, rawBody,
                        providerMessageId, message.conversationId(), senderDisplayName);
                log.info("Inbound email from {} correlated to existing ticket {} (confidence {}) - linked instead of creating a new ticket",
                        fromEmail, ticket.getTicketNumber(), correlation.confidence());
            } else {
                Long possibleDuplicateOfTicketId = correlation.matchType() == CorrelationMatchType.POSSIBLE_DUPLICATE
                        ? correlation.matchedTicketId() : null;
                ticket = ticketService.createTicketFromEmail(customer, subject, summary, rawBody, providerMessageId,
                        message.conversationId(), possibleDuplicateOfTicketId, senderDisplayName);
            }
        }

        ProcessedInboundEmail record = new ProcessedInboundEmail();
        record.setTicket(ticketRepository.getReferenceById(ticket.getId()));
        record.setInternetMessageId(internetMessageId);
        record.setProviderMessageId(providerMessageId);
        record.setConversationId(message.conversationId());
        record.setFromEmail(fromEmail);
        processedInboundEmailRepository.save(record);

        return ticket;
    }

    /**
     * Decides which existing ticket (if any) this message belongs to. Reliable metadata first:
     * Graph's own conversationId, recorded on the ticket when it was first created, groups a
     * real reply thread regardless of subject edits and can't be forged by a third party. Only
     * if that's unavailable does it fall back to the human-readable [TKT-000123] reference in
     * the subject - and even then, only trusts it if the sender's address matches that ticket's
     * actual customer, specifically to block someone emailing in with another customer's ticket
     * number in the subject line and having their message spliced into a stranger's thread.
     */
    private Ticket findTargetTicket(InboundEmailMessage message, String fromEmail) {
        String conversationId = blankToNull(message.conversationId());
        if (conversationId != null) {
            Optional<Ticket> byConversation = ticketRepository.findByGraphConversationId(conversationId);
            if (byConversation.isPresent()) {
                return byConversation.get();
            }
        }

        String ticketNumber = extractTicketReference(message.subject());
        if (ticketNumber == null) {
            return null;
        }
        Optional<Ticket> byNumber = ticketRepository.findByTicketNumber(ticketNumber);
        if (byNumber.isEmpty()) {
            log.warn("Inbound email from {} referenced unknown ticket {} in its subject - filing as a new ticket instead",
                    fromEmail, ticketNumber);
            return null;
        }
        if (!byNumber.get().getCustomer().getEmail().equalsIgnoreCase(fromEmail)) {
            log.warn("Inbound email from {} referenced {} in its subject but that ticket belongs to a different "
                    + "customer - filing as a new ticket instead of trusting the subject reference", fromEmail, ticketNumber);
            return null;
        }
        return byNumber.get();
    }

    /**
     * The per-message sender identity to preserve on the {@link com.helpdesk.support.entity.TicketComment}
     * this email produces - see {@code TicketService#createTicketFromEmail}'s javadoc for why this
     * exists independently of {@code customer} (a {@link User}). For a normal, unique sender
     * address, {@code customer}'s own name already reflects this exact person - nothing extra is
     * needed here, and this returns null so rendering falls back to it unchanged.
     *
     * <p>For a known shared/generic address (see {@code app.mail.shared-sender-addresses}, e.g.
     * LinkedIn's messaging-digest-noreply mailbox, where every real member's notification email
     * shares one address and therefore one {@code customer} row), {@code fromName} - the display
     * name parsed straight off THIS email's own From header, e.g. "Karthik Kumar via LinkedIn" -
     * is what actually identifies the real person, so it's captured here rather than trusting
     * {@code customer.getName()}, which may belong to whichever different person's message first
     * created that shared row. If even that's missing, a graceful, honest fallback is used - never
     * inventing a name and never reusing another message's.
     */
    private String resolveSenderDisplayName(String fromEmail, String fromNameFromHeader) {
        String fromName = blankToNull(fromNameFromHeader);
        if (fromName != null) {
            return fromName.trim();
        }
        if (sharedSenderAddresses.contains(fromEmail)) {
            return "Unknown reporter via LinkedIn";
        }
        return null;
    }

    private String extractTicketReference(String subject) {
        if (subject == null) {
            return null;
        }
        Matcher matcher = TICKET_REFERENCE_PATTERN.matcher(subject);
        return matcher.find() ? "TKT-" + matcher.group(1) : null;
    }

    /**
     * Not @Transactional - see the class javadoc. Each attachment gets its own independent
     * transaction (via TicketAttachmentService's own @Transactional, started fresh since this
     * caller has no ambient one), so a Blob Storage failure on one attachment can never affect
     * the ticket, the comment, or any sibling attachment.
     */
    private void attachFiles(Long ticketId, List<InboundAttachment> attachments) {
        for (InboundAttachment attachment : attachments) {
            String fileName = blankToPlaceholder(attachment.fileName(), "attachment");
            try {
                ticketAttachmentService.attachFromBytes(ticketId, fileName, attachment.contentType(), attachment.contentBytes(), null);
            } catch (Exception e) {
                log.warn("Could not save inbound attachment '{}' for ticket {} - the ticket and its message are "
                        + "unaffected: {}", fileName, ticketId, e.getMessage());
            }
        }
    }

    private String normalize(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value;
    }

    private String blankToPlaceholder(String value, String placeholder) {
        return (value == null || value.isBlank()) ? placeholder : value;
    }

    // Package-private (not private) specifically so tests can assert on this type directly.
    static final class MalformedInboundEmailException extends RuntimeException {
        MalformedInboundEmailException(String message) {
            super(message);
        }
    }
}
