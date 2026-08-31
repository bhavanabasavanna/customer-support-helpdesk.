package com.helpdesk.support.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    // No default - authentication cannot start with a blank/guessable secret (see JwtService.init).
    private String secret;
    private long expirationMs = 28_800_000L; // 8 hours
    private long rememberMeExpirationMs = 2_592_000_000L; // 30 days

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    public void setExpirationMs(long expirationMs) {
        this.expirationMs = expirationMs;
    }

    public long getRememberMeExpirationMs() {
        return rememberMeExpirationMs;
    }

    public void setRememberMeExpirationMs(long rememberMeExpirationMs) {
        this.rememberMeExpirationMs = rememberMeExpirationMs;
    }
}
