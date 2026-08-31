package com.helpdesk.support.graph;

import com.azure.core.credential.TokenRequestContext;
import com.azure.identity.ClientSecretCredential;
import com.azure.identity.ClientSecretCredentialBuilder;
import com.helpdesk.support.config.MicrosoftGraphProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

/**
 * The only class that builds a Microsoft Graph {@link ClientSecretCredential} or acquires an
 * access token from it. Shared by both outbound mail ({@code MicrosoftGraphEmailService}) and
 * inbound mail ({@code MicrosoftGraphInboundEmailService}) so the OAuth2 client-credentials
 * flow (application permission, not delegated - there's no signed-in user for a headless
 * backend to hold a token for) is wired up exactly once. Each caller still owns its own
 * "not configured" warning/behavior, since what that means differs (outbound: can't send;
 * inbound: nothing to poll).
 */
@Component
public class MicrosoftGraphAuthenticator {

    private static final String GRAPH_SCOPE = "https://graph.microsoft.com/.default";

    private final MicrosoftGraphProperties properties;
    private ClientSecretCredential credential;

    public MicrosoftGraphAuthenticator(MicrosoftGraphProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        if (!properties.isConfigured()) {
            return;
        }
        this.credential = new ClientSecretCredentialBuilder()
                .tenantId(properties.getTenantId())
                .clientId(properties.getClientId())
                .clientSecret(properties.getClientSecret())
                .build();
    }

    public boolean isConfigured() {
        return credential != null;
    }

    /**
     * @throws IllegalStateException if Graph isn't configured, or the token request itself fails.
     *         The message is deliberately generic - callers decide how to wrap/log this, and
     *         must never let an exception's full toString/cause chain reach email_log unfiltered.
     */
    public String acquireAccessToken() {
        if (credential == null) {
            throw new IllegalStateException("Microsoft Graph is not configured");
        }
        try {
            return credential.getToken(new TokenRequestContext().addScopes(GRAPH_SCOPE))
                    .block()
                    .getToken();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to obtain a Microsoft Graph access token", e);
        }
    }
}
