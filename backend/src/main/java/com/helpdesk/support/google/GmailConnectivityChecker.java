package com.helpdesk.support.google;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.helpdesk.support.config.GmailProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * A safe, on-demand diagnostic: confirms the configured Gmail refresh token can actually be
 * exchanged for an access token, and that the resulting token can read the mailbox's own profile
 * (proving both the OAuth grant and the {@code gmail.readonly}-or-broader scope actually work,
 * not just that credentials are non-blank). Never logs or returns a token/secret value.
 *
 * Deliberately independent of {@link GmailAuthenticator#acquireAccessToken()}'s own exception
 * wrapping - that method collapses every failure into a generic message for callers that don't
 * care why, but this checker's whole purpose is to surface Google's actual error code
 * (invalid_grant, invalid_client, unauthorized_client, ...) so a misconfiguration is diagnosable
 * without ever printing the refresh token or client secret used to obtain it.
 */
@Component
public class GmailConnectivityChecker {

    private static final String PROFILE_URL = "https://gmail.googleapis.com/gmail/v1/users/me/profile";

    private final GmailProperties properties;
    private final GmailAuthenticator authenticator;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public GmailConnectivityChecker(GmailProperties properties, GmailAuthenticator authenticator, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.restClient = restClientBuilder.build();
    }

    public GmailConnectivityResult check() {
        if (!properties.isConfigured()) {
            return GmailConnectivityResult.notConfigured();
        }

        String accessToken;
        try {
            accessToken = authenticator.acquireAccessToken();
        } catch (Exception e) {
            String[] error = parseGoogleError(e);
            return GmailConnectivityResult.authFailed(error[0], error[1]);
        }

        try {
            GmailProfile profile = restClient.get()
                    .uri(PROFILE_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(GmailProfile.class);
            String authenticatedMailbox = profile != null ? profile.emailAddress() : null;
            boolean matches = authenticatedMailbox != null
                    && authenticatedMailbox.equalsIgnoreCase(properties.getSupportMailbox().trim());
            return GmailConnectivityResult.success(authenticatedMailbox, matches);
        } catch (Exception e) {
            String[] error = parseGoogleError(e);
            return GmailConnectivityResult.authFailed(error[0], error[1]);
        }
    }

    /** @return a 2-element array: [errorCode, errorMessage] - never includes the raw exception's full toString/cause chain. */
    private String[] parseGoogleError(Exception e) {
        if (e instanceof RestClientResponseException responseException) {
            try {
                GoogleErrorBody body = objectMapper.readValue(responseException.getResponseBodyAsString(), GoogleErrorBody.class);
                if (body != null && body.error() != null) {
                    return new String[]{body.error(), body.errorDescription() != null ? body.errorDescription() : "no further detail provided"};
                }
            } catch (Exception parseFailure) {
                // Response body wasn't the expected {"error": "...", "error_description": "..."} shape - fall through.
            }
        }
        return new String[]{"unknown_error", e.getClass().getSimpleName()};
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GmailProfile(String emailAddress) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GoogleErrorBody(String error, @JsonProperty("error_description") String errorDescription) {
    }
}
