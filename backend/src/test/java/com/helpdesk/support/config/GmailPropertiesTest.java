package com.helpdesk.support.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GmailPropertiesTest {

    @Test
    void isConfigured_allFieldsSet_true() {
        GmailProperties properties = fullyConfigured();

        assertThat(properties.isConfigured()).isTrue();
        assertThat(properties.missingPropertyNames()).isEmpty();
    }

    @Test
    void missingPropertyNames_reportsExactlyWhichEnvVarsAreBlank() {
        GmailProperties properties = fullyConfigured();
        properties.setRefreshToken("");
        properties.setSupportMailbox(null);

        assertThat(properties.isConfigured()).isFalse();
        assertThat(properties.missingPropertyNames()).containsExactly("GOOGLE_REFRESH_TOKEN", "SUPPORT_MAILBOX");
    }

    @Test
    void missingPropertyNames_nothingConfigured_reportsAllFour() {
        GmailProperties properties = new GmailProperties();

        assertThat(properties.missingPropertyNames())
                .containsExactly("GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET", "GOOGLE_REFRESH_TOKEN", "SUPPORT_MAILBOX");
    }

    private GmailProperties fullyConfigured() {
        GmailProperties properties = new GmailProperties();
        properties.setClientId("client");
        properties.setClientSecret("secret");
        properties.setRefreshToken("refresh");
        properties.setSupportMailbox("support@example.com");
        return properties;
    }
}
