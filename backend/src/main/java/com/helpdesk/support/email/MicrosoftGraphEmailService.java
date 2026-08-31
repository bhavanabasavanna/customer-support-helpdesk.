package com.helpdesk.support.email;

import com.helpdesk.support.config.MicrosoftGraphProperties;
import com.helpdesk.support.graph.MicrosoftGraphAuthenticator;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

/**
 * The only class in the application that sends mail via Microsoft Graph. Authenticates as the
 * app itself (client-credentials flow, application permission) via {@link MicrosoftGraphAuthenticator},
 * then sends mail as the configured support mailbox via a plain REST call - no Graph SDK needed
 * for one stable endpoint.
 *
 * Only active when {@code app.mail.provider=MICROSOFT_GRAPH} (see {@link com.helpdesk.support.email.GmailEmailService}
 * for the default provider) - kept intact and switchable rather than removed, since nothing about
 * moving to Gmail makes this implementation wrong, just not the active one.
 *
 * The access token is never logged.
 */
@Service
@ConditionalOnProperty(prefix = "app.mail", name = "provider", havingValue = "MICROSOFT_GRAPH")
public class MicrosoftGraphEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(MicrosoftGraphEmailService.class);

    private final MicrosoftGraphProperties properties;
    private final MicrosoftGraphAuthenticator authenticator;
    private final RestClient restClient;

    public MicrosoftGraphEmailService(MicrosoftGraphProperties properties,
                                       MicrosoftGraphAuthenticator authenticator,
                                       RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.restClient = restClientBuilder.build();
    }

    @PostConstruct
    void init() {
        if (!properties.isConfigured()) {
            log.warn("Microsoft Graph email is not configured (AZURE_TENANT_ID / AZURE_CLIENT_ID / "
                    + "AZURE_CLIENT_SECRET / SUPPORT_EMAIL) - notification emails will be recorded as "
                    + "FAILED until configured. The rest of the application is unaffected.");
        }
    }

    @Override
    public void send(String toAddress, String subject, String htmlBody) {
        if (!authenticator.isConfigured()) {
            throw new EmailSendException("Microsoft Graph email is not configured");
        }

        String accessToken;
        try {
            accessToken = authenticator.acquireAccessToken();
        } catch (Exception e) {
            // Deliberately do not include the exception's full toString/cause chain in any
            // message that might reach the DB or logs unfiltered - it can echo request details.
            throw new EmailSendException("Failed to obtain a Microsoft Graph access token", e);
        }

        Map<String, Object> payload = Map.of(
                "message", Map.of(
                        "subject", subject,
                        "body", Map.of("contentType", "HTML", "content", htmlBody),
                        "toRecipients", List.of(Map.of("emailAddress", Map.of("address", toAddress)))
                ),
                "saveToSentItems", false
        );

        try {
            restClient.post()
                    .uri("https://graph.microsoft.com/v1.0/users/{mailbox}/sendMail", properties.getSupportEmail())
                    .header("Authorization", "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new EmailSendException("Microsoft Graph rejected the send request: " + safeMessage(e), e);
        }
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message != null ? message : e.getClass().getSimpleName();
    }
}
