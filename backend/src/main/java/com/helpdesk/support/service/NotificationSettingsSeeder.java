package com.helpdesk.support.service;

import com.helpdesk.support.entity.NotificationSettings;
import com.helpdesk.support.repository.NotificationSettingsRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Ensures the single notification_settings row exists, all flags defaulting true (the entity's
 * own field defaults) - existing notification behavior, unchanged. Same "runs every startup,
 * no-ops once the row exists" pattern as AssignmentSettingsSeeder/AdminSeeder.
 */
@Component
public class NotificationSettingsSeeder implements ApplicationRunner {

    private static final Long SETTINGS_ID = 1L;

    private final NotificationSettingsRepository settingsRepository;

    public NotificationSettingsSeeder(NotificationSettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (settingsRepository.existsById(SETTINGS_ID)) {
            return;
        }
        NotificationSettings settings = new NotificationSettings();
        settings.setId(SETTINGS_ID);
        settingsRepository.save(settings);
    }
}
