package com.helpdesk.support.inboundemail;

import java.time.Instant;
import java.util.List;

/**
 * A normalized inbound email, independent of Microsoft Graph or any other provider. Deliberately
 * carries only a plain-text {@code body} - never raw HTML - so every implementation of
 * {@link InboundEmailService} is safe by construction: nothing downstream can accidentally
 * render or store attacker-controlled markup, because there's no HTML in this object to begin
 * with (see MicrosoftGraphInboundEmailService, which does the HTML-to-text conversion itself
 * before this record is ever built).
 */
public record InboundEmailMessage(
        String providerMessageId,
        String internetMessageId,
        String conversationId,
        String fromEmail,
        String fromName,
        String subject,
        String body,
        Instant receivedAt,
        List<InboundAttachment> attachments
) {
}
