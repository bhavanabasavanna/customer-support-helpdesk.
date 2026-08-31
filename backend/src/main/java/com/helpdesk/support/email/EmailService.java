package com.helpdesk.support.email;

/**
 * Email abstraction so ticket business logic never touches Microsoft Graph (or any other
 * mail provider) directly. Only {@link MicrosoftGraphEmailService} knows about Graph/OAuth.
 */
public interface EmailService {

    /**
     * Sends an HTML email. Implementations must throw {@link EmailSendException} on any
     * failure rather than returning a status - the caller (TicketNotificationService)
     * decides how failure is recorded, and never lets it propagate further.
     */
    void send(String toAddress, String subject, String htmlBody);
}
