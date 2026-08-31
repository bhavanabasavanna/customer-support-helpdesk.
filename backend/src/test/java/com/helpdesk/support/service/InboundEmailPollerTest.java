package com.helpdesk.support.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The scheduler's own safety net - {@link EmailToTicketService#processNewEmails()} already
 * catches everything it can (see its own tests), but this proves the poller's outer try/catch
 * independently: even if something still escapes past that (a bug, an unexpected runtime error),
 * the {@code @Scheduled} method itself must never throw, or Spring's scheduler would log it and
 * the poll would silently never run again.
 */
class InboundEmailPollerTest {

    private final EmailToTicketService emailToTicketService = mock(EmailToTicketService.class);
    private final InboundEmailPoller poller = new InboundEmailPoller(emailToTicketService);

    @Test
    void poll_normalResult_callsProcessNewEmailsOnce() {
        when(emailToTicketService.processNewEmails()).thenReturn(new EmailPollResult(1, 1, 0, 0));

        assertThatCode(poller::poll).doesNotThrowAnyException();

        verify(emailToTicketService).processNewEmails();
    }

    @Test
    void poll_emailToTicketServiceThrowsUnexpectedly_isCaught_doesNotCrashTheScheduler() {
        when(emailToTicketService.processNewEmails()).thenThrow(new RuntimeException("Something escaped every inner catch"));

        assertThatCode(poller::poll).doesNotThrowAnyException();
    }
}
