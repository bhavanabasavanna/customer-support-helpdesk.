package com.helpdesk.support.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A single fixed-id (1) row, same pattern as {@link AssignmentSettings} - see
 * GeneralSettingsSeeder for the one-time defaults.
 */
@Entity
@Table(name = "general_settings")
public class GeneralSettings {

    @Id
    private Long id;

    @Column(name = "support_desk_name", nullable = false)
    private String supportDeskName;

    @Column(name = "organization_name", nullable = false)
    private String organizationName;

    @Column(name = "support_email")
    private String supportEmail;

    @Column(name = "default_timezone", nullable = false)
    private String defaultTimezone;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSupportDeskName() {
        return supportDeskName;
    }

    public void setSupportDeskName(String supportDeskName) {
        this.supportDeskName = supportDeskName;
    }

    public String getOrganizationName() {
        return organizationName;
    }

    public void setOrganizationName(String organizationName) {
        this.organizationName = organizationName;
    }

    public String getSupportEmail() {
        return supportEmail;
    }

    public void setSupportEmail(String supportEmail) {
        this.supportEmail = supportEmail;
    }

    public String getDefaultTimezone() {
        return defaultTimezone;
    }

    public void setDefaultTimezone(String defaultTimezone) {
        this.defaultTimezone = defaultTimezone;
    }
}
