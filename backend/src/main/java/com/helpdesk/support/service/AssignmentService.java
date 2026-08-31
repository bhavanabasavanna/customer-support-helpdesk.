package com.helpdesk.support.service;

import com.helpdesk.support.dto.response.AssignmentSettingsResponse;
import com.helpdesk.support.entity.AssignmentSettings;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.AssignmentMode;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.repository.AssignmentSettingsRepository;
import com.helpdesk.support.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Round-robin ticket assignment. {@link #resolveAutoAssignee()} is always called from within an
 * already-open ticket-creation transaction (TicketService), so the pessimistic lock
 * {@link com.helpdesk.support.repository.AssignmentSettingsRepository#findForUpdate()} takes is
 * held until that whole transaction commits - exactly what makes two concurrent ticket creations
 * unable to both read the same "next" agent and double up on them.
 */
@Service
@Transactional
public class AssignmentService {

    private static final Long SETTINGS_ID = 1L;

    private final AssignmentSettingsRepository settingsRepository;
    private final UserRepository userRepository;

    public AssignmentService(AssignmentSettingsRepository settingsRepository, UserRepository userRepository) {
        this.settingsRepository = settingsRepository;
        this.userRepository = userRepository;
    }

    /**
     * Returns the next eligible active SUPPORT_AGENT in round-robin order, or {@code null} if
     * assignment mode is MANUAL or there are no active agents. Never guesses/randomizes - the
     * order is always "active agents sorted by id" with a persisted pointer to the last pick.
     */
    public User resolveAutoAssignee() {
        AssignmentSettings settings = settingsRepository.findForUpdate()
                .orElseThrow(() -> new IllegalStateException(
                        "assignment_settings row is missing - AssignmentSettingsSeeder should have created it at startup"));
        if (settings.getMode() != AssignmentMode.ROUND_ROBIN) {
            return null;
        }

        List<User> eligibleAgents = userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.SUPPORT_AGENT);
        if (eligibleAgents.isEmpty()) {
            return null;
        }

        User next = pickNext(eligibleAgents, settings.getLastAssignedAgentId());
        settings.setLastAssignedAgentId(next.getId());
        settingsRepository.save(settings);
        return next;
    }

    @Transactional(readOnly = true)
    public AssignmentSettingsResponse getSettings() {
        return toResponse(currentSettings());
    }

    public AssignmentSettingsResponse updateMode(AssignmentMode mode) {
        AssignmentSettings settings = currentSettings();
        settings.setMode(mode);
        return toResponse(settingsRepository.save(settings));
    }

    private AssignmentSettings currentSettings() {
        return settingsRepository.findById(SETTINGS_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "assignment_settings row is missing - AssignmentSettingsSeeder should have created it at startup"));
    }

    private User pickNext(List<User> agents, Long lastAssignedAgentId) {
        if (lastAssignedAgentId == null) {
            return agents.get(0);
        }
        int lastIndex = -1;
        for (int i = 0; i < agents.size(); i++) {
            if (agents.get(i).getId().equals(lastAssignedAgentId)) {
                lastIndex = i;
                break;
            }
        }
        // lastIndex stays -1 if the previously-assigned agent is no longer eligible (deactivated
        // since) - wrapping to the start is the simplest safe default rather than guessing where
        // they would have sorted into the current list.
        int nextIndex = (lastIndex + 1) % agents.size();
        return agents.get(nextIndex);
    }

    private AssignmentSettingsResponse toResponse(AssignmentSettings settings) {
        return new AssignmentSettingsResponse(settings.getMode());
    }
}
