package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.request.UpdateNotificationSettingsRequest;
import com.helpdesk.support.dto.response.NotificationSettingsResponse;
import com.helpdesk.support.service.NotificationSettingsService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings/notifications")
public class NotificationSettingsController {

    private final NotificationSettingsService notificationSettingsService;

    public NotificationSettingsController(NotificationSettingsService notificationSettingsService) {
        this.notificationSettingsService = notificationSettingsService;
    }

    @GetMapping
    public ResponseEntity<NotificationSettingsResponse> getSettings() {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(notificationSettingsService.getSettings());
    }

    @PutMapping
    public ResponseEntity<NotificationSettingsResponse> updateSettings(@Valid @RequestBody UpdateNotificationSettingsRequest request) {
        CurrentUserContext.requireAdmin();
        return ResponseEntity.ok(notificationSettingsService.updateSettings(request));
    }
}
