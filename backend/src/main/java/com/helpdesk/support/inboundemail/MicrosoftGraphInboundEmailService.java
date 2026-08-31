package com.helpdesk.support.inboundemail;

import com.helpdesk.support.config.AttachmentProperties;
import com.helpdesk.support.config.MicrosoftGraphProperties;
import com.helpdesk.support.graph.MicrosoftGraphAuthenticator;
import com.helpdesk.support.lib.HtmlToPlainText;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The only class that reads mail via Microsoft Graph. Polls the configured support mailbox's
 * Inbox for unread messages (application permission Mail.Read, same client-credentials
 * authentication as outbound Mail.Send) and normalizes each one into an {@link InboundEmailMessage}
 * with a plain-text body - HTML is converted to text here, before the message ever leaves this
 * class, so nothing downstream can render raw inbound HTML.
 *
 * Attachments are screened by size and content type (against the same {@link AttachmentProperties}
 * allow-list used for manual uploads) using Graph's lightweight attachment-metadata endpoint
 * before downloading full content, so an oversized or disallowed attachment's bytes are never
 * pulled over the wire in the first place.
 *
 * Never throws: every public method degrades to an empty result (or a logged no-op) on any
 * failure, consistent with the rest of the Graph integration - a Graph outage must never affect
 * ticket data.
 *
 * Only active when {@code app.mail.provider=MICROSOFT_GRAPH} (see {@link GmailInboundEmailService}
 * for the default provider) - kept intact and switchable rather than removed.
 */
@Service
@ConditionalOnProperty(prefix = "app.mail", name = "provider", havingValue = "MICROSOFT_GRAPH")
public class MicrosoftGraphInboundEmailService implements InboundEmailService {

    private static final Logger log = LoggerFactory.getLogger(MicrosoftGraphInboundEmailService.class);
    private static final int MAX_MESSAGES_PER_POLL = 25;
    private static final String FILE_ATTACHMENT_TYPE = "#microsoft.graph.fileAttachment";

    private final MicrosoftGraphProperties properties;
    private final MicrosoftGraphAuthenticator authenticator;
    private final AttachmentProperties attachmentProperties;
    private final RestClient restClient;

    public MicrosoftGraphInboundEmailService(MicrosoftGraphProperties properties,
                                              MicrosoftGraphAuthenticator authenticator,
                                              AttachmentProperties attachmentProperties,
                                              RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.attachmentProperties = attachmentProperties;
        this.restClient = restClientBuilder.build();
    }

    @PostConstruct
    void init() {
        if (!properties.isConfigured()) {
            log.warn("Microsoft Graph email is not configured (AZURE_TENANT_ID / AZURE_CLIENT_ID / "
                    + "AZURE_CLIENT_SECRET / SUPPORT_EMAIL) - inbound email polling will find nothing "
                    + "until configured. The rest of the application is unaffected.");
        }
    }

    @Override
    public List<InboundEmailMessage> fetchNewMessages() {
        if (!authenticator.isConfigured()) {
            return List.of();
        }
        try {
            String token = authenticator.acquireAccessToken();
            // RestClient's default UriBuilderFactory already percent-encodes the whole literal
            // template (not just the expanded {vars}) - manually escaping the space here would
            // double-encode it to %2520, which Graph would reject as a malformed $filter. Write
            // the query literally and let RestClient encode it exactly once.
            GraphMessageListResponse response = restClient.get()
                    .uri("https://graph.microsoft.com/v1.0/users/{mailbox}/mailFolders/Inbox/messages"
                            + "?$filter=isRead eq false&$top={top}"
                            + "&$select=id,internetMessageId,conversationId,subject,receivedDateTime,from,body,hasAttachments",
                            properties.getSupportEmail(), MAX_MESSAGES_PER_POLL)
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(GraphMessageListResponse.class);

            if (response == null || response.value() == null) {
                return List.of();
            }

            List<InboundEmailMessage> messages = new ArrayList<>();
            for (GraphMessage raw : response.value()) {
                try {
                    messages.add(toInboundMessage(raw, token));
                } catch (Exception e) {
                    log.warn("Skipping a malformed inbound message (Graph id {}): {}", raw.id(), safeMessage(e));
                }
            }
            return messages;
        } catch (Exception e) {
            log.warn("Failed to fetch inbound email from Microsoft Graph - will retry on the next poll: {}", safeMessage(e));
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
            restClient.patch()
                    .uri("https://graph.microsoft.com/v1.0/users/{mailbox}/messages/{messageId}",
                            properties.getSupportEmail(), message.providerMessageId())
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("isRead", true))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Failed to mark inbound message {} as read in Graph - it may be re-fetched next poll, "
                    + "but the database-level duplicate check means it will not be processed twice: {}",
                    message.providerMessageId(), safeMessage(e));
        }
    }

    private InboundEmailMessage toInboundMessage(GraphMessage raw, String token) {
        String fromEmail = raw.from() != null && raw.from().emailAddress() != null
                ? raw.from().emailAddress().address() : null;
        if (fromEmail == null || fromEmail.isBlank()) {
            throw new IllegalArgumentException("message has no sender address");
        }
        String fromName = raw.from().emailAddress().name();
        String subject = raw.subject() != null ? raw.subject() : "";
        String plainBody = extractPlainText(raw.body());
        Instant receivedAt = parseInstant(raw.receivedDateTime());
        List<InboundAttachment> attachments = raw.hasAttachments()
                ? fetchAttachments(raw.id(), token)
                : List.of();

        return new InboundEmailMessage(
                raw.id(),
                raw.internetMessageId(),
                raw.conversationId(),
                fromEmail.trim().toLowerCase(Locale.ROOT),
                fromName,
                subject,
                plainBody,
                receivedAt,
                attachments);
    }

    private String extractPlainText(GraphBody body) {
        if (body == null || body.content() == null) {
            return "";
        }
        if ("html".equalsIgnoreCase(body.contentType())) {
            return HtmlToPlainText.convert(body.content());
        }
        return body.content().strip();
    }

    private Instant parseInstant(String receivedDateTime) {
        if (receivedDateTime == null) {
            return Instant.now();
        }
        try {
            return Instant.parse(receivedDateTime);
        } catch (Exception e) {
            return Instant.now();
        }
    }

    private List<InboundAttachment> fetchAttachments(String messageId, String token) {
        try {
            GraphAttachmentListResponse metaResponse = restClient.get()
                    .uri("https://graph.microsoft.com/v1.0/users/{mailbox}/messages/{messageId}/attachments"
                            + "?$select=id,name,contentType,size",
                            properties.getSupportEmail(), messageId)
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(GraphAttachmentListResponse.class);

            if (metaResponse == null || metaResponse.value() == null) {
                return List.of();
            }

            List<InboundAttachment> result = new ArrayList<>();
            for (GraphAttachmentMeta meta : metaResponse.value()) {
                InboundAttachment attachment = screenAndDownload(messageId, meta, token);
                if (attachment != null) {
                    result.add(attachment);
                }
            }
            return result;
        } catch (Exception e) {
            log.warn("Failed to fetch attachment metadata for inbound message {}: {}", messageId, safeMessage(e));
            return List.of();
        }
    }

    private InboundAttachment screenAndDownload(String messageId, GraphAttachmentMeta meta, String token) {
        if (!FILE_ATTACHMENT_TYPE.equals(meta.odataType())) {
            log.info("Skipping non-file inbound attachment '{}' ({})", meta.name(), meta.odataType());
            return null;
        }
        long size = meta.size() != null ? meta.size() : 0L;
        if (size <= 0 || size > attachmentProperties.getMaxFileSize().toBytes()) {
            log.warn("Skipping inbound attachment '{}' - size {} bytes exceeds the configured limit", meta.name(), size);
            return null;
        }
        if (meta.contentType() == null || !attachmentProperties.getAllowedContentTypes().contains(meta.contentType())) {
            log.warn("Skipping inbound attachment '{}' - unsupported content type {}", meta.name(), meta.contentType());
            return null;
        }

        try {
            GraphFileAttachment full = restClient.get()
                    .uri("https://graph.microsoft.com/v1.0/users/{mailbox}/messages/{messageId}/attachments/{attachmentId}",
                            properties.getSupportEmail(), messageId, meta.id())
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(GraphFileAttachment.class);
            if (full == null || full.contentBytes() == null) {
                return null;
            }
            byte[] bytes = Base64.getDecoder().decode(full.contentBytes());
            return new InboundAttachment(meta.name(), meta.contentType(), bytes.length, bytes);
        } catch (Exception e) {
            log.warn("Failed to download inbound attachment '{}': {}", meta.name(), safeMessage(e));
            return null;
        }
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message != null ? message : e.getClass().getSimpleName();
    }
}
