package com.helpdesk.support.service;

import com.helpdesk.support.entity.enums.CorrelationMatchType;

import java.util.List;

/**
 * The result of a same-issue correlation check - see {@link TicketCorrelationService}.
 * {@code confidence} is 0.0 for {@link CorrelationMatchType#NO_MATCH} and otherwise in (0, 1];
 * {@code reasons} is a short, human-readable audit trail (never raw email content) suitable for
 * both {@code TicketCorrelationLog} and agent-facing "possible duplicate" UI.
 */
public record CorrelationResult(
        CorrelationMatchType matchType,
        double confidence,
        Long matchedTicketId,
        List<String> reasons
) {
    public static CorrelationResult noMatch() {
        return new CorrelationResult(CorrelationMatchType.NO_MATCH, 0.0, null, List.of());
    }
}
