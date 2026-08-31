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
import java.util.stream.Collectors;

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
 *       overlap only raises confidence further, it isn't required); OR subject AND body each
 *       independently show meaningful agreement (one of the two clears
 *       {@code highConfidenceThreshold} on its own, corroborated by the other clearing at least
 *       {@code mediumConfidenceThreshold}), with the body side additionally requiring at least
 *       {@value #MIN_MEANINGFUL_SHARED_TOKENS} shared tokens that aren't generic support
 *       vocabulary (see {@link #GENERIC_WORDS}). Subject and body are scored as two SEPARATE
 *       token sets, never merged into one combined bag-of-words - a reused/generic subject line
 *       (e.g. two unrelated emails both titled "RR test 2") must never auto-link two tickets whose
 *       bodies describe unrelated problems, and two emails that merely share common support
 *       words ("error", "invoice", "unable", "upload", "problem", ...) must never auto-link on
 *       that overlap alone.</li>
 *   <li><b>MEDIUM</b> -&gt; {@link CorrelationMatchType#POSSIBLE_DUPLICATE}: subject OR body
 *       similarity alone clears {@code mediumConfidenceThreshold} without qualifying for HIGH.
 *       Never auto-linked, only flagged ({@code Ticket.possibleDuplicateOfTicketId}) for admin
 *       review - this app has no merge-review workflow, so MEDIUM always still creates its own
 *       ticket.</li>
 *   <li>Everything else -&gt; {@link CorrelationMatchType#NO_MATCH}.</li>
 * </ul>
 * This is a deliberately conservative design: a false MERGE (two unrelated customers' problems
 * silently combined) is a much worse outcome than a missed merge - when confidence is uncertain,
 * this class prefers a false negative (a new, possibly-duplicate ticket) over a false positive
 * (a wrongly-merged one).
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

    // Common support vocabulary that carries almost no discriminating power on its own - two
    // unrelated customers routinely use these same words ("I am unable to upload the invoice" /
    // "there is a problem with the upload"), so a shared token from this set must never by itself
    // count as evidence of the same underlying issue. A specific error code ("500") or a genuine
    // business identifier is NOT in this set and still counts fully - only generic words are
    // excluded.
    private static final Set<String> GENERIC_WORDS = Set.of(
            "error", "issue", "fail", "crash", "timeout", "exception", "down", "outage",
            "unavailable", "broken", "denied", "unauthorized", "reject", "corrupt",
            "unable", "invoice", "problem", "upload", "work", "trouble", "help",
            "request", "ticket", "urgent", "wrong", "bug", "fix", "need", "cannot"
    );

    // A HIGH match via similarity (no shared business identifier) additionally requires the
    // body's shared tokens to include at least this many that aren't in GENERIC_WORDS - otherwise
    // two short, generic messages ("testing round robin" vs "unable to upload the invoice") could
    // ride a high Jaccard ratio purely from small-token-set noise or common support wording.
    private static final int MIN_MEANINGFUL_SHARED_TOKENS = 2;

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
        Set<String> newSubjectTokens = EmailContentNormalizer.tokenize(subject);
        Set<String> newBodyTokens = EmailContentNormalizer.tokenize(cleanedBody);

        CorrelationResult best = CorrelationResult.noMatch();

        for (Ticket candidate : candidates) {
            CorrelationResult result = evaluate(candidate, newIdentifiers, newSubjectTokens, newBodyTokens);
            if (result != null && result.confidence() > best.confidence()) {
                best = result;
            }
        }
        return best;
    }

    private CorrelationResult evaluate(Ticket candidate, Set<String> newIdentifiers,
                                        Set<String> newSubjectTokens, Set<String> newBodyTokens) {
        Set<String> candidateIdentifiers = EmailContentNormalizer.extractIdentifiers(candidate.getSubject() + " " + candidate.getDescription());
        boolean bothHaveIdentifiers = !newIdentifiers.isEmpty() && !candidateIdentifiers.isEmpty();
        Set<String> sharedIdentifiers = intersection(newIdentifiers, candidateIdentifiers);

        if (bothHaveIdentifiers && sharedIdentifiers.isEmpty()) {
            // Different unique identifiers on both sides - proof of a different case, no matter
            // how similar the surrounding words look.
            return null;
        }

        // Subject and body are deliberately scored as two SEPARATE token sets (never merged into
        // one combined bag-of-words) - see the class javadoc for why: a shared/generic subject
        // line must not be able to out-vote a completely unrelated body, or vice versa.
        Set<String> candidateSubjectTokens = EmailContentNormalizer.tokenize(candidate.getSubject());
        Set<String> candidateBodyTokens = EmailContentNormalizer.tokenize(candidate.getDescription());
        double subjectJaccard = EmailContentNormalizer.jaccard(newSubjectTokens, candidateSubjectTokens);
        double bodyJaccard = EmailContentNormalizer.jaccard(newBodyTokens, candidateBodyTokens);

        List<String> reasons = new ArrayList<>();

        if (!sharedIdentifiers.isEmpty()) {
            double confidence = 0.92 + 0.05 * Math.min(1.0, Math.max(subjectJaccard, bodyJaccard) * 2);
            reasons.add("Shared business identifier(s): " + String.join(", ", sharedIdentifiers));
            reasons.add("Subject similarity %.2f, body similarity %.2f".formatted(subjectJaccard, bodyJaccard));
            return new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, confidence, candidate.getId(), List.copyOf(reasons));
        }

        Set<String> meaningfulSharedBodyTokens = intersection(newBodyTokens, candidateBodyTokens).stream()
                .filter(token -> !GENERIC_WORDS.contains(token))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        boolean subjectMeetsHigh = subjectJaccard >= properties.getHighConfidenceThreshold();
        boolean subjectMeetsMedium = subjectJaccard >= properties.getMediumConfidenceThreshold();
        boolean bodyMeetsMedium = bodyJaccard >= properties.getMediumConfidenceThreshold();
        boolean bodyMeetsHighWithSubstance = bodyJaccard >= properties.getHighConfidenceThreshold()
                && meaningfulSharedBodyTokens.size() >= MIN_MEANINGFUL_SHARED_TOKENS;

        // HIGH requires subject AND body to independently show meaningful agreement - one side
        // clearing the high bar, corroborated by the other clearing at least the medium bar. A
        // high score on only ONE side (e.g. an identical/reused subject line on an otherwise
        // unrelated email) is exactly the false-positive pattern this guards against.
        if (bodyMeetsHighWithSubstance && subjectMeetsMedium) {
            reasons.add("High body similarity (%.2f) corroborated by subject similarity (%.2f)".formatted(bodyJaccard, subjectJaccard));
            return new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, bodyJaccard, candidate.getId(), List.copyOf(reasons));
        }
        if (subjectMeetsHigh && bodyMeetsMedium && !meaningfulSharedBodyTokens.isEmpty()) {
            reasons.add("High subject similarity (%.2f) corroborated by body similarity (%.2f)".formatted(subjectJaccard, bodyJaccard));
            return new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, subjectJaccard, candidate.getId(), List.copyOf(reasons));
        }

        if (bodyMeetsMedium || subjectMeetsMedium) {
            reasons.add("Moderate similarity - subject %.2f, body %.2f".formatted(subjectJaccard, bodyJaccard));
            double confidence = Math.max(subjectJaccard, bodyJaccard);
            return new CorrelationResult(CorrelationMatchType.POSSIBLE_DUPLICATE, confidence, candidate.getId(), List.copyOf(reasons));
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
