package com.helpdesk.support.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A single fixed-id (1) row, same pattern as {@link AssignmentSettings}. Every flag defaults to
 * {@code true} (see NotificationSettingsSeeder) - that's the exact behavior TicketService already
 * had before these toggles existed, so seeding anything else would silently change existing
 * behavior on upgrade.
 */
@Entity
@Table(name = "notification_settings")
public class NotificationSettings {

    @Id
    private Long id;

    @Column(name = "notify_agent_on_assignment", nullable = false)
    private boolean notifyAgentOnAssignment = true;

    @Column(name = "notify_customer_on_ticket_created", nullable = false)
    private boolean notifyCustomerOnTicketCreated = true;

    @Column(name = "notify_customer_on_agent_reply", nullable = false)
    private boolean notifyCustomerOnAgentReply = true;

    @Column(name = "notify_customer_on_resolved", nullable = false)
    private boolean notifyCustomerOnResolved = true;

    @Column(name = "notify_customer_on_closed", nullable = false)
    private boolean notifyCustomerOnClosed = true;

    // columnDefinition carries an explicit SQL default: ddl-auto=update issues a plain ALTER
    // TABLE ... ADD COLUMN ... NOT NULL for a new field, which Postgres rejects outright on a
    // table that already has rows (there's always exactly one, id=1) unless the new column has
    // a default to backfill existing rows with - every other field on this entity was present
    // since the table's original creation and never hit this, but any NEW boolean added here in
    // the future needs the same treatment.
    @Column(name = "notify_reporter_on_linked_report", nullable = false, columnDefinition = "boolean not null default true")
    private boolean notifyReporterOnLinkedReport = true;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public boolean isNotifyAgentOnAssignment() {
        return notifyAgentOnAssignment;
    }

    public void setNotifyAgentOnAssignment(boolean notifyAgentOnAssignment) {
        this.notifyAgentOnAssignment = notifyAgentOnAssignment;
    }

    public boolean isNotifyCustomerOnTicketCreated() {
        return notifyCustomerOnTicketCreated;
    }

    public void setNotifyCustomerOnTicketCreated(boolean notifyCustomerOnTicketCreated) {
        this.notifyCustomerOnTicketCreated = notifyCustomerOnTicketCreated;
    }

    public boolean isNotifyCustomerOnAgentReply() {
        return notifyCustomerOnAgentReply;
    }

    public void setNotifyCustomerOnAgentReply(boolean notifyCustomerOnAgentReply) {
        this.notifyCustomerOnAgentReply = notifyCustomerOnAgentReply;
    }

    public boolean isNotifyCustomerOnResolved() {
        return notifyCustomerOnResolved;
    }

    public void setNotifyCustomerOnResolved(boolean notifyCustomerOnResolved) {
        this.notifyCustomerOnResolved = notifyCustomerOnResolved;
    }

    public boolean isNotifyCustomerOnClosed() {
        return notifyCustomerOnClosed;
    }

    public void setNotifyCustomerOnClosed(boolean notifyCustomerOnClosed) {
        this.notifyCustomerOnClosed = notifyCustomerOnClosed;
    }

    public boolean isNotifyReporterOnLinkedReport() {
        return notifyReporterOnLinkedReport;
    }

    public void setNotifyReporterOnLinkedReport(boolean notifyReporterOnLinkedReport) {
        this.notifyReporterOnLinkedReport = notifyReporterOnLinkedReport;
    }
}
