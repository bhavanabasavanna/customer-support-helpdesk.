package com.helpdesk.support.google;

import com.helpdesk.support.config.GmailProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Verifies the safe diagnostic never leaks a token/secret and correctly surfaces Google's actual
 * OAuth error code (invalid_grant, invalid_client, ...) rather than a generic message - the whole
 * point of this class over just calling {@link GmailAuthenticator#acquireAccessToken()} directly.
 */
class GmailConnectivityCheckerTest {

    private static final String PROFILE_URL = "https://gmail.googleapis.com/gmail/v1/users/me/profile";

    private GmailProperties properties;
    private GmailAuthenticator authenticator;
    private MockRestServiceServer server;
    private GmailConnectivityChecker checker;

    @BeforeEach
    void setUp() {
        properties = new GmailProperties();
        properties.setClientId("client");
        properties.setClientSecret("secret");
        properties.setRefreshToken("refresh");
        properties.setSupportMailbox("support@example.com");

        authenticator = mock(GmailAuthenticator.class);

        RestClient.Builder restClientBuilder = RestClient.builder();
        server = MockRestServiceServer.bindTo(restClientBuilder).build();

        checker = new GmailConnectivityChecker(properties, authenticator, restClientBuilder);
    }

    @Test
    void check_notConfigured_returnsNotConfiguredWithoutAnyNetworkCall() {
        GmailProperties unconfigured = new GmailProperties();
        GmailConnectivityChecker uncheckedChecker = new GmailConnectivityChecker(unconfigured, authenticator, RestClient.builder());

        GmailConnectivityResult result = uncheckedChecker.check();

        assertThat(result.configured()).isFalse();
        assertThat(result.authenticated()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("Gmail is not configured");
    }

    @Test
    void check_tokenExchangeFails_parsesGoogleErrorCodeAndDescription() {
        String body = "{\"error\":\"invalid_grant\",\"error_description\":\"Token has been expired or revoked.\"}";
        HttpClientErrorException googleError = HttpClientErrorException.create(
                HttpStatus.BAD_REQUEST, "Bad Request", HttpHeaders.EMPTY, body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        when(authenticator.acquireAccessToken()).thenThrow(googleError);

        GmailConnectivityResult result = checker.check();

        assertThat(result.configured()).isTrue();
        assertThat(result.authenticated()).isFalse();
        assertThat(result.errorCode()).isEqualTo("invalid_grant");
        assertThat(result.errorMessage()).isEqualTo("Token has been expired or revoked.");
    }

    @Test
    void check_tokenExchangeFailsWithNonGoogleShapedError_fallsBackToGenericSafeMessage() {
        when(authenticator.acquireAccessToken()).thenThrow(new IllegalStateException("connection reset"));

        GmailConnectivityResult result = checker.check();

        assertThat(result.authenticated()).isFalse();
        assertThat(result.errorCode()).isEqualTo("unknown_error");
        assertThat(result.errorMessage()).isEqualTo("IllegalStateException");
    }

    @Test
    void check_authSucceeds_profileMatchesConfiguredMailbox() {
        when(authenticator.acquireAccessToken()).thenReturn("fake-token");
        server.expect(requestTo(PROFILE_URL))
                .andRespond(withSuccess("{\"emailAddress\":\"support@example.com\"}", MediaType.APPLICATION_JSON));

        GmailConnectivityResult result = checker.check();

        assertThat(result.authenticated()).isTrue();
        assertThat(result.authenticatedMailbox()).isEqualTo("support@example.com");
        assertThat(result.mailboxMatchesConfigured()).isTrue();
        server.verify();
    }

    @Test
    void check_authSucceeds_profileIsADifferentMailboxThanConfigured() {
        when(authenticator.acquireAccessToken()).thenReturn("fake-token");
        server.expect(requestTo(PROFILE_URL))
                .andRespond(withSuccess("{\"emailAddress\":\"someone-else@gmail.com\"}", MediaType.APPLICATION_JSON));

        GmailConnectivityResult result = checker.check();

        assertThat(result.authenticated()).isTrue();
        assertThat(result.authenticatedMailbox()).isEqualTo("someone-else@gmail.com");
        assertThat(result.mailboxMatchesConfigured()).isFalse();
    }

    @Test
    void check_profileFetchFails_reportsUnauthenticated() {
        when(authenticator.acquireAccessToken()).thenReturn("fake-token");
        String body = "{\"error\":{\"code\":403,\"message\":\"insufficient_scope\"}}";
        server.expect(requestTo(PROFILE_URL))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
                        .withStatus(HttpStatus.FORBIDDEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body));

        GmailConnectivityResult result = checker.check();

        assertThat(result.authenticated()).isFalse();
        assertThat(result.errorCode()).isEqualTo("unknown_error");
    }
}
