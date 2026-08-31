package com.helpdesk.support.email;

import com.helpdesk.support.config.GmailProperties;
import com.helpdesk.support.google.GmailAuthenticator;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * The only class in the application that sends mail via the Gmail API. Authenticates via
 * {@link GmailAuthenticator} (OAuth refresh-token flow), then sends a hand-built RFC 822 message
 * through Gmail's {@code messages.send} endpoint - no Gmail SDK needed for one stable endpoint,
 * mirroring the "plain REST, no vendor SDK" choice already made for {@code MicrosoftGraphEmailService}.
 *
 * The default active provider ({@code app.mail.provider=GMAIL}, or unset). The access token is
 * never logged.
 */
@Service
@ConditionalOnProperty(prefix = "app.mail", name = "provider", havingValue = "GMAIL", matchIfMissing = true)
public class GmailEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(GmailEmailService.class);
    private static final String SEND_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";

    private final GmailProperties properties;
    private final GmailAuthenticator authenticator;
    private final RestClient restClient;

    public GmailEmailService(GmailProperties properties, GmailAuthenticator authenticator, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.restClient = restClientBuilder.build();
    }

    @PostConstruct
    void init() {
        if (!properties.isConfigured()) {
            log.warn("Gmail email is not configured (GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET / "
                    + "GOOGLE_REFRESH_TOKEN / SUPPORT_MAILBOX) - notification emails will be recorded as "
                    + "FAILED until configured. The rest of the application is unaffected.");
        }
    }

    @Override
    public void send(String toAddress, String subject, String htmlBody) {
        if (!authenticator.isConfigured()) {
            throw new EmailSendException("Gmail is not configured");
        }

        String accessToken;
        try {
            accessToken = authenticator.acquireAccessToken();
        } catch (Exception e) {
            // Deliberately do not include the exception's full toString/cause chain in any
            // message that might reach the DB or logs unfiltered - it can echo request details.
            throw new EmailSendException("Failed to obtain a Gmail access token", e);
        }

        String raw = buildRawMessage(toAddress, subject, htmlBody);

        try {
            restClient.post()
                    .uri(SEND_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("raw", raw))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new EmailSendException("Gmail rejected the send request: " + safeMessage(e), e);
        }
    }

    /**
     * Builds a minimal RFC 822 message and base64url-encodes it as Gmail's {@code raw} field
     * requires. The HTML body is itself base64-encoded (Content-Transfer-Encoding: base64) so
     * arbitrary Unicode content never has to be escaped/line-wrapped by hand; the Subject header
     * is RFC 2047-encoded when it contains non-ASCII characters (e.g. a customer's own subject
     * line) so it survives transport correctly instead of being mangled.
     */
    private String buildRawMessage(String toAddress, String subject, String htmlBody) {
        String encodedBody = Base64.getEncoder().encodeToString(htmlBody.getBytes(StandardCharsets.UTF_8));
        String message = "From: " + properties.getSupportMailbox() + "\r\n"
                + "To: " + toAddress + "\r\n"
                + "Subject: " + encodeHeaderValue(subject) + "\r\n"
                + "MIME-Version: 1.0\r\n"
                + "Content-Type: text/html; charset=\"UTF-8\"\r\n"
                + "Content-Transfer-Encoding: base64\r\n"
                + "\r\n"
                + encodedBody;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(message.getBytes(StandardCharsets.UTF_8));
    }

    private String encodeHeaderValue(String value) {
        boolean needsEncoding = value.chars().anyMatch(c -> c > 127);
        if (!needsEncoding) {
            return value;
        }
        String base64 = Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
        return "=?UTF-8?B?" + base64 + "?=";
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message != null ? message : e.getClass().getSimpleName();
    }
}
