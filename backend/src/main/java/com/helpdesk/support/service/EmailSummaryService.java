package com.helpdesk.support.service;

/**
 * Produces a concise, ticket-ready description from a raw inbound support email. This seam
 * exists so the summarization strategy can be swapped (e.g. for a real LLM-backed
 * implementation later) without touching {@code EmailToTicketService} or {@code TicketService} -
 * both depend on this interface only.
 */
public interface EmailSummaryService {

    /**
     * @param subject the email's subject line (untrusted, may be blank)
     * @param rawBody the full plain-text email body (untrusted, may be blank) - the original,
     *                unmodified body; implementations must never mutate the customer's stored
     *                original, only read it
     * @return a non-null, non-blank concise description. Implementations must never fabricate
     *         information that was not present in {@code rawBody}/{@code subject}, and must
     *         never change the customer's meaning - only remove boilerplate and/or shorten.
     */
    String summarize(String subject, String rawBody);
}
