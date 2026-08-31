package com.helpdesk.support.google;

/**
 * Result of {@link GmailConnectivityChecker#check()} - never carries a token/secret value, only
 * what's safe to log or return from a diagnostic endpoint.
 */
public record GmailConnectivityResult(
        boolean configured,
        boolean authenticated,
        String authenticatedMailbox,
        boolean mailboxMatchesConfigured,
        String errorCode,
        String errorMessage) {

    public static GmailConnectivityResult notConfigured() {
        return new GmailConnectivityResult(false, false, null, false, null, "Gmail is not configured");
    }

    public static GmailConnectivityResult authFailed(String errorCode, String errorMessage) {
        return new GmailConnectivityResult(true, false, null, false, errorCode, errorMessage);
    }

    public static GmailConnectivityResult success(String authenticatedMailbox, boolean mailboxMatchesConfigured) {
        return new GmailConnectivityResult(true, true, authenticatedMailbox, mailboxMatchesConfigured, null, null);
    }
}
