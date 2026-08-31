package com.helpdesk.support.service;

import com.helpdesk.support.config.DuplicateDetectionProperties;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.TicketCorrelationLog;
import com.helpdesk.support.entity.enums.CorrelationMatchType;
import com.helpdesk.support.entity.enums.TicketStatus;
import com.helpdesk.support.lib.EmailContentNormalizer;
import com.helpdesk.support.repository.TicketCorrelationLogRepository;
import com.helpdesk.support.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Decides whether a brand-new inbound email - one that did NOT already match an existing ticket
 * by Gmail thread/conversationId (see {@code EmailToTicketService.findTargetTicket}, a separate,
 * higher-confidence, already-working concern this class never touches) - actually describes the
 * SAME underlying issue as a recently-active ticket, so the two reports can be linked instead of
 * spawning a duplicate ticket.
 *
 * <h2>Why deterministic, not LLM-based</h2>
 * Investigation confirmed no AI/LLM integration or SDK exists anywhere in this codebase (the same
 * finding that drove {@link DeterministicEmailSummaryService}'s design). Correlation here is
 * therefore pure signal-based scoring - shared business identifiers (invoice/order/use-case
 * numbers extracted from subject+body) and normalized subject/body word overlap (Jaccard
 * similarity) - never semantic/embedding similarity.
 *
 * <h2>Confidence rules (see {@link DuplicateDetectionProperties} for the tunable thresholds)</h2>
 * <ul>
 *   <li><b>Hard exclusion</b>: if BOTH the new email and a candidate ticket contain at least one
 *       extracted business identifier and none of the new email's identifiers appear in the
 *       candidate's, that candidate is skipped entirely - even if the subjects look similar (e.g.
 *       "invoice failing for BILL/123" vs "...for BILL/999" must never match). A different
 *       identifier is treated as proof of a different case, not weak evidence.</li>
 *   <li><b>HIGH</b> -&gt; {@link CorrelationMatchType#SAME_BUSINESS_ISSUE}, auto-linked (see
 *       {@code TicketService#linkAdditionalReporter}): a shared business identifier (topical
 *       overlap only raises confidence further, it isn't required); OR subject/body similarity
 *       alone clears {@code highConfidenceThreshold}; OR a shared "strong signal" token (an error
 *       code like "500", or a failure word like "timeout"/"crash") plus moderate similarity -
 *       this last rule is what correctly auto-links the product spec's own canonical example
 *       ("Invoice upload returns 500 error" / "Getting HTTP 500 while uploading invoices" - two
 *       different senders, different wording, same incident).</li>
 *   <li><b>MEDIUM</b> -&gt; {@link CorrelationMatchType#POSSIBLE_DUPLICATE}: similarity alone
 *       clears {@code mediumConfidenceThreshold} with no identifier/strong-signal support. Never
 *       auto-linked, only flagged ({@code Ticket.possibleDuplicateOfTicketId}) for admin review -
 *       this app has no merge-review workflow, so MEDIUM always still creates its own ticket.</li>
 *   <li>Everything else -&gt; {@link CorrelationMatchType#NO_MATCH}.</li>
 * </ul>
 * This is a deliberately conservative design: a false MERGE (two unrelated customers' problems
 * silently combined) is a much worse outcome than a missed merge, per the product's own
 * "avoid false merging" rule.
 *
 * <p>Candidates are restricted to OPEN/ASSIGNED/IN_PROGRESS tickets created within
 * {@link DuplicateDetectionProperties#getWindowDays()} (default 7 days) - closed history is never
 * auto-matched.
 */
@Service
@Transactional(readOnly = true)
public class TicketCorrelationService {

    private static final List<TicketStatus> ACTIVE_STATUSES =
            List.of(TicketStatus.OPEN, TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS);

    // Below this, a shared strong-signal token alone isn't enough corroboration to auto-link -
    // two tickets could both mention "error" while describing completely different problems.
    private static final double STRONG_SIGNAL_MIN_SIMILARITY = 0.35;

    private final TicketRepository ticketRepository;
    private final TicketCorrelationLogRepository correlationLogRepository;
    private final DuplicateDetectionProperties properties;

    public TicketCorrelationService(TicketRepository ticketRepository,
                                     TicketCorrelationLogRepository correlationLogRepository,
                                     DuplicateDetectionProperties properties) {
        this.ticketRepository = ticketRepository;
        this.correlationLogRepository = correlationLogRepository;
        this.properties = properties;
    }

    public CorrelationResult correlate(String subject, String cleanedBody) {
        Instant since = Instant.now().minus(properties.getWindowDays(), ChronoUnit.DAYS);
        List<Ticket> candidates = ticketRepository.findByStatusInAndCreatedAtAfterOrderByCreatedAtDesc(ACTIVE_STATUSES, since);
        if (candidates.size() > properties.getMaxCandidates()) {
            candidates = candidates.subList(0, properties.getMaxCandidates());
        }

        Set<String> newIdentifiers = EmailContentNormalizer.extractIdentifiers(subject + " " + cleanedBody);
        Set<String> newTokens = EmailContentNormalizer.tokenize(subject + " " + cleanedBody);
        Set<String> newSubjectTokens = EmailContentNormalizer.tokenize(subject);

        CorrelationResult best = CorrelationResult.noMatch();

        for (Ticket candidate : candidates) {
            CorrelationResult result = evaluate(candidate, newIdentifiers, newTokens, newSubjectTokens);
            if (result != null && result.confidence() > best.confidence()) {
                best = result;
            }
        }
        return best;
    }

    private CorrelationResult evaluate(Ticket candidate, Set<String> newIdentifiers, Set<String> newTokens, Set<String> newSubjectTokens) {
        Set<String> candidateIdentifiers = EmailContentNormalizer.extractIdentifiers(candidate.getSubject() + " " + candidate.getDescription());
        boolean bothHaveIdentifiers = !newIdentifiers.isEmpty() && !candidateIdentifiers.isEmpty();
        Set<String> sharedIdentifiers = intersection(newIdentifiers, candidateIdentifiers);

        if (bothHaveIdentifiers && sharedIdentifiers.isEmpty()) {
            // Different unique identifiers on both sides - proof of a different case, no matter
            // how similar the surrounding words look.
            return null;
        }

        Set<String> candidateTokens = EmailContentNormalizer.tokenize(candidate.getSubject() + " " + candidate.getDescription());
        Set<String> candidateSubjectTokens = EmailContentNormalizer.tokenize(candidate.getSubject());
        double bodyJaccard = EmailContentNormalizer.jaccard(newTokens, candidateTokens);
        double subjectJaccard = EmailContentNormalizer.jaccard(newSubjectTokens, candidateSubjectTokens);
        double combined = Math.max(subjectJaccard, bodyJaccard);

        List<String> reasons = new ArrayList<>();

        if (!sharedIdentifiers.isEmpty()) {
            double confidence = 0.92 + 0.05 * Math.min(1.0, combined * 2);
            reasons.add("Shared business identifier(s): " + String.join(", ", sharedIdentifiers));
            if (combined > 0) {
                reasons.add("Similarity %.2f".formatted(combined));
            }
            return new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, confidence, candidate.getId(), List.copyOf(reasons));
        }

        if (combined >= properties.getHighConfidenceThreshold()) {
            reasons.add("High subject/body similarity (%.2f)".formatted(combined));
            return new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, combined, candidate.getId(), List.copyOf(reasons));
        }

        Set<String> sharedTokens = intersection(newTokens, candidateTokens);
        List<String> sharedSignals = sharedTokens.stream().filter(EmailContentNormalizer::isStrongSignal).toList();
        if (!sharedSignals.isEmpty() && combined >= STRONG_SIGNAL_MIN_SIMILARITY) {
            double confidence = 0.86 + 0.04 * Math.min(1.0, (combined - STRONG_SIGNAL_MIN_SIMILARITY) / STRONG_SIGNAL_MIN_SIMILARITY);
            reasons.add("Shared failure signal (" + String.join(", ", sharedSignals) + ") with similarity %.2f".formatted(combined));
            return new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, confidence, candidate.getId(), List.copyOf(reasons));
        }

        if (combined >= properties.getMediumConfidenceThreshold()) {
            reasons.add("Moderate subject/body similarity (%.2f)".formatted(combined));
            return new CorrelationResult(CorrelationMatchType.POSSIBLE_DUPLICATE, combined, candidate.getId(), List.copyOf(reasons));
        }

        return null;
    }

    /**
     * Persists an audit row for a correlation decision - including {@code NO_MATCH} - keyed by
     * the inbound email's own provider message id. Kept on this service (rather than
     * {@code EmailToTicketService}) so all correlation logic, including its own audit trail,
     * lives in exactly one place.
     */
    @Transactional
    public void recordDecision(String inboundMessageId, CorrelationResult result) {
        TicketCorrelationLog log = new TicketCorrelationLog();
        log.setInboundMessageId(inboundMessageId);
        if (result.matchedTicketId() != null) {
            log.setMatchedTicket(ticketRepository.getReferenceById(result.matchedTicketId()));
        }
        log.setMatchType(result.matchType());
        log.setConfidence(result.confidence());
        log.setReasons(String.join("; ", result.reasons()));
        correlationLogRepository.save(log);
    }

    private Set<String> intersection(Set<String> a, Set<String> b) {
        Set<String> result = new LinkedHashSet<>(a);
        result.retainAll(b);
        return result;
    }
}
