package com.helpdesk.support.service;

import com.helpdesk.support.entity.MailPollState;
import com.helpdesk.support.repository.MailPollStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Reads and advances the persisted "only mail after this point is new" checkpoint that
 * {@code GmailInboundEmailService} uses to avoid ever turning mail that existed before polling
 * started (or that was already handled in an earlier run) into a ticket. Provider-agnostic by
 * design - keyed on (provider, mailbox) - even though only Gmail uses it today.
 */
@Service
public class MailPollStateService {

    private final MailPollStateRepository repository;

    public MailPollStateService(MailPollStateRepository repository) {
        this.repository = repository;
    }

    /**
     * @return the current checkpoint, or empty if this (provider, mailbox) has never been
     *         initialized - the caller must establish a baseline before it can fetch anything.
     */
    @Transactional(readOnly = true)
    public Optional<Instant> getCheckpoint(String provider, String mailbox) {
        return repository.findByProviderAndMailbox(provider, mailbox).map(MailPollState::getLastProcessedTimestamp);
    }

    /**
     * Establishes the baseline the very first time this (provider, mailbox) is polled: everything
     * at or before {@code baseline} is historical and will never become a ticket. A no-op if a
     * checkpoint already exists (idempotent re-entry is safe and never rewinds the checkpoint).
     */
    @Transactional
    public void initializeCheckpoint(String provider, String mailbox, Instant baseline) {
        if (repository.findByProviderAndMailbox(provider, mailbox).isPresent()) {
            return;
        }
        MailPollState state = new MailPollState();
        state.setProvider(provider);
        state.setMailbox(mailbox);
        state.setLastProcessedTimestamp(baseline);
        state.setInitialized(true);
        state.setUpdatedAt(Instant.now());
        repository.save(state);
    }

    /**
     * Moves the checkpoint forward to {@code newCheckpoint}, never backward. The caller
     * (EmailToTicketService) is responsible for only ever passing a value that is safe to never
     * look at again - see its javadoc for why that must stop at the first message still pending
     * retry, not just the newest message in the batch.
     */
    @Transactional
    public void advanceCheckpoint(String provider, String mailbox, Instant newCheckpoint) {
        repository.findByProviderAndMailbox(provider, mailbox).ifPresent(state -> {
            if (state.getLastProcessedTimestamp() == null || newCheckpoint.isAfter(state.getLastProcessedTimestamp())) {
                state.setLastProcessedTimestamp(newCheckpoint);
                state.setUpdatedAt(Instant.now());
                repository.save(state);
            }
        });
    }
}
