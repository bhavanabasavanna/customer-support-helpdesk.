package com.helpdesk.support.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One row per inbound email the system has already acted on - the source of truth for
 * duplicate prevention. A polling cycle (or a re-delivered webhook, later) that sees the
 * same message again looks it up here by {@link #internetMessageId}/{@link #providerMessageId}
 * before doing anything else; if it's already here, the message is skipped entirely rather
 * than creating a second ticket or a second comment. See EmailToTicketService for the check.
 */
@Entity
@Table(name = "processed_inbound_emails")
public class ProcessedInboundEmail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    // The RFC 5322 Message-ID header - stable across systems and the preferred dedup key.
    // Nullable because a malformed inbound message could theoretically be missing it, in
    // which case providerMessageId (Graph's own id) is used instead.
    @Column(name = "internet_message_id", unique = true)
    private String internetMessageId;

    // Graph's own message id for this mailbox - always present, used as a fallback dedup
    // key and for calling back into Graph (e.g. to mark the message read).
    @Column(name = "provider_message_id", nullable = false, unique = true)
    private String providerMessageId;

    @Column(name = "conversation_id")
    private String conversationId;

    @Column(name = "from_email", nullable = false)
    private String fromEmail;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    @PrePersist
    protected void onCreate() {
        this.processedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public void setTicket(Ticket ticket) {
        this.ticket = ticket;
    }

    public String getInternetMessageId() {
        return internetMessageId;
    }

    public void setInternetMessageId(String internetMessageId) {
        this.internetMessageId = internetMessageId;
    }

    public String getProviderMessageId() {
        return providerMessageId;
    }

    public void setProviderMessageId(String providerMessageId) {
        this.providerMessageId = providerMessageId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getFromEmail() {
        return fromEmail;
    }

    public void setFromEmail(String fromEmail) {
        this.fromEmail = fromEmail;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
