package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.response.NotificationResponse;
import com.helpdesk.support.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<List<NotificationResponse>> getNotifications() {
        Long userId = CurrentUserContext.require().id();
        return ResponseEntity.ok(notificationService.list(userId));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationResponse> markRead(@PathVariable Long id) {
        Long userId = CurrentUserContext.require().id();
        return ResponseEntity.ok(notificationService.markRead(userId, id));
    }
}
