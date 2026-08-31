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
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * An ADDITIONAL person who reported a ticket's underlying issue - never the primary requester,
 * which stays exclusively {@link Ticket#getCustomer()}. Created only by
 * {@code TicketService#linkAdditionalReporter} when {@code TicketCorrelationService} decides,
 * with high confidence, that a brand-new inbound email describes the same issue as an
 * already-active ticket. The unique constraint makes re-linking the same reporter to the same
 * ticket a safe no-op rather than a growing list of duplicate rows.
 */
@Entity
@Table(name = "ticket_reporters", uniqueConstraints = @UniqueConstraint(columnNames = {"ticket_id", "reporter_id"}))
public class TicketReporter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @Column(name = "reported_at", nullable = false, updatable = false)
    private Instant reportedAt;

    @PrePersist
    protected void onCreate() {
        this.reportedAt = Instant.now();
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

    public User getReporter() {
        return reporter;
    }

    public void setReporter(User reporter) {
        this.reporter = reporter;
    }

    public Instant getReportedAt() {
        return reportedAt;
    }
}
