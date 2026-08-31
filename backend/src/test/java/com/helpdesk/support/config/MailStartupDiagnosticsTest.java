package com.helpdesk.support.config;

import com.helpdesk.support.google.GmailConnectivityChecker;
import com.helpdesk.support.google.GmailConnectivityResult;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MailStartupDiagnosticsTest {

    private final GmailConnectivityChecker gmailConnectivityChecker = mock(GmailConnectivityChecker.class);

    @Test
    void gmailMissingProperties_neverAttemptsALiveConnectivityCheck() {
        GmailProperties incomplete = new GmailProperties();
        incomplete.setClientId("client"); // refresh token, secret, mailbox all still blank
        MailStartupDiagnostics diagnostics = new MailStartupDiagnostics(
                "GMAIL", 60000L, incomplete, new MicrosoftGraphProperties(), gmailConnectivityChecker);

        diagnostics.logDiagnostics();

        verify(gmailConnectivityChecker, never()).check();
    }

    @Test
    void gmailFullyConfigured_runsTheLiveConnectivityCheckExactlyOnce() {
        GmailProperties complete = new GmailProperties();
        complete.setClientId("client");
        complete.setClientSecret("secret");
        complete.setRefreshToken("refresh");
        complete.setSupportMailbox("support@example.com");
        when(gmailConnectivityChecker.check()).thenReturn(GmailConnectivityResult.success("support@example.com", true));
        MailStartupDiagnostics diagnostics = new MailStartupDiagnostics(
                "GMAIL", 60000L, complete, new MicrosoftGraphProperties(), gmailConnectivityChecker);

        diagnostics.logDiagnostics();

        verify(gmailConnectivityChecker).check();
    }

    @Test
    void microsoftGraphActive_neverTouchesGmailConnectivityChecker() {
        MailStartupDiagnostics diagnostics = new MailStartupDiagnostics(
                "MICROSOFT_GRAPH", 60000L, new GmailProperties(), new MicrosoftGraphProperties(), gmailConnectivityChecker);

        diagnostics.logDiagnostics();

        verify(gmailConnectivityChecker, never()).check();
    }

    @Test
    void unrecognizedProvider_doesNotThrow() {
        MailStartupDiagnostics diagnostics = new MailStartupDiagnostics(
                "SOMETHING_ELSE", 60000L, new GmailProperties(), new MicrosoftGraphProperties(), gmailConnectivityChecker);

        diagnostics.logDiagnostics();

        verify(gmailConnectivityChecker, never()).check();
    }
}
