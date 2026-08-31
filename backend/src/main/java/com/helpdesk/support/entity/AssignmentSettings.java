package com.helpdesk.support.entity;

import com.helpdesk.support.entity.enums.AssignmentMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A single fixed-id (1) row holding the whole application's ticket-assignment configuration.
 * {@code lastAssignedAgentId} is the round-robin pointer - see AssignmentService, which reads
 * and updates this row under a pessimistic lock so concurrent ticket creation can't race to the
 * same "next" agent.
 */
@Entity
@Table(name = "assignment_settings")
public class AssignmentSettings {

    @Id
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AssignmentMode mode;

    @Column(name = "last_assigned_agent_id")
    private Long lastAssignedAgentId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public AssignmentMode getMode() {
        return mode;
    }

    public void setMode(AssignmentMode mode) {
        this.mode = mode;
    }

    public Long getLastAssignedAgentId() {
        return lastAssignedAgentId;
    }

    public void setLastAssignedAgentId(Long lastAssignedAgentId) {
        this.lastAssignedAgentId = lastAssignedAgentId;
    }
}
