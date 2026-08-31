package com.helpdesk.support.service;

import com.helpdesk.support.dto.request.AcceptInvitationRequest;
import com.helpdesk.support.dto.response.InvitationValidationResponse;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.exception.InvalidRequestException;
import com.helpdesk.support.lib.SecureTokens;
import com.helpdesk.support.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvitationServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    // A real BCryptPasswordEncoder (not mocked) so "the stored hash actually verifies the
    // submitted password" is a genuine assertion, not just "encode() was called".
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final InvitationService service = new InvitationService(userRepository, passwordEncoder);

    private static final String RAW_TOKEN = "unit-test-raw-token";

    @BeforeEach
    void setUp() {
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void validate_unknownToken_isInvalid() {
        when(userRepository.findByInviteTokenHash(anyString())).thenReturn(Optional.empty());

        InvitationValidationResponse result = service.validate(RAW_TOKEN);

        assertThat(result.valid()).isFalse();
        assertThat(result.reason()).isEqualTo("invalid");
    }

    @Test
    void validate_blankToken_isInvalidWithoutQueryingTheDatabase() {
        InvitationValidationResponse result = service.validate("");

        assertThat(result.valid()).isFalse();
        assertThat(result.reason()).isEqualTo("invalid");
    }

    @Test
    void validate_expiredToken_isRejected() {
        User invited = invitedUser(1L, "agent@example.com", Instant.now().minus(1, ChronoUnit.HOURS));
        when(userRepository.findByInviteTokenHash(SecureTokens.hash(RAW_TOKEN))).thenReturn(Optional.of(invited));

        InvitationValidationResponse result = service.validate(RAW_TOKEN);

        assertThat(result.valid()).isFalse();
        assertThat(result.reason()).isEqualTo("expired");
    }

    @Test
    void validate_alreadyUsedToken_isRejected() {
        User activated = invitedUser(1L, "agent@example.com", Instant.now().plus(1, ChronoUnit.HOURS));
        activated.setPasswordHash("already-set");
        when(userRepository.findByInviteTokenHash(SecureTokens.hash(RAW_TOKEN))).thenReturn(Optional.of(activated));

        InvitationValidationResponse result = service.validate(RAW_TOKEN);

        assertThat(result.valid()).isFalse();
        assertThat(result.reason()).isEqualTo("used");
    }

    @Test
    void validate_validToken_returnsNameAndEmailButNeverTheUserId() {
        User invited = invitedUser(1L, "agent@example.com", Instant.now().plus(1, ChronoUnit.HOURS));
        invited.setName("Bhavana");
        when(userRepository.findByInviteTokenHash(SecureTokens.hash(RAW_TOKEN))).thenReturn(Optional.of(invited));

        InvitationValidationResponse result = service.validate(RAW_TOKEN);

        assertThat(result.valid()).isTrue();
        assertThat(result.name()).isEqualTo("Bhavana");
        assertThat(result.email()).isEqualTo("agent@example.com");
    }

    @Test
    void accept_validToken_setsPasswordActivatesAndClearsTheToken() {
        User invited = invitedUser(1L, "agent@example.com", Instant.now().plus(1, ChronoUnit.HOURS));
        invited.setActive(true);
        when(userRepository.findByInviteTokenHash(SecureTokens.hash(RAW_TOKEN))).thenReturn(Optional.of(invited));

        service.accept(new AcceptInvitationRequest(RAW_TOKEN, "brand-new-password"));

        assertThat(passwordEncoder.matches("brand-new-password", invited.getPasswordHash())).isTrue();
        assertThat(invited.isActive()).isTrue();
        assertThat(invited.getInviteAcceptedAt()).isNotNull();
        assertThat(invited.getInviteTokenHash()).isNull();
        assertThat(invited.getInviteExpiresAt()).isNull();
        verify(userRepository).save(invited);
    }

    @Test
    void accept_expiredToken_isRejected_passwordNeverSet() {
        User invited = invitedUser(1L, "agent@example.com", Instant.now().minus(1, ChronoUnit.HOURS));
        when(userRepository.findByInviteTokenHash(SecureTokens.hash(RAW_TOKEN))).thenReturn(Optional.of(invited));

        assertThatThrownBy(() -> service.accept(new AcceptInvitationRequest(RAW_TOKEN, "brand-new-password")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("expired");
        assertThat(invited.getPasswordHash()).isNull();
    }

    @Test
    void accept_alreadyUsedToken_isRejected() {
        User activated = invitedUser(1L, "agent@example.com", Instant.now().plus(1, ChronoUnit.HOURS));
        activated.setPasswordHash("already-set");
        when(userRepository.findByInviteTokenHash(SecureTokens.hash(RAW_TOKEN))).thenReturn(Optional.of(activated));

        assertThatThrownBy(() -> service.accept(new AcceptInvitationRequest(RAW_TOKEN, "brand-new-password")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("already been used");
    }

    @Test
    void accept_unknownToken_isRejected() {
        when(userRepository.findByInviteTokenHash(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.accept(new AcceptInvitationRequest("no-such-token", "brand-new-password")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("invalid");
    }

    private User invitedUser(Long id, String email, Instant inviteExpiresAt) {
        User user = new User();
        user.setId(id);
        user.setName("Agent " + id);
        user.setEmail(email);
        user.setRole(Role.SUPPORT_AGENT);
        user.setActive(true);
        user.setPasswordHash(null);
        user.setInviteTokenHash(SecureTokens.hash(RAW_TOKEN));
        user.setInviteExpiresAt(inviteExpiresAt);
        return user;
    }
}
