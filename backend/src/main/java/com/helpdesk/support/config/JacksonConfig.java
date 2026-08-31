package com.helpdesk.support.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * This project's slim webmvc starter doesn't auto-configure a top-level {@link ObjectMapper}
 * bean the way the full Jackson autoconfiguration normally would (same gap as RestClient.Builder
 * in RestClientConfig) - Spring MVC's own request/response body conversion still works via its
 * internal message converters, but any other bean that wants to inject an ObjectMapper directly
 * (JwtAuthFilter, to write an ErrorResponse before the DispatcherServlet is even reached) needs
 * one explicitly provided.
 */
@Configuration
public class JacksonConfig {

    @Bean
    public ObjectMapper objectMapper() {
        // findAndRegisterModules() picks up jackson-datatype-jsr310 (already on the classpath -
        // Spring's own internal message-converter ObjectMapper uses it too, for every Instant
        // field already serialized elsewhere in the API) - without it, JwtAuthFilter's manual
        // write of ErrorResponse.timestamp (an Instant) would throw.
        return new ObjectMapper().findAndRegisterModules();
    }
}
