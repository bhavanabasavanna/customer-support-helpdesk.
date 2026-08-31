package com.helpdesk.support.service;

import com.helpdesk.support.entity.AssignmentSettings;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.AssignmentMode;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.repository.AssignmentSettingsRepository;
import com.helpdesk.support.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Round-robin selection is deterministic (sorted-by-id order + a persisted pointer), never
 * random - these tests pin down that exact order, the wraparound, what happens when the
 * previously-assigned agent is no longer eligible, and that MANUAL mode / no active agents both
 * correctly resolve to "don't assign" rather than throwing or guessing.
 */
class AssignmentServiceTest {

    private final AssignmentSettingsRepository settingsRepository = mock(AssignmentSettingsRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AssignmentService service = new AssignmentService(settingsRepository, userRepository);

    @Test
    void manualMode_neverAssigns() {
        when(settingsRepository.findForUpdate()).thenReturn(Optional.of(settings(AssignmentMode.MANUAL, null)));

        User result = service.resolveAutoAssignee();

        assertThat(result).isNull();
        verify(userRepository, never()).findByRoleAndActiveTrueOrderByIdAsc(any());
    }

    @Test
    void roundRobin_noActiveAgents_returnsNull() {
        when(settingsRepository.findForUpdate()).thenReturn(Optional.of(settings(AssignmentMode.ROUND_ROBIN, null)));
        when(userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.SUPPORT_AGENT)).thenReturn(List.of());

        assertThat(service.resolveAutoAssignee()).isNull();
    }

    @Test
    void roundRobin_firstTicketEver_picksFirstAgentInIdOrder() {
        AssignmentSettings settings = settings(AssignmentMode.ROUND_ROBIN, null);
        when(settingsRepository.findForUpdate()).thenReturn(Optional.of(settings));
        User agentA = agent(1L), agentB = agent(2L);
        when(userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.SUPPORT_AGENT)).thenReturn(List.of(agentA, agentB));

        User result = service.resolveAutoAssignee();

        assertThat(result).isSameAs(agentA);
        assertThat(settings.getLastAssignedAgentId()).isEqualTo(1L);
        verify(settingsRepository).save(settings);
    }

    @Test
    void roundRobin_cyclesThroughAgentsInOrder_andWrapsAround() {
        User agentA = agent(1L), agentB = agent(2L), agentC = agent(3L);
        when(userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.SUPPORT_AGENT))
                .thenReturn(List.of(agentA, agentB, agentC));

        // Simulate four consecutive tickets: A, B, C, then wrap back to A.
        AssignmentSettings settings = settings(AssignmentMode.ROUND_ROBIN, null);
        when(settingsRepository.findForUpdate()).thenReturn(Optional.of(settings));
        assertThat(service.resolveAutoAssignee()).isSameAs(agentA);

        settings.setLastAssignedAgentId(1L);
        assertThat(service.resolveAutoAssignee()).isSameAs(agentB);

        settings.setLastAssignedAgentId(2L);
        assertThat(service.resolveAutoAssignee()).isSameAs(agentC);

        settings.setLastAssignedAgentId(3L);
        assertThat(service.resolveAutoAssignee()).isSameAs(agentA);
    }

    @Test
    void roundRobin_previouslyAssignedAgentNoLongerEligible_wrapsToStart() {
        // lastAssignedAgentId=99 doesn't match anyone currently active (e.g. deactivated since) -
        // wrapping to the start of the list is the documented, simplest safe default.
        AssignmentSettings settings = settings(AssignmentMode.ROUND_ROBIN, 99L);
        when(settingsRepository.findForUpdate()).thenReturn(Optional.of(settings));
        User agentA = agent(1L), agentB = agent(2L);
        when(userRepository.findByRoleAndActiveTrueOrderByIdAsc(Role.SUPPORT_AGENT)).thenReturn(List.of(agentA, agentB));

        assertThat(service.resolveAutoAssignee()).isSameAs(agentA);
    }

    private AssignmentSettings settings(AssignmentMode mode, Long lastAssignedAgentId) {
        AssignmentSettings settings = new AssignmentSettings();
        settings.setId(1L);
        settings.setMode(mode);
        settings.setLastAssignedAgentId(lastAssignedAgentId);
        return settings;
    }

    private User agent(Long id) {
        User user = new User();
        user.setId(id);
        user.setName("Agent " + id);
        user.setEmail("agent" + id + "@example.com");
        user.setRole(Role.SUPPORT_AGENT);
        user.setActive(true);
        return user;
    }
}
