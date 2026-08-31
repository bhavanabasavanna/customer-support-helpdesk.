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
    void differentSendersReportingSameIncident_correlatesViaSharedFailureSignal() {
        Ticket candidate = candidateTicket(4L, "Invoice upload returns 500 error",
                "Invoice upload returns 500 error");
        stubCandidates(candidate);

        CorrelationResult result = service.correlate("Getting HTTP 500 while uploading invoices",
                "Getting HTTP 500 while uploading invoices");

        assertThat(result.matchType()).isEqualTo(CorrelationMatchType.SAME_BUSINESS_ISSUE);
        assertThat(result.matchedTicketId()).isEqualTo(4L);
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
