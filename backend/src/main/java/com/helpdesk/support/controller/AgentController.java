package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.request.CreateAgentRequest;
import com.helpdesk.support.dto.request.UpdateAgentRequest;
import com.helpdesk.support.dto.response.AgentInvitationResponse;
import com.helpdesk.support.dto.response.AgentResponse;
import com.helpdesk.support.service.AgentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ADMIN-only agent management. Distinct from GET /api/users (which stays open to any
 * authenticated user, for assignment/customer dropdowns) - this returns a richer,
 * agent-management-specific shape and lets an admin create/edit/deactivate accounts.
 */
@RestController
@RequestMapping("/api/agents")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @GetMapping
    public ResponseEntity<List<AgentResponse>> getAgents() {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(agentService.getAgents());
    }

    @GetMapping("/{id}")
    public ResponseEntity<AgentResponse> getAgent(@PathVariable Long id) {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(agentService.getAgent(id));
    }

    @PostMapping
    public ResponseEntity<AgentInvitationResponse> createAgent(@Valid @RequestBody CreateAgentRequest request) {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.status(HttpStatus.CREATED).body(agentService.createAgent(request));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<AgentResponse> updateAgent(@PathVariable Long id, @RequestBody UpdateAgentRequest request) {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(agentService.updateAgent(id, request));
    }

    @PostMapping("/{id}/resend-invite")
    public ResponseEntity<AgentInvitationResponse> resendInvite(@PathVariable Long id) {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(agentService.resendInvite(id));
    }
}
