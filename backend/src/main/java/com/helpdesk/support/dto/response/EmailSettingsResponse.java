package com.helpdesk.support.dto.response;

/**
 * Safe-to-expose mail configuration for the Settings page - deliberately never carries a client
 * secret, refresh token, or any other credential. {@code configured} means the active provider
 * has everything it needs (see GmailProperties/MicrosoftGraphProperties#isConfigured) - the
 * poller itself always runs on schedule regardless, but only does anything useful once this is
 * true, which is what "Polling Status: Enabled/Disabled" on the page actually reflects.
 */
public record EmailSettingsResponse(
        String provider,
        String supportMailbox,
        boolean configured,
        long pollIntervalMs
) {
}
