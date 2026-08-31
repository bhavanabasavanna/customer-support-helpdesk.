package com.helpdesk.support.repository;

import com.helpdesk.support.entity.AssignmentSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface AssignmentSettingsRepository extends JpaRepository<AssignmentSettings, Long> {

    /**
     * Locks the single settings row for the duration of the caller's transaction, so two
     * concurrent ticket creations resolving "the next round-robin agent" can't both read the
     * same lastAssignedAgentId and hand the same ticket count to the same agent.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM AssignmentSettings s WHERE s.id = 1")
    Optional<AssignmentSettings> findForUpdate();
}
