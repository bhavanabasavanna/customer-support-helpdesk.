package com.helpdesk.support.auth;

import com.helpdesk.support.config.JwtProperties;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * The only class that creates or reads a JWT. HMAC-SHA256, signed with a secret from
 * JWT_SECRET - there is no other way to forge or alter a token without that secret. Deliberately
 * not using Spring Security's token/filter machinery (see JwtAuthFilter's javadoc) - this is a
 * plain, self-contained wrapper around the jjwt library.
 */
@Component
public class JwtService {

    private final JwtProperties properties;
    private SecretKey key;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void init() {
        if (properties.getSecret() == null || properties.getSecret().isBlank()) {
            // Unlike the optional Graph/Blob Storage integrations, there is no working
            // "degraded" mode for authentication - every endpoint depends on it, so this fails
            // startup outright rather than booting into an app nothing can safely log into.
            throw new IllegalStateException(
                    "JWT_SECRET must be set - authentication cannot start without it. "
                            + "Generate one long random value (32+ characters) and set it as an environment variable.");
        }
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(User user, boolean rememberMe) {
        long ttlMillis = rememberMe ? properties.getRememberMeExpirationMs() : properties.getExpirationMs();
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(ttlMillis)))
                .signWith(key)
                .compact();
    }

    public ParsedToken parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Long userId = Long.valueOf(claims.getSubject());
            Role role = Role.valueOf(claims.get("role", String.class));
            return new ParsedToken(userId, claims.get("email", String.class), role);
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("Invalid or expired session", e);
        }
    }

    public record ParsedToken(Long userId, String email, Role role) {
    }
}
