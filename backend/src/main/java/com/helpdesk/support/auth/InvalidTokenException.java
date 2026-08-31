package com.helpdesk.support.auth;

/**
 * Thrown by {@link JwtService#parse} for any malformed, expired, or tampered token. Deliberately
 * a single generic type/message for every failure mode - the client never needs (or should be
 * told) whether a token was expired vs. tampered vs. malformed.
 */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
