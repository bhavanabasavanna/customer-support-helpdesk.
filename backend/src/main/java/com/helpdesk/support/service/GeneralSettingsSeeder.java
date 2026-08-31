package com.helpdesk.support.service;

import com.helpdesk.support.config.GmailProperties;
import com.helpdesk.support.entity.GeneralSettings;
import com.helpdesk.support.repository.GeneralSettingsRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Ensures the single general_settings row exists. Same "runs every startup, no-ops once the row
 * exists" pattern as AssignmentSettingsSeeder/AdminSeeder. Seeds Support Email from the already-
 * configured Gmail support mailbox when one exists, rather than leaving it blank - reusing real
 * configuration instead of inventing a placeholder value.
 */
@Component
public class GeneralSettingsSeeder implements ApplicationRunner {

    private static final Long SETTINGS_ID = 1L;

    private final GeneralSettingsRepository settingsRepository;
    private final GmailProperties gmailProperties;

    public GeneralSettingsSeeder(GeneralSettingsRepository settingsRepository, GmailProperties gmailProperties) {
        this.settingsRepository = settingsRepository;
        this.gmailProperties = gmailProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (settingsRepository.existsById(SETTINGS_ID)) {
            return;
        }
        GeneralSettings settings = new GeneralSettings();
        settings.setId(SETTINGS_ID);
        settings.setSupportDeskName("Helpdesk");
        settings.setOrganizationName("Helpdesk");
        settings.setSupportEmail(gmailProperties.isConfigured() ? gmailProperties.getSupportMailbox() : null);
        settings.setDefaultTimezone("UTC");
        settingsRepository.save(settings);
    }
}
