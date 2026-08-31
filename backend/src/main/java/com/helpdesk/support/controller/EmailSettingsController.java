package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.response.EmailSettingsResponse;
import com.helpdesk.support.service.EmailSettingsService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only - see EmailSettingsService's javadoc for why there's no PUT here. */
@RestController
@RequestMapping("/api/settings/email")
public class EmailSettingsController {

    private final EmailSettingsService emailSettingsService;

    public EmailSettingsController(EmailSettingsService emailSettingsService) {
        this.emailSettingsService = emailSettingsService;
    }

    @GetMapping
    public ResponseEntity<EmailSettingsResponse> getSettings() {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(emailSettingsService.getSettings());
    }
}
