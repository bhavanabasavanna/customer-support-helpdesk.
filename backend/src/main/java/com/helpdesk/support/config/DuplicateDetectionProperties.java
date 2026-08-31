package com.helpdesk.support.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tunable thresholds for {@code TicketCorrelationService} - see its class javadoc for what each
 * one controls. All have safe, conservative defaults so the feature works out of the box without
 * any environment configuration.
 */
@ConfigurationProperties(prefix = "app.duplicate-detection")
public class DuplicateDetectionProperties {

    /** How many days back to search for an active ticket a new email might belong to. */
    private int windowDays = 7;

    /** Confidence at/above which a match is treated as SAME_BUSINESS_ISSUE (auto-linked). */
    private double highConfidenceThreshold = 0.85;

    /** Confidence at/above which a match is treated as POSSIBLE_DUPLICATE (flagged, not merged). */
    private double mediumConfidenceThreshold = 0.5;

    /** Safety cap on how many active tickets a single inbound email is compared against. */
    private int maxCandidates = 50;

    public int getWindowDays() {
        return windowDays;
    }

    public void setWindowDays(int windowDays) {
        this.windowDays = windowDays;
    }

    public double getHighConfidenceThreshold() {
        return highConfidenceThreshold;
    }

    public void setHighConfidenceThreshold(double highConfidenceThreshold) {
        this.highConfidenceThreshold = highConfidenceThreshold;
    }

    public double getMediumConfidenceThreshold() {
        return mediumConfidenceThreshold;
    }

    public void setMediumConfidenceThreshold(double mediumConfidenceThreshold) {
        this.mediumConfidenceThreshold = mediumConfidenceThreshold;
    }

    public int getMaxCandidates() {
        return maxCandidates;
    }

    public void setMaxCandidates(int maxCandidates) {
        this.maxCandidates = maxCandidates;
    }
}
