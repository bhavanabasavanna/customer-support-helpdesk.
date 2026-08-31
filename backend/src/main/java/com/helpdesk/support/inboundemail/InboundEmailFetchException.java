package com.helpdesk.support.inboundemail;

/**
 * Thrown internally by an {@link InboundEmailService} implementation when it fails to reach the
 * provider. Never allowed to escape {@link InboundEmailService#fetchNewMessages()} - callers of
 * that interface only ever see an empty list on failure.
 */
public class InboundEmailFetchException extends RuntimeException {

    public InboundEmailFetchException(String message) {
        super(message);
    }

    public InboundEmailFetchException(String message, Throwable cause) {
        super(message, cause);
    }
}
