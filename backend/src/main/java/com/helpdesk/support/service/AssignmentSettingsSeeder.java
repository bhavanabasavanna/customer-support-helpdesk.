package com.helpdesk.support.service;

import com.helpdesk.support.entity.AssignmentSettings;
import com.helpdesk.support.entity.enums.AssignmentMode;
import com.helpdesk.support.repository.AssignmentSettingsRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Ensures the single assignment_settings row exists, defaulting to MANUAL (existing behavior -
 * new tickets stay unassigned until a manager assigns them) so this feature is opt-in. Same
 * "runs every startup, no-ops once the row exists" pattern as AdminSeeder.
 */
@Component
public class AssignmentSettingsSeeder implements ApplicationRunner {

    private static final Long SETTINGS_ID = 1L;

    private final AssignmentSettingsRepository settingsRepository;

    public AssignmentSettingsSeeder(AssignmentSettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (settingsRepository.existsById(SETTINGS_ID)) {
            return;
        }
        AssignmentSettings settings = new AssignmentSettings();
        settings.setId(SETTINGS_ID);
        settings.setMode(AssignmentMode.MANUAL);
        settingsRepository.save(settings);
    }
}
