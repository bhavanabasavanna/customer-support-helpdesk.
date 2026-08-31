package com.helpdesk.support.repository;

import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.enums.TicketPriority;
import com.helpdesk.support.entity.enums.TicketSource;
import com.helpdesk.support.entity.enums.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    @Query("SELECT t FROM Ticket t WHERE " +
            "(:status IS NULL OR t.status = :status) AND " +
            "(:priority IS NULL OR t.priority = :priority) AND " +
            "(:assignedAgentId IS NULL OR t.assignedAgent.id = :assignedAgentId) AND " +
            "(:source IS NULL OR t.source = :source) " +
            "ORDER BY t.updatedAt DESC")
    List<Ticket> search(@Param("status") TicketStatus status,
                         @Param("priority") TicketPriority priority,
                         @Param("assignedAgentId") Long assignedAgentId,
                         @Param("source") TicketSource source);

    Optional<Ticket> findByTicketNumber(String ticketNumber);

    Optional<Ticket> findByGraphConversationId(String graphConversationId);

    // Candidate pool for TicketCorrelationService - active (not resolved/closed), recent tickets
    // only. Kept here as a plain derived query rather than a @Query so the ordering/filtering
    // stays obvious at the call site.
    List<Ticket> findByStatusInAndCreatedAtAfterOrderByCreatedAtDesc(List<TicketStatus> statuses, Instant after);

    // Used only when deleting a ticket - clears the "possible duplicate" hint on any OTHER ticket
    // that pointed at it, so that self-referencing FK never blocks the delete. The hint is purely
    // an admin-review nicety, safe to drop once its target no longer exists.
    @Modifying
    @Query("UPDATE Ticket t SET t.possibleDuplicateOfTicketId = NULL WHERE t.possibleDuplicateOfTicketId = :ticketId")
    void clearPossibleDuplicateReferencesTo(@Param("ticketId") Long ticketId);

    @Query("SELECT t.assignedAgent.id AS agentId, COUNT(t) AS openCount FROM Ticket t " +
            "WHERE t.assignedAgent IS NOT NULL AND t.status NOT IN :closedStatuses " +
            "GROUP BY t.assignedAgent.id")
    List<AgentOpenTicketCount> countOpenTicketsGroupedByAgent(@Param("closedStatuses") List<TicketStatus> closedStatuses);

    interface AgentOpenTicketCount {
        Long getAgentId();
        Long getOpenCount();
    }
}
