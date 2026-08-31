package com.helpdesk.support.service;

import com.helpdesk.support.entity.MailPollState;
import com.helpdesk.support.repository.MailPollStateRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MailPollStateServiceTest {

    private final MailPollStateRepository repository = mock(MailPollStateRepository.class);
    private final MailPollStateService service = new MailPollStateService(repository);

    @Test
    void getCheckpoint_noRowYet_returnsEmpty() {
        when(repository.findByProviderAndMailbox("GMAIL", "support@example.com")).thenReturn(Optional.empty());

        assertThat(service.getCheckpoint("GMAIL", "support@example.com")).isEmpty();
    }

    @Test
    void getCheckpoint_rowExists_returnsItsTimestamp() {
        Instant checkpoint = Instant.parse("2026-01-01T00:00:00Z");
        MailPollState state = new MailPollState();
        state.setLastProcessedTimestamp(checkpoint);
        when(repository.findByProviderAndMailbox("GMAIL", "support@example.com")).thenReturn(Optional.of(state));

        assertThat(service.getCheckpoint("GMAIL", "support@example.com")).contains(checkpoint);
    }

    @Test
    void initializeCheckpoint_noExistingRow_savesNewInitializedRow() {
        when(repository.findByProviderAndMailbox("GMAIL", "support@example.com")).thenReturn(Optional.empty());
        Instant baseline = Instant.parse("2026-08-28T16:30:00Z");

        service.initializeCheckpoint("GMAIL", "support@example.com", baseline);

        ArgumentCaptor<MailPollState> captor = ArgumentCaptor.forClass(MailPollState.class);
        verify(repository).save(captor.capture());
        MailPollState saved = captor.getValue();
        assertThat(saved.getProvider()).isEqualTo("GMAIL");
        assertThat(saved.getMailbox()).isEqualTo("support@example.com");
        assertThat(saved.getLastProcessedTimestamp()).isEqualTo(baseline);
        assertThat(saved.isInitialized()).isTrue();
    }

    @Test
    void initializeCheckpoint_rowAlreadyExists_isANoOp_neverRewindsTheCheckpoint() {
        MailPollState existing = new MailPollState();
        existing.setLastProcessedTimestamp(Instant.parse("2026-08-28T16:30:00Z"));
        when(repository.findByProviderAndMailbox("GMAIL", "support@example.com")).thenReturn(Optional.of(existing));

        service.initializeCheckpoint("GMAIL", "support@example.com", Instant.parse("2020-01-01T00:00:00Z"));

        verify(repository, never()).save(any());
    }

    @Test
    void advanceCheckpoint_newerThanCurrent_movesItForward() {
        MailPollState existing = new MailPollState();
        existing.setLastProcessedTimestamp(Instant.parse("2026-08-28T16:30:00Z"));
        when(repository.findByProviderAndMailbox("GMAIL", "support@example.com")).thenReturn(Optional.of(existing));
        Instant later = Instant.parse("2026-08-28T16:40:00Z");

        service.advanceCheckpoint("GMAIL", "support@example.com", later);

        assertThat(existing.getLastProcessedTimestamp()).isEqualTo(later);
        verify(repository).save(existing);
    }

    @Test
    void advanceCheckpoint_olderThanCurrent_isIgnored_neverMovesBackward() {
        Instant current = Instant.parse("2026-08-28T16:40:00Z");
        MailPollState existing = new MailPollState();
        existing.setLastProcessedTimestamp(current);
        when(repository.findByProviderAndMailbox("GMAIL", "support@example.com")).thenReturn(Optional.of(existing));

        service.advanceCheckpoint("GMAIL", "support@example.com", Instant.parse("2026-08-28T16:30:00Z"));

        assertThat(existing.getLastProcessedTimestamp()).isEqualTo(current);
        verify(repository, never()).save(any());
    }

    @Test
    void advanceCheckpoint_noRowYet_isANoOp() {
        when(repository.findByProviderAndMailbox("GMAIL", "support@example.com")).thenReturn(Optional.empty());

        service.advanceCheckpoint("GMAIL", "support@example.com", Instant.now());

        verify(repository, never()).save(any());
    }
}
