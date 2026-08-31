package com.helpdesk.support.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Uses only the standalone spring-security-crypto module (BCrypt), not the full Spring Security
 * framework - see JwtAuthFilter's javadoc for why. Shared by AuthService (verifying login) and
 * AgentService (hashing a new/changed password).
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
