package com.helpdesk.support.service;

import com.helpdesk.support.email.EmailContent;
import com.helpdesk.support.email.EmailSendException;
import com.helpdesk.support.email.EmailService;
import com.helpdesk.support.entity.EmailLog;
import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.enums.EmailStatus;
import com.helpdesk.support.repository.EmailLogRepository;
import com.helpdesk.support.repository.TicketRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The correctness guarantee this whole class exists for: a mail-provider failure (Gmail
 * unreachable/unconfigured, Graph down, ...) must never propagate back to the caller - by the
 * time {@code notify()} runs (AFTER_COMMIT, REQUIRES_NEW - see the class javadoc), the ticket
 * operation that triggered it has already committed durably, so there is nothing left for a
 * notification failure to undo. This is the test for "email failure does not undo a successful
 * assignment" at the boundary where that guarantee is actually implemented.
 */
class TicketNotificationServiceTest {

    private final EmailService emailService = mock(EmailService.class);
    private final EmailLogRepository emailLogRepository = mock(EmailLogRepository.class);
    private final TicketRepository ticketRepository = mock(TicketRepository.class);
    private final TicketNotificationService service = new TicketNotificationService(emailService, emailLogRepository, ticketRepository);

    @Test
    void sendFailure_isCaught_recordedAsFailed_andNeverPropagates() {
        Ticket ticket = new Ticket();
        ticket.setId(20L);
        when(ticketRepository.getReferenceById(20L)).thenReturn(ticket);
        doThrow(new EmailSendException("Gmail is not configured"))
                .when(emailService).send("agent@example.com", "Ticket TKT-000020 assigned to you", "<p>body</p>");

        assertThatCode(() -> service.notify(20L, "agent@example.com",
                new EmailContent("Ticket TKT-000020 assigned to you", "<p>body</p>")))
                .doesNotThrowAnyException();

        ArgumentCaptor<EmailLog> captor = ArgumentCaptor.forClass(EmailLog.class);
        verify(emailLogRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(EmailStatus.FAILED);
        assertThat(captor.getValue().getErrorMessage()).isEqualTo("Gmail is not configured");
    }

    @Test
    void sendSuccess_isRecordedAsSent() {
        Ticket ticket = new Ticket();
        ticket.setId(21L);
        when(ticketRepository.getReferenceById(21L)).thenReturn(ticket);

        service.notify(21L, "agent@example.com", new EmailContent("Subject", "<p>body</p>"));

        ArgumentCaptor<EmailLog> captor = ArgumentCaptor.forClass(EmailLog.class);
        verify(emailLogRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(EmailStatus.SENT);
        assertThat(captor.getValue().getSentAt()).isNotNull();
    }
}
