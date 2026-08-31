package com.helpdesk.support.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * One row per (provider, mailbox) pair - the persisted checkpoint that lets inbound email
 * polling survive a restart without reprocessing mail it has already seen, and without ever
 * turning mail that existed BEFORE monitoring started into tickets. See MailPollStateService for
 * how this is read/advanced, and GmailInboundEmailService for why a checkpoint is needed at all
 * (Gmail has no "only mail received after I started polling" query on its own).
 */
@Entity
@Table(name = "mail_poll_state", uniqueConstraints = @UniqueConstraint(columnNames = {"provider", "mailbox"}))
public class MailPollState {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String provider;

    @Column(nullable = false)
    private String mailbox;

    // Every message with receivedAt <= this is treated as historical (either pre-dating
    // monitoring, or already fully handled) and is never turned into a ticket.
    @Column(name = "last_processed_timestamp", nullable = false)
    private Instant lastProcessedTimestamp;

    // False only in the instant between "no row exists yet" and "baseline established" -
    // MailPollStateService never persists a row with this false, but the field still exists so
    // the intent (has a baseline ever been captured for this mailbox?) is explicit in the schema.
    @Column(nullable = false)
    private boolean initialized;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getMailbox() {
        return mailbox;
    }

    public void setMailbox(String mailbox) {
        this.mailbox = mailbox;
    }

    public Instant getLastProcessedTimestamp() {
        return lastProcessedTimestamp;
    }

    public void setLastProcessedTimestamp(Instant lastProcessedTimestamp) {
        this.lastProcessedTimestamp = lastProcessedTimestamp;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public void setInitialized(boolean initialized) {
        this.initialized = initialized;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
