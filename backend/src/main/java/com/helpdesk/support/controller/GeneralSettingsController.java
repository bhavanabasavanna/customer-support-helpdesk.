package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.request.UpdateGeneralSettingsRequest;
import com.helpdesk.support.dto.response.GeneralSettingsResponse;
import com.helpdesk.support.service.GeneralSettingsService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings/general")
public class GeneralSettingsController {

    private final GeneralSettingsService generalSettingsService;

    public GeneralSettingsController(GeneralSettingsService generalSettingsService) {
        this.generalSettingsService = generalSettingsService;
    }

    @GetMapping
    public ResponseEntity<GeneralSettingsResponse> getSettings() {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(generalSettingsService.getSettings());
    }

    @PutMapping
    public ResponseEntity<GeneralSettingsResponse> updateSettings(@Valid @RequestBody UpdateGeneralSettingsRequest request) {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(generalSettingsService.updateSettings(request));
    }
}
