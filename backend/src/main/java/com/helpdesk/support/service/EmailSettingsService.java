package com.helpdesk.support.service;

import com.helpdesk.support.config.GmailProperties;
import com.helpdesk.support.config.MicrosoftGraphProperties;
import com.helpdesk.support.dto.response.EmailSettingsResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Read-only: unlike General/Assignment/Notifications, mail provider configuration is entirely
 * environment-variable driven (see application.properties) - actual OAuth credentials can't be
 * safely round-tripped through a settings form, so this only ever reports the same safe,
 * secret-free signals GmailProperties/MicrosoftGraphProperties already expose (see
 * MailStartupDiagnostics, which logs this same information at boot).
 */
@Service
public class EmailSettingsService {

    private final String provider;
    private final long pollIntervalMs;
    private final GmailProperties gmailProperties;
    private final MicrosoftGraphProperties graphProperties;

    public EmailSettingsService(@Value("${app.mail.provider}") String provider,
                                 @Value("${app.mail.poll-interval-ms}") long pollIntervalMs,
                                 GmailProperties gmailProperties,
                                 MicrosoftGraphProperties graphProperties) {
        this.provider = provider;
        this.pollIntervalMs = pollIntervalMs;
        this.gmailProperties = gmailProperties;
        this.graphProperties = graphProperties;
    }

    public EmailSettingsResponse getSettings() {
        if ("MICROSOFT_GRAPH".equalsIgnoreCase(provider)) {
            return new EmailSettingsResponse(provider, graphProperties.getSupportEmail(), graphProperties.isConfigured(), pollIntervalMs);
        }
        return new EmailSettingsResponse(provider, gmailProperties.getSupportMailbox(), gmailProperties.isConfigured(), pollIntervalMs);
    }
}
