package com.helpdesk.support.repository;

import com.helpdesk.support.entity.GeneralSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GeneralSettingsRepository extends JpaRepository<GeneralSettings, Long> {
}
