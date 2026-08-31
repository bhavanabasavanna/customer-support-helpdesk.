package com.helpdesk.support.service;

import com.helpdesk.support.config.DuplicateDetectionProperties;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.TicketCorrelationLog;
import com.helpdesk.support.entity.enums.CorrelationMatchType;
import com.helpdesk.support.entity.enums.TicketPriority;
import com.helpdesk.support.entity.enums.TicketSource;
import com.helpdesk.support.entity.enums.TicketStatus;
import com.helpdesk.support.repository.TicketCorrelationLogRepository;
import com.helpdesk.support.repository.TicketRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TicketCorrelationServiceTest {

    private final TicketRepository ticketRepository = mock(TicketRepository.class);
    private final TicketCorrelationLogRepository correlationLogRepository = mock(TicketCorrelationLogRepository.class);
    private final DuplicateDetectionProperties properties = new DuplicateDetectionProperties();
    private final TicketCorrelationService service =
            new TicketCorrelationService(ticketRepository, correlationLogRepository, properties);

    @Test
    void sameUniqueBusinessIdentifierAndSameIssue_isHighConfidenceMatch() {
        Ticket candidate = candidateTicket(1L, "Invoice upload failing for BILL/2026-27/08/01821",
                "Customer cannot upload invoice BILL/2026-27/08/01821, the page hangs and errors out.");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Still failing to upload BILL/2026-27/08/01821",
                "Following up - invoice BILL/2026-27/08/01821 still will not upload.");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.SAME_BUSINESS_ISSUE);
        assertThat(result.matchedTicketId()).isEqualTo(1L);
        assertThat(result.confidence()).isGreaterThanOrEqualTo(properties.getHighConfidenceThreshold());
        assertThat(result.reasons()).anyMatch(r -> r.contains("bill/2026-27/08/01821"));
    }

    @Test
    void sameSubjectButDifferentUniqueIdentifiers_doesNotMatch() {
        Ticket candidate = candidateTicket(2L, "Invoice upload failing for BILL/123",
                "Customer cannot upload invoice BILL/123.");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Invoice upload failing for BILL/999",
                "Customer cannot upload invoice BILL/999.");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.NO_MATCH);
    }

    @Test
    void genericSharedWordAlone_doesNotMatch() {
        Ticket candidate = candidateTicket(3L, "Cannot download invoice PDF",
                "The invoice PDF download link returns a blank page.");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Invoice amount looks incorrect",
                "The invoice total shown does not match what was agreed with sales.");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.NO_MATCH);
    }

    @Test
    void differentSendersReportingSameIncident_viaSharedFailureSignalAlone_isFlaggedNotAutoLinked() {
        // Historically this shared-failure-signal-plus-moderate-similarity pattern auto-linked at
        // HIGH confidence. That rule was removed: a false MERGE is worse than a missed one, so
        // when subject and body only agree at a MEDIUM level (0.5 here, well under the 0.85 high
        // bar) this must now flag as a possible duplicate and still create its own ticket, never
        // auto-link.
        Ticket candidate = candidateTicket(4L, "Invoice upload returns 500 error",
                "Invoice upload returns 500 error");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Getting HTTP 500 while uploading invoices",
                "Getting HTTP 500 while uploading invoices");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.POSSIBLE_DUPLICATE);
        assertThat(result.matchedTicketId()).isEqualTo(4L);
        assertThat(result.confidence()).isLessThan(properties.getHighConfidenceThreshold());
    }

    @Test
    void reusedGenericSubjectWithUnrelatedBody_doesNotAutoLink() {
        // The reported bug: a test ticket titled "RR test 2" and an unrelated invoice-upload
        // email that happens to reuse the same generic subject line must never be auto-merged
        // just because the subject matches - the bodies describe completely different problems.
        Ticket candidate = candidateTicket(6L, "RR test 2", "testing round robin");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("RR test 2", "Hi, I am unable to upload the invoice");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.POSSIBLE_DUPLICATE);
        assertThat(result.matchedTicketId()).isEqualTo(6L);
    }

    @Test
    void testingRoundRobinVsUnableToUploadInvoice_areSeparateTickets() {
        Ticket candidate = candidateTicket(7L, "RR test 2", "testing round robin");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Invoice upload issue", "Hi, I am unable to upload the invoice");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.NO_MATCH);
    }

    @Test
    void sharedGenericSupportVocabularyAlone_doesNotAutoLink() {
        Ticket candidate = candidateTicket(8L, "Problem with invoice",
                "There is a problem, the invoice upload failed and it is not working.");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Invoice problem",
                "I am unable to complete the invoice upload, it is not working and shows an error.");

        assertThat(result.matchType()).isNotEqualTo(CorrelationMatchType.SAME_BUSINESS_ISSUE);
    }

    @Test
    void identicalGenericBodyWordsAlone_doesNotAutoLinkEvenWithSubjectAgreement() {
        // Body text made ENTIRELY of generic support vocabulary, identical on both sides, plus a
        // subject that agrees at a moderate (not high) level - must still not auto-link, because
        // none of the shared body tokens are meaningful (non-generic) evidence of the same issue.
        Ticket candidate = candidateTicket(10L, "Problem with invoice upload again", "invoice upload problem");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Problem with invoice upload today", "invoice upload problem");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.POSSIBLE_DUPLICATE);
    }

    @Test
    void moderateSimilarityWithNoIdentifierOrFailureSignal_isFlaggedNotMerged() {
        // Synthetic, non-English tokens - avoids any ambiguity from stemming/stopwords so the
        // Jaccard overlap is exactly controlled: 4 shared / 6 total = 0.667, safely between the
        // medium (0.5) and high (0.85) default thresholds, with nothing resembling a business
        // identifier or failure-signal word on either side.
        Ticket candidate = candidateTicket(5L, "alpha beta gamma delta epsilon", "alpha beta gamma delta epsilon");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("alpha beta gamma delta zeta", "alpha beta gamma delta zeta");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.POSSIBLE_DUPLICATE);
        assertThat(result.matchedTicketId()).isEqualTo(5L);
        assertThat(result.confidence()).isLessThan(properties.getHighConfidenceThreshold());
    }

    @Test
    void noActiveCandidates_returnsNoMatch() {
        stubCandidates();

        CorrelationResult result = service.correlate("Anything", "Anything at all");

        assertThat(result).isEqualTo(CorrelationResult.noMatch());
    }

    @Test
    @SuppressWarnings("unchecked")
    void correlate_onlySearchesOpenAssignedAndInProgressTickets_withinTheConfiguredWindow() {
        stubCandidates();

        service.correlate("Subject", "Body");

        ArgumentCaptor<List<TicketStatus>> statusCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Instant> sinceCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(ticketRepository).findByStatusInAndCreatedAtAfterOrderByCreatedAtDesc(statusCaptor.capture(), sinceCaptor.capture());

        assertThat(statusCaptor.getValue()).containsExactlyInAnyOrder(
                TicketStatus.OPEN, TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS);
        Instant expectedSince = Instant.now().minus(properties.getWindowDays(), ChronoUnit.DAYS);
        assertThat(sinceCaptor.getValue()).isCloseTo(expectedSince, within(5, ChronoUnit.SECONDS));
    }

    @Test
    void recordDecision_persistsAnAuditRowIncludingNoMatch() {
        service.recordDecision("graph-1", CorrelationResult.noMatch());

        ArgumentCaptor<TicketCorrelationLog> captor = ArgumentCaptor.forClass(TicketCorrelationLog.class);
        verify(correlationLogRepository).save(captor.capture());
        assertThat(captor.getValue().getInboundMessageId()).isEqualTo("graph-1");
        assertThat(captor.getValue().getMatchType()).isEqualTo(CorrelationMatchType.NO_MATCH);
        assertThat(captor.getValue().getMatchedTicket()).isNull();
    }

    @Test
    void recordDecision_forAMatch_referencesTheMatchedTicket() {
        Ticket matched = candidateTicket(9L, "Subject", "Body");
        when(ticketRepository.getReferenceById(9L)).thenReturn(matched);
        CorrelationResult match = new CorrelationResult(CorrelationMatchType.SAME_BUSINESS_ISSUE, 0.9, 9L, List.of("reason"));

        service.recordDecision("graph-2", match);

        ArgumentCaptor<TicketCorrelationLog> captor = ArgumentCaptor.forClass(TicketCorrelationLog.class);
        verify(correlationLogRepository).save(captor.capture());
        assertThat(captor.getValue().getMatchedTicket()).isSameAs(matched);
        assertThat(captor.getValue().getConfidence()).isEqualTo(0.9);
        assertThat(captor.getValue().getReasons()).contains("reason");
    }

    private void stubCandidates(Ticket... tickets) {
        when(ticketRepository.findByStatusInAndCreatedAtAfterOrderByCreatedAtDesc(any(), any()))
                .thenReturn(List.of(tickets));
    }

    private Ticket candidateTicket(Long id, String subject, String description) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setTicketNumber("TKT-%06d".formatted(id));
        ticket.setSubject(subject);
        ticket.setDescription(description);
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setPriority(TicketPriority.MEDIUM);
        ticket.setSource(TicketSource.EMAIL);
        return ticket;
    }
}
