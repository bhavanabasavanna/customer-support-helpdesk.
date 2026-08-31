package com.helpdesk.support.service;

import com.helpdesk.support.dto.request.UpdateGeneralSettingsRequest;
import com.helpdesk.support.dto.response.GeneralSettingsResponse;
import com.helpdesk.support.entity.GeneralSettings;
import com.helpdesk.support.repository.GeneralSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GeneralSettingsService {

    private static final Long SETTINGS_ID = 1L;

    private final GeneralSettingsRepository settingsRepository;

    public GeneralSettingsService(GeneralSettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    @Transactional(readOnly = true)
    public GeneralSettingsResponse getSettings() {
        return toResponse(currentSettings());
    }

    public GeneralSettingsResponse updateSettings(UpdateGeneralSettingsRequest request) {
        GeneralSettings settings = currentSettings();
        settings.setSupportDeskName(request.supportDeskName().trim());
        settings.setOrganizationName(request.organizationName().trim());
        settings.setSupportEmail(request.supportEmail() != null && !request.supportEmail().isBlank() ? request.supportEmail().trim() : null);
        settings.setDefaultTimezone(request.defaultTimezone().trim());
        return toResponse(settingsRepository.save(settings));
    }

    private GeneralSettings currentSettings() {
        return settingsRepository.findById(SETTINGS_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "general_settings row is missing - GeneralSettingsSeeder should have created it at startup"));
    }

    private GeneralSettingsResponse toResponse(GeneralSettings settings) {
        return new GeneralSettingsResponse(settings.getSupportDeskName(), settings.getOrganizationName(),
                settings.getSupportEmail(), settings.getDefaultTimezone());
    }
}
