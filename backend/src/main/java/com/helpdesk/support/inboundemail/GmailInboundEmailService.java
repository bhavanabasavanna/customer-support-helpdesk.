package com.helpdesk.support.inboundemail;

import com.helpdesk.support.config.AttachmentProperties;
import com.helpdesk.support.config.GmailProperties;
import com.helpdesk.support.google.GmailAuthenticator;
import com.helpdesk.support.lib.HtmlToPlainText;
import com.helpdesk.support.service.MailPollStateService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The only class that reads mail via the Gmail API. Polls the configured support mailbox's
 * Inbox for unread messages (scopes {@code gmail.modify} + {@code gmail.send}, OAuth
 * refresh-token authentication via {@link GmailAuthenticator}) and normalizes each one into an
 * {@link InboundEmailMessage} with a plain-text body - HTML is converted to text here, before the
 * message ever leaves this class, so nothing downstream can render raw inbound HTML. Mirrors
 * {@code MicrosoftGraphInboundEmailService} method-for-method.
 *
 * Attachments are screened by size and content type (against the same {@link AttachmentProperties}
 * allow-list used for manual uploads and Graph inbound mail) using the size/MIME type Gmail
 * already includes on the message payload, before downloading full content, so an oversized or
 * disallowed attachment's bytes are never pulled over the wire in the first place.
 *
 * Loop protection: a message is skipped (never becomes a ticket) if its sender is the configured
 * support mailbox itself, or if it carries an {@code Auto-Submitted} header other than "no"
 * (best-effort autoreply/bounce detection).
 *
 * <h2>Baseline/checkpoint - read before changing</h2>
 * Gmail has no "only mail received after monitoring started" query, and this mailbox is a normal
 * personal inbox that already has mail in it (and may have old unread mail sitting in it) before
 * this service ever runs. Without a checkpoint, the very first poll would treat every one of
 * those pre-existing messages as "new" and turn each into a ticket. To prevent that, the very
 * first time this (provider, mailbox) is polled - detected by {@link MailPollStateService#getCheckpoint}
 * returning empty - this class establishes a baseline (the {@code receivedAt} of whatever is
 * currently the newest message in the inbox, or now if the inbox is empty), persists it via
 * {@link MailPollStateService#initializeCheckpoint}, and returns zero messages for that poll.
 * Every later poll only fetches (and, defensively, only returns - see the {@code isAfter} check
 * in {@link #fetchNewMessages()}) messages strictly newer than the persisted checkpoint,
 * regardless of their read/unread state. The checkpoint itself is only advanced by
 * {@link #advanceCheckpoint}, called by EmailToTicketService once a poll's batch has been
 * attempted - see that class's javadoc for why it stops at the first message still pending retry
 * rather than jumping to the newest message in the batch.
 *
 * The default active provider ({@code app.mail.provider=GMAIL}, or unset). Never throws: every
 * public method degrades to an empty result (or a logged no-op) on any failure - a Gmail outage
 * must never affect ticket data.
 */
@Service
@ConditionalOnProperty(prefix = "app.mail", name = "provider", havingValue = "GMAIL", matchIfMissing = true)
public class GmailInboundEmailService implements InboundEmailService {

    private static final Logger log = LoggerFactory.getLogger(GmailInboundEmailService.class);
    private static final int MAX_MESSAGES_PER_POLL = 25;
    private static final String PROVIDER_KEY = "GMAIL";
    private static final Pattern FROM_HEADER_PATTERN = Pattern.compile("^(.*?)<([^>]+)>\\s*$");

    private final GmailProperties properties;
    private final GmailAuthenticator authenticator;
    private final AttachmentProperties attachmentProperties;
    private final RestClient restClient;
    private final MailPollStateService mailPollStateService;

    public GmailInboundEmailService(GmailProperties properties,
                                     GmailAuthenticator authenticator,
                                     AttachmentProperties attachmentProperties,
                                     RestClient.Builder restClientBuilder,
                                     MailPollStateService mailPollStateService) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.attachmentProperties = attachmentProperties;
        this.restClient = restClientBuilder.build();
        this.mailPollStateService = mailPollStateService;
    }

    @PostConstruct
    void init() {
        if (!properties.isConfigured()) {
            log.warn("Gmail email is not configured (GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET / "
                    + "GOOGLE_REFRESH_TOKEN / SUPPORT_MAILBOX) - inbound email polling will find nothing "
                    + "until configured. The rest of the application is unaffected.");
        }
    }

    @Override
    public List<InboundEmailMessage> fetchNewMessages() {
        if (!authenticator.isConfigured()) {
            return List.of();
        }
        String mailbox = properties.getSupportMailbox();
        try {
            String token = authenticator.acquireAccessToken();

            Optional<Instant> checkpoint = mailPollStateService.getCheckpoint(PROVIDER_KEY, mailbox);
            if (checkpoint.isEmpty()) {
                Instant baseline = determineBaseline(token);
                mailPollStateService.initializeCheckpoint(PROVIDER_KEY, mailbox, baseline);
                log.info("Gmail inbound polling baseline established at {} for {} - mail already in the inbox "
                        + "at or before this point will not become tickets; only mail received after it will",
                        baseline, mailbox);
                return List.of();
            }
            Instant since = checkpoint.get();

            // Gmail's `after:` search operator takes whole Unix seconds, not milliseconds - the
            // isAfter(since) check below (millisecond precision) is what actually enforces the
            // checkpoint; this query param is just a server-side filter to avoid re-fetching a
            // mailbox's entire history every poll.
            GmailMessageListResponse listResponse = restClient.get()
                    .uri("https://gmail.googleapis.com/gmail/v1/users/me/messages?q={q}&maxResults={max}",
                            "in:inbox after:" + since.getEpochSecond(), MAX_MESSAGES_PER_POLL)
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(GmailMessageListResponse.class);

            if (listResponse == null || listResponse.messages() == null) {
                return List.of();
            }

            List<InboundEmailMessage> messages = new ArrayList<>();
            for (GmailMessageListEntry entry : listResponse.messages()) {
                try {
                    GmailMessage full = fetchFullMessage(entry.id(), token);
                    InboundEmailMessage message = toInboundMessage(full, token);
                    if (message != null && message.receivedAt().isAfter(since)) {
                        messages.add(message);
                    }
                } catch (Exception e) {
                    log.warn("Skipping a malformed inbound message (Gmail id {}): {}", entry.id(), safeMessage(e));
                }
            }
            // Gmail returns newest-first; EmailToTicketService needs oldest-first so a transient
            // failure partway through a batch caps checkpoint advancement at the right message
            // instead of an arbitrary one - see advanceCheckpoint and EmailToTicketService's javadoc.
            messages.sort(Comparator.comparing(InboundEmailMessage::receivedAt));
            return messages;
        } catch (Exception e) {
            log.warn("Failed to fetch inbound email from Gmail - will retry on the next poll: {}", safeMessage(e));
            return List.of();
        }
    }

    @Override
    public void markProcessed(InboundEmailMessage message) {
        if (!authenticator.isConfigured()) {
            return;
        }
        try {
            String token = authenticator.acquireAccessToken();
            restClient.post()
                    .uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}/modify", message.providerMessageId())
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("removeLabelIds", List.of("UNREAD")))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Failed to mark inbound message {} as read in Gmail - it may be re-fetched next poll, "
                    + "but the persisted checkpoint and the database-level duplicate check together mean it "
                    + "will not be turned into a second ticket: {}",
                    message.providerMessageId(), safeMessage(e));
        }
    }

    @Override
    public void advanceCheckpoint(Instant handledThrough) {
        if (handledThrough == null) {
            return;
        }
        mailPollStateService.advanceCheckpoint(PROVIDER_KEY, properties.getSupportMailbox(), handledThrough);
    }

    /**
     * Baseline for a mailbox being monitored for the first time: the receivedAt of whatever is
     * currently the newest message in the inbox, so everything already there (read or unread) is
     * treated as historical. Falls back to "now" if the inbox is empty or this lookup fails for
     * any reason - worst case, a message that arrives in that narrow window is picked up on the
     * very next poll instead of this one, never the other way around.
     */
    private Instant determineBaseline(String token) {
        try {
            GmailMessageListResponse listResponse = restClient.get()
                    .uri("https://gmail.googleapis.com/gmail/v1/users/me/messages?q={q}&maxResults=1", "in:inbox")
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(GmailMessageListResponse.class);
            if (listResponse != null && listResponse.messages() != null && !listResponse.messages().isEmpty()) {
                GmailMessage newest = fetchFullMessage(listResponse.messages().get(0).id(), token);
                return parseInternalDate(newest.internalDate());
            }
        } catch (Exception e) {
            log.warn("Could not inspect the Gmail inbox to establish a polling baseline - falling back to the "
                    + "current time: {}", safeMessage(e));
        }
        return Instant.now();
    }

    private GmailMessage fetchFullMessage(String messageId, String token) {
        return restClient.get()
                .uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}?format=full", messageId)
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .body(GmailMessage.class);
    }

    /** Returns null (not an exception) for a message that should be silently skipped, not processed. */
    private InboundEmailMessage toInboundMessage(GmailMessage raw, String token) {
        if (raw == null || raw.payload() == null) {
            throw new IllegalArgumentException("message has no payload");
        }
        List<GmailMessageHeader> headers = raw.payload().headers() != null ? raw.payload().headers() : List.of();

        String fromHeader = header(headers, "From");
        String fromEmail = fromHeader != null ? extractEmailAddress(fromHeader) : null;
        if (fromEmail == null) {
            throw new IllegalArgumentException("message has no sender address");
        }

        if (properties.getSupportMailbox() != null
                && fromEmail.equalsIgnoreCase(properties.getSupportMailbox().trim())) {
            log.debug("Skipping inbound message {} - sender is the support mailbox itself", raw.id());
            return null;
        }
        String autoSubmitted = header(headers, "Auto-Submitted");
        if (autoSubmitted != null && !"no".equalsIgnoreCase(autoSubmitted.trim())) {
            log.info("Skipping likely automated message {} (Auto-Submitted: {})", raw.id(), autoSubmitted);
            return null;
        }

        String fromName = extractDisplayName(fromHeader);
        String subject = header(headers, "Subject");
        String internetMessageId = header(headers, "Message-ID");
        String plainBody = extractPlainText(raw.payload());
        Instant receivedAt = parseInternalDate(raw.internalDate());

        List<InboundAttachment> attachments = new ArrayList<>();
        collectAttachments(raw.id(), raw.payload(), token, attachments);

        return new InboundEmailMessage(
                raw.id(),
                internetMessageId,
                raw.threadId(),
                fromEmail,
                fromName,
                subject != null ? subject : "",
                plainBody,
                receivedAt,
                attachments);
    }

    private String header(List<GmailMessageHeader> headers, String name) {
        for (GmailMessageHeader h : headers) {
            if (h.name() != null && h.name().equalsIgnoreCase(name)) {
                return h.value();
            }
        }
        return null;
    }

    private String extractEmailAddress(String fromHeader) {
        Matcher matcher = FROM_HEADER_PATTERN.matcher(fromHeader.trim());
        String candidate = matcher.matches() ? matcher.group(2) : fromHeader;
        candidate = candidate.trim();
        return candidate.isBlank() ? null : candidate.toLowerCase(Locale.ROOT);
    }

    private String extractDisplayName(String fromHeader) {
        if (fromHeader == null) {
            return null;
        }
        Matcher matcher = FROM_HEADER_PATTERN.matcher(fromHeader.trim());
        if (!matcher.matches()) {
            return null;
        }
        String name = matcher.group(1).trim();
        if (name.length() >= 2 && name.startsWith("\"") && name.endsWith("\"")) {
            name = name.substring(1, name.length() - 1);
        }
        return name.isBlank() ? null : name;
    }

    private Instant parseInternalDate(String internalDateEpochMillis) {
        if (internalDateEpochMillis == null) {
            return Instant.now();
        }
        try {
            return Instant.ofEpochMilli(Long.parseLong(internalDateEpochMillis));
        } catch (NumberFormatException e) {
            return Instant.now();
        }
    }

    private String extractPlainText(GmailMessagePart payload) {
        String plainData = findPart(payload, "text/plain");
        if (plainData != null) {
            return decodeBase64Url(plainData).strip();
        }
        String htmlData = findPart(payload, "text/html");
        if (htmlData != null) {
            return HtmlToPlainText.convert(decodeBase64Url(htmlData));
        }
        return "";
    }

    /** Depth-first search for the first part whose mimeType matches, returning its raw base64url data. */
    private String findPart(GmailMessagePart part, String mimeType) {
        if (part == null) {
            return null;
        }
        if (mimeType.equalsIgnoreCase(part.mimeType()) && part.body() != null && part.body().data() != null) {
            return part.body().data();
        }
        if (part.parts() != null) {
            for (GmailMessagePart child : part.parts()) {
                String found = findPart(child, mimeType);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private String decodeBase64Url(String data) {
        byte[] bytes = Base64.getUrlDecoder().decode(data);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void collectAttachments(String messageId, GmailMessagePart part, String token, List<InboundAttachment> out) {
        if (part == null) {
            return;
        }
        if (part.filename() != null && !part.filename().isBlank()
                && part.body() != null && part.body().attachmentId() != null) {
            InboundAttachment attachment = screenAndDownload(messageId, part, token);
            if (attachment != null) {
                out.add(attachment);
            }
        }
        if (part.parts() != null) {
            for (GmailMessagePart child : part.parts()) {
                collectAttachments(messageId, child, token, out);
            }
        }
    }

    private InboundAttachment screenAndDownload(String messageId, GmailMessagePart part, String token) {
        long size = part.body().size() != null ? part.body().size() : 0L;
        if (size <= 0 || size > attachmentProperties.getMaxFileSize().toBytes()) {
            log.warn("Skipping inbound attachment '{}' - size {} bytes exceeds the configured limit", part.filename(), size);
            return null;
        }
        if (part.mimeType() == null || !attachmentProperties.getAllowedContentTypes().contains(part.mimeType())) {
            log.warn("Skipping inbound attachment '{}' - unsupported content type {}", part.filename(), part.mimeType());
            return null;
        }

        try {
            GmailAttachmentContent full = restClient.get()
                    .uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/{messageId}/attachments/{attachmentId}",
                            messageId, part.body().attachmentId())
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(GmailAttachmentContent.class);
            if (full == null || full.data() == null) {
                return null;
            }
            byte[] bytes = Base64.getUrlDecoder().decode(full.data());
            return new InboundAttachment(part.filename(), part.mimeType(), bytes.length, bytes);
        } catch (Exception e) {
            log.warn("Failed to download inbound attachment '{}': {}", part.filename(), safeMessage(e));
            return null;
        }
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message != null ? message : e.getClass().getSimpleName();
    }
}
