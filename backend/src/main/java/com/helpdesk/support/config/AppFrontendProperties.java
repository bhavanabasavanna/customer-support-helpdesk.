package com.helpdesk.support.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where the React frontend is actually served from - needed only to build absolute links (e.g.
 * an agent invitation email's "Activate Account" URL) that have to work from outside the
 * browser session that's currently talking to this API, so they can't be relative. Safe local-dev
 * default; override via {@code APP_FRONTEND_URL} once deployed anywhere else - never hard-code
 * the frontend's real origin in backend code.
 */
@ConfigurationProperties(prefix = "app.frontend")
public class AppFrontendProperties {

    private String baseUrl;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }
}
