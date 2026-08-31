package com.helpdesk.support.entity;

import com.helpdesk.support.entity.enums.CorrelationMatchType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * Audit trail for every same-issue correlation decision {@code TicketCorrelationService} makes
 * for a brand-new inbound email - one row per decision, including {@code NO_MATCH}, so "why
 * wasn't this linked to ticket X" is always answerable later. Only ever written by
 * {@code TicketCorrelationService.recordDecision}; never updated or deleted. Deliberately stores
 * no message body/content - only ids, the decision, its confidence, and short human-readable
 * reasons - so this table can never itself become a place secrets or full inbound content leak
 * out through.
 */
@Entity
@Table(name = "ticket_correlation_logs")
public class TicketCorrelationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inbound_message_id", nullable = false)
    private String inboundMessageId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "matched_ticket_id")
    private Ticket matchedTicket;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false)
    private CorrelationMatchType matchType;

    @Column(nullable = false)
    private double confidence;

    @Column(columnDefinition = "TEXT")
    private String reasons;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getInboundMessageId() {
        return inboundMessageId;
    }

    public void setInboundMessageId(String inboundMessageId) {
        this.inboundMessageId = inboundMessageId;
    }

    public Ticket getMatchedTicket() {
        return matchedTicket;
    }

    public void setMatchedTicket(Ticket matchedTicket) {
        this.matchedTicket = matchedTicket;
    }

    public CorrelationMatchType getMatchType() {
        return matchType;
    }

    public void setMatchType(CorrelationMatchType matchType) {
        this.matchType = matchType;
    }

    public double getConfidence() {
        return confidence;
    }

    public void setConfidence(double confidence) {
        this.confidence = confidence;
    }

    public String getReasons() {
        return reasons;
    }

    public void setReasons(String reasons) {
        this.reasons = reasons;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
