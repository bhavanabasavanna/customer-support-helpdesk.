package com.helpdesk.support.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "microsoft.graph")
public class MicrosoftGraphProperties {

    private String tenantId;
    private String clientId;
    private String clientSecret;
    private String supportEmail;

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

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

    public String getSupportEmail() {
        return supportEmail;
    }

    public void setSupportEmail(String supportEmail) {
        this.supportEmail = supportEmail;
    }

    public boolean isConfigured() {
        return notBlank(tenantId) && notBlank(clientId) && notBlank(clientSecret) && notBlank(supportEmail);
    }

    /** Names of the environment variables still blank, for a specific/actionable startup error - see MailStartupDiagnostics. */
    public List<String> missingPropertyNames() {
        List<String> missing = new ArrayList<>();
        if (!notBlank(tenantId)) missing.add("AZURE_TENANT_ID");
        if (!notBlank(clientId)) missing.add("AZURE_CLIENT_ID");
        if (!notBlank(clientSecret)) missing.add("AZURE_CLIENT_SECRET");
        if (!notBlank(supportEmail)) missing.add("SUPPORT_EMAIL");
        return missing;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
