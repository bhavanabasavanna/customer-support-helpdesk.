package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUser;
import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.request.CreateAgentRequest;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.exception.ForbiddenException;
import com.helpdesk.support.service.AgentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * This app has no Spring Security filter chain - every admin-only endpoint gates itself with
 * {@code CurrentUserContext.requireAdmin()} as its first line (see JwtAuthFilter's javadoc for
 * why). These tests exercise that real mechanism directly - not a mock of it - by setting a
 * non-admin CurrentUser and calling the controller method exactly as JwtAuthFilter would have
 * left it for Spring MVC to invoke.
 */
class AgentControllerTest {

    private final AgentService agentService = mock(AgentService.class);
    private final AgentController controller = new AgentController(agentService);

    @AfterEach
    void clearCurrentUser() {
        CurrentUserContext.clear();
    }

    @Test
    void createAgent_nonAdminCaller_isForbidden() {
        CurrentUserContext.set(new CurrentUser(1L, "Some Agent", "agent@example.com", Role.SUPPORT_AGENT));
        CreateAgentRequest request = new CreateAgentRequest("New Agent", "new-agent@example.com", Role.SUPPORT_AGENT);

        assertThatThrownBy(() -> controller.createAgent(request)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(agentService);
    }

    @Test
    void resendInvite_nonAdminCaller_isForbidden() {
        CurrentUserContext.set(new CurrentUser(1L, "Some Agent", "agent@example.com", Role.SUPPORT_AGENT));

        assertThatThrownBy(() -> controller.resendInvite(5L)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(agentService);
    }
}
