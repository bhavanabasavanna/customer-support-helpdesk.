package com.helpdesk.support.config;

import com.helpdesk.support.google.GmailConnectivityChecker;
import com.helpdesk.support.google.GmailConnectivityResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Logs a safe, actionable summary of the active mail provider's configuration once per startup -
 * never a token/secret value, only presence ("configured: yes/no") and, for Gmail, a live
 * connectivity test (see {@link GmailConnectivityChecker}). This exists specifically so "why
 * isn't Gmail creating tickets/sending mail" is answerable from the startup log alone, instead of
 * requiring a manual OAuth-token-exchange investigation every time - see docs/inbound-email.md.
 *
 * Runs on {@link ApplicationReadyEvent} (after the app is already accepting requests), not
 * {@code @PostConstruct}, specifically so a slow or unreachable Gmail endpoint delays this log
 * line, never application startup itself.
 */
@Component
public class MailStartupDiagnostics {

    private static final Logger log = LoggerFactory.getLogger(MailStartupDiagnostics.class);

    private final String provider;
    private final long pollIntervalMs;
    private final GmailProperties gmailProperties;
    private final MicrosoftGraphProperties graphProperties;
    private final GmailConnectivityChecker gmailConnectivityChecker;

    public MailStartupDiagnostics(@Value("${app.mail.provider}") String provider,
                                   @Value("${app.mail.poll-interval-ms}") long pollIntervalMs,
                                   GmailProperties gmailProperties,
                                   MicrosoftGraphProperties graphProperties,
                                   GmailConnectivityChecker gmailConnectivityChecker) {
        this.provider = provider;
        this.pollIntervalMs = pollIntervalMs;
        this.gmailProperties = gmailProperties;
        this.graphProperties = graphProperties;
        this.gmailConnectivityChecker = gmailConnectivityChecker;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logDiagnostics() {
        log.info("Mail provider: {}", provider);
        log.info("Polling enabled: yes");
        log.info("Polling interval: {}ms", pollIntervalMs);

        if ("GMAIL".equalsIgnoreCase(provider)) {
            logGmail();
        } else if ("MICROSOFT_GRAPH".equalsIgnoreCase(provider)) {
            logGraph();
        } else {
            log.warn("Mail provider '{}' is not recognized (expected GMAIL or MICROSOFT_GRAPH) - neither will be "
                    + "active; inbound polling finds nothing and outbound email always fails.", provider);
        }
    }

    private void logGmail() {
        log.info("Support mailbox configured: {}", yesNo(gmailProperties.getSupportMailbox()));
        log.info("Client ID configured: {}", yesNo(gmailProperties.getClientId()));
        log.info("Client secret configured: {}", yesNo(gmailProperties.getClientSecret()));
        log.info("Refresh token configured: {}", yesNo(gmailProperties.getRefreshToken()));

        List<String> missing = gmailProperties.missingPropertyNames();
        if (!missing.isEmpty()) {
            log.error("Gmail polling disabled: {} {} missing.", String.join(", ", missing), missing.size() > 1 ? "are" : "is");
            return;
        }
        log.info("Gmail configured: yes");

        GmailConnectivityResult result = gmailConnectivityChecker.check();
        if (result.authenticated()) {
            log.info("Gmail auth test: succeeded (authenticated mailbox: {})", result.authenticatedMailbox());
            if (!result.mailboxMatchesConfigured()) {
                log.warn("Gmail auth test: the authenticated mailbox ({}) does not match the configured "
                        + "SUPPORT_MAILBOX ({}) - polling and sending act on the authenticated account, "
                        + "regardless of this setting.", result.authenticatedMailbox(), gmailProperties.getSupportMailbox());
            }
        } else {
            log.error("Gmail auth test failed ({}): {}. Gmail polling and sending will not work until this is "
                    + "fixed - see docs/gmail-email-setup.md.", result.errorCode(), result.errorMessage());
        }
    }

    private void logGraph() {
        log.info("Support mailbox configured: {}", yesNo(graphProperties.getSupportEmail()));
        log.info("Tenant ID configured: {}", yesNo(graphProperties.getTenantId()));
        log.info("Client ID configured: {}", yesNo(graphProperties.getClientId()));
        log.info("Client secret configured: {}", yesNo(graphProperties.getClientSecret()));

        List<String> missing = graphProperties.missingPropertyNames();
        if (!missing.isEmpty()) {
            log.error("Microsoft Graph mail disabled: {} {} missing.", String.join(", ", missing), missing.size() > 1 ? "are" : "is");
        } else {
            log.info("Microsoft Graph configured: yes");
        }
    }

    private String yesNo(String value) {
        return (value != null && !value.isBlank()) ? "yes" : "no";
    }
}
