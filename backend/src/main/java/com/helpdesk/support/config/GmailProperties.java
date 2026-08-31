package com.helpdesk.support.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "gmail")
public class GmailProperties {

    private String clientId;
    private String clientSecret;
    private String refreshToken;
    private String supportMailbox;

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public void setRefreshToken(String refreshToken) {
        this.refreshToken = refreshToken;
    }

    public String getSupportMailbox() {
        return supportMailbox;
    }

    public void setSupportMailbox(String supportMailbox) {
        this.supportMailbox = supportMailbox;
    }

    public boolean isConfigured() {
        return notBlank(clientId) && notBlank(clientSecret) && notBlank(refreshToken) && notBlank(supportMailbox);
    }

    /** Names of the environment variables still blank, for a specific/actionable startup error - see MailStartupDiagnostics. */
    public List<String> missingPropertyNames() {
        List<String> missing = new ArrayList<>();
        if (!notBlank(clientId)) missing.add("GOOGLE_CLIENT_ID");
        if (!notBlank(clientSecret)) missing.add("GOOGLE_CLIENT_SECRET");
        if (!notBlank(refreshToken)) missing.add("GOOGLE_REFRESH_TOKEN");
        if (!notBlank(supportMailbox)) missing.add("SUPPORT_MAILBOX");
        return missing;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
