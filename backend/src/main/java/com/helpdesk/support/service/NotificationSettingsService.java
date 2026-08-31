package com.helpdesk.support.service;

import com.helpdesk.support.dto.request.UpdateNotificationSettingsRequest;
import com.helpdesk.support.dto.response.NotificationSettingsResponse;
import com.helpdesk.support.entity.NotificationSettings;
import com.helpdesk.support.repository.NotificationSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Backs the Settings page's Notifications tab AND is consulted directly by
 * {@link TicketService} before it publishes each of the five gated notification emails - a
 * toggle here has a real effect, not just a persisted-and-ignored preference. Every flag defaults
 * true (see NotificationSettingsSeeder), so out of the box every gate below evaluates exactly the
 * way TicketService behaved before these toggles existed.
 */
@Service
@Transactional
public class NotificationSettingsService {

    private static final Long SETTINGS_ID = 1L;

    private final NotificationSettingsRepository settingsRepository;

    public NotificationSettingsService(NotificationSettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    @Transactional(readOnly = true)
    public NotificationSettingsResponse getSettings() {
        return toResponse(currentSettings());
    }

    public NotificationSettingsResponse updateSettings(UpdateNotificationSettingsRequest request) {
        NotificationSettings settings = currentSettings();
        settings.setNotifyAgentOnAssignment(request.notifyAgentOnAssignment());
        settings.setNotifyCustomerOnTicketCreated(request.notifyCustomerOnTicketCreated());
        settings.setNotifyCustomerOnAgentReply(request.notifyCustomerOnAgentReply());
        settings.setNotifyCustomerOnResolved(request.notifyCustomerOnResolved());
        settings.setNotifyCustomerOnClosed(request.notifyCustomerOnClosed());
        settings.setNotifyReporterOnLinkedReport(request.notifyReporterOnLinkedReport());
        return toResponse(settingsRepository.save(settings));
    }

    @Transactional(readOnly = true)
    public boolean isAgentAssignmentNotificationEnabled() {
        return currentSettings().isNotifyAgentOnAssignment();
    }

    @Transactional(readOnly = true)
    public boolean isCustomerTicketCreatedNotificationEnabled() {
        return currentSettings().isNotifyCustomerOnTicketCreated();
    }

    @Transactional(readOnly = true)
    public boolean isCustomerAgentReplyNotificationEnabled() {
        return currentSettings().isNotifyCustomerOnAgentReply();
    }

    @Transactional(readOnly = true)
    public boolean isCustomerResolvedNotificationEnabled() {
        return currentSettings().isNotifyCustomerOnResolved();
    }

    @Transactional(readOnly = true)
    public boolean isCustomerClosedNotificationEnabled() {
        return currentSettings().isNotifyCustomerOnClosed();
    }

    @Transactional(readOnly = true)
    public boolean isReporterLinkedNotificationEnabled() {
        return currentSettings().isNotifyReporterOnLinkedReport();
    }

    private NotificationSettings currentSettings() {
        return settingsRepository.findById(SETTINGS_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "notification_settings row is missing - NotificationSettingsSeeder should have created it at startup"));
    }

    private NotificationSettingsResponse toResponse(NotificationSettings settings) {
        return new NotificationSettingsResponse(settings.isNotifyAgentOnAssignment(), settings.isNotifyCustomerOnTicketCreated(),
                settings.isNotifyCustomerOnAgentReply(), settings.isNotifyCustomerOnResolved(), settings.isNotifyCustomerOnClosed(),
                settings.isNotifyReporterOnLinkedReport());
    }
}
