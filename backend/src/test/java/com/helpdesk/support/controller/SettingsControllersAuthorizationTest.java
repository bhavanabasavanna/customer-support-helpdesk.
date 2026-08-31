package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUser;
import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.exception.ForbiddenException;
import com.helpdesk.support.service.EmailSettingsService;
import com.helpdesk.support.service.GeneralSettingsService;
import com.helpdesk.support.service.NotificationSettingsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Every Settings sub-resource (General/Notifications/Email) gates itself with
 * {@code CurrentUserContext.requireAdmin()}, same convention as AgentController/
 * AssignmentSettingsController - see AgentControllerTest's javadoc for why this calls the
 * controller method directly rather than mocking the check.
 */
class SettingsControllersAuthorizationTest {

    @BeforeEach
    void setNonAdminCurrentUser() {
        CurrentUserContext.set(new CurrentUser(1L, "Some Agent", "agent@example.com", Role.SUPPORT_AGENT));
    }

    @AfterEach
    void clearCurrentUser() {
        CurrentUserContext.clear();
    }

    @Test
    void generalSettings_getAndUpdate_requireAdmin() {
        GeneralSettingsService service = mock(GeneralSettingsService.class);
        GeneralSettingsController controller = new GeneralSettingsController(service);

        assertThatThrownBy(controller::getSettings).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> controller.updateSettings(null)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(service);
    }

    @Test
    void notificationSettings_getAndUpdate_requireAdmin() {
        NotificationSettingsService service = mock(NotificationSettingsService.class);
        NotificationSettingsController controller = new NotificationSettingsController(service);

        assertThatThrownBy(controller::getSettings).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> controller.updateSettings(null)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(service);
    }

    @Test
    void emailSettings_get_requiresAdmin() {
        EmailSettingsService service = mock(EmailSettingsService.class);
        EmailSettingsController controller = new EmailSettingsController(service);

        assertThatThrownBy(controller::getSettings).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(service);
    }
}
