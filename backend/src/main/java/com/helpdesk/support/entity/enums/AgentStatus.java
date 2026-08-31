package com.helpdesk.support.entity.enums;

/**
 * Derived, never persisted - see {@code AgentService.computeStatus}. {@code User} only stores
 * {@code active} plus the invite fields; this enum exists purely so the API/UI has one clear
 * tri-state value instead of making every caller re-derive "invited vs active" from
 * {@code active} + "is passwordHash null" itself.
 */
public enum AgentStatus {
    INVITED,
    ACTIVE,
    INACTIVE
}
