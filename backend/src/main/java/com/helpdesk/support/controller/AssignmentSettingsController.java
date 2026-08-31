package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.request.UpdateAssignmentSettingsRequest;
import com.helpdesk.support.dto.response.AssignmentSettingsResponse;
import com.helpdesk.support.service.AssignmentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings/assignment")
public class AssignmentSettingsController {

    private final AssignmentService assignmentService;

    public AssignmentSettingsController(AssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @GetMapping
    public ResponseEntity<AssignmentSettingsResponse> getSettings() {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(assignmentService.getSettings());
    }

    @PutMapping
    public ResponseEntity<AssignmentSettingsResponse> updateSettings(@Valid @RequestBody UpdateAssignmentSettingsRequest request) {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(assignmentService.updateMode(request.mode()));
    }
}
