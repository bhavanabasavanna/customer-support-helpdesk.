package com.helpdesk.support.config;

import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.web.client.RestClient;

/**
 * This project's webmvc starter doesn't auto-configure a {@link RestClient.Builder} bean, so
 * it's provided explicitly here - both Graph services (outbound and inbound mail) take one as
 * a constructor dependency specifically so tests can bind {@code MockRestServiceServer} to a
 * builder they construct themselves, instead of the services hard-calling {@code RestClient.create()}.
 */
@Configuration
public class RestClientConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }
}
