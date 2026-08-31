package com.helpdesk.support.google;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.helpdesk.support.config.GmailProperties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Instant;

/**
 * The only class that exchanges the configured Gmail refresh token for a short-lived access
 * token. Shared by both outbound mail ({@code GmailEmailService}) and inbound mail
 * ({@code GmailInboundEmailService}), mirroring how {@code MicrosoftGraphAuthenticator} is shared
 * by the two Graph implementations.
 *
 * A personal Gmail mailbox has no app-only/service-account auth option (that requires Google
 * Workspace plus domain-wide delegation) - the refresh-token flow is the correct choice here,
 * with the refresh token obtained once, out-of-band, by the developer (see
 * docs/gmail-email-setup.md) and stored only as the GOOGLE_REFRESH_TOKEN environment variable.
 *
 * The access token is cached in memory and only refreshed once it's within
 * {@link #EXPIRY_SAFETY_MARGIN_SECONDS} of expiring, so a normal polling/sending cycle does not
 * hit Google's token endpoint on every call. Never logs the refresh token, client secret, or
 * access token.
 */
@Component
public class GmailAuthenticator {

    private static final String TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    private static final long EXPIRY_SAFETY_MARGIN_SECONDS = 60;

    private final GmailProperties properties;
    private final RestClient restClient;

    private volatile String cachedAccessToken;
    private volatile Instant cachedTokenExpiresAt = Instant.EPOCH;

    public GmailAuthenticator(GmailProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    /**
     * @throws IllegalStateException if Gmail isn't configured, or the token request itself fails.
     *         The message is deliberately generic - callers decide how to wrap/log this, and
     *         must never let an exception's full toString/cause chain reach email_log unfiltered.
     */
    public synchronized String acquireAccessToken() {
        if (!isConfigured()) {
            throw new IllegalStateException("Gmail is not configured");
        }
        if (cachedAccessToken != null && Instant.now().isBefore(cachedTokenExpiresAt)) {
            return cachedAccessToken;
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("refresh_token", properties.getRefreshToken());
        form.add("grant_type", "refresh_token");

        try {
            TokenResponse response = restClient.post()
                    .uri(TOKEN_ENDPOINT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
            if (response == null || response.accessToken() == null) {
                throw new IllegalStateException("Google token endpoint returned no access token");
            }
            cachedAccessToken = response.accessToken();
            long expiresInSeconds = response.expiresIn() != null ? response.expiresIn() : 3600;
            cachedTokenExpiresAt = Instant.now().plusSeconds(Math.max(0, expiresInSeconds - EXPIRY_SAFETY_MARGIN_SECONDS));
            return cachedAccessToken;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to obtain a Gmail access token", e);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") Long expiresIn) {
    }
}
