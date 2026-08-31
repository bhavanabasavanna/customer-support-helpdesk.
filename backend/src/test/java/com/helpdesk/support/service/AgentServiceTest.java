package com.helpdesk.support.service;

import com.helpdesk.support.config.AppFrontendProperties;
import com.helpdesk.support.dto.request.CreateAgentRequest;
import com.helpdesk.support.dto.response.AgentInvitationResponse;
import com.helpdesk.support.email.EmailSendException;
import com.helpdesk.support.email.EmailService;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.AgentStatus;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.exception.InvalidRequestException;
import com.helpdesk.support.repository.TicketRepository;
import com.helpdesk.support.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The agent invitation flow specifically - see AgentService's class javadoc for the full design.
 * {@link InvitationService} (validate/accept) is tested separately since it's the public half of
 * the same flow.
 */
class AgentServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final TicketRepository ticketRepository = mock(TicketRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final EmailService emailService = mock(EmailService.class);
    private final AppFrontendProperties frontendProperties = new AppFrontendProperties();

    private AgentService service;

    @BeforeEach
    void setUp() {
        frontendProperties.setBaseUrl("http://localhost:5173");
        service = new AgentService(userRepository, ticketRepository, passwordEncoder, emailService, frontendProperties);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void createAgent_validRequest_createsInvitedAgentAndSendsInvitationEmail() {
        CreateAgentRequest request = new CreateAgentRequest("Bhavana", "bhavana@example.com", Role.SUPPORT_AGENT);
        stubIdOnSave();

        AgentInvitationResponse response = service.createAgent(request);

        assertThat(response.invitationEmailSent()).isTrue();
        assertThat(response.emailError()).isNull();
        assertThat(response.agent().status()).isEqualTo(AgentStatus.INVITED);
        assertThat(response.agent().active()).isTrue();

        ArgumentCaptor<User> savedUser = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(savedUser.capture());
        assertThat(savedUser.getValue().getPasswordHash()).isNull();
        assertThat(savedUser.getValue().getInviteTokenHash()).isNotBlank();
        assertThat(savedUser.getValue().getInviteExpiresAt()).isAfter(java.time.Instant.now());

        ArgumentCaptor<String> linkCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq("bhavana@example.com"), eq("You've been invited to Helpdesk"), linkCaptor.capture());
        assertThat(linkCaptor.getValue()).contains("http://localhost:5173/accept-invite?token=");
    }

    @Test
    void createAgent_duplicateEmail_isRejected() {
        // Case-insensitivity itself is Spring Data's generated query for findByEmailIgnoreCase
        // (a derived-query method name, not code AgentService writes) - trusting the framework
        // for that; what this test actually verifies is that AgentService reacts correctly (and
        // passes the request's email through unmodified) when the repository reports a match.
        CreateAgentRequest request = new CreateAgentRequest("Bhavana", "Bhavana@Example.com", Role.SUPPORT_AGENT);
        when(userRepository.findByEmailIgnoreCase(request.email())).thenReturn(Optional.of(new User()));

        assertThatThrownBy(() -> service.createAgent(request))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("already exists");
        verify(userRepository, never()).save(any());
    }

    @Test
    void createAgent_invitationEmailFails_agentIsStillSavedAndFailureIsReported() {
        doThrow(new EmailSendException("Gmail is not configured")).when(emailService).send(anyString(), anyString(), anyString());
        CreateAgentRequest request = new CreateAgentRequest("Bhavana", "bhavana@example.com", Role.SUPPORT_AGENT);
        stubIdOnSave();

        AgentInvitationResponse response = service.createAgent(request);

        assertThat(response.invitationEmailSent()).isFalse();
        assertThat(response.emailError()).contains("invitation email could not be sent");
        // The agent row itself must still exist - a mail outage never undoes account creation.
        verify(userRepository).save(any(User.class));
        assertThat(response.agent().status()).isEqualTo(AgentStatus.INVITED);
    }

    @Test
    void resendInvite_forInvitedAgent_issuesANewTokenAndInvalidatesThePrevious() {
        User agent = agentEntity(9L, "agent@example.com", null, true);
        agent.setInviteTokenHash("old-hash-from-first-invite");
        when(userRepository.findById(9L)).thenReturn(Optional.of(agent));

        AgentInvitationResponse response = service.resendInvite(9L);

        assertThat(response.invitationEmailSent()).isTrue();
        assertThat(agent.getInviteTokenHash()).isNotEqualTo("old-hash-from-first-invite");
        verify(emailService, times(1)).send(eq("agent@example.com"), anyString(), anyString());
    }

    @Test
    void resendInvite_forAlreadyActiveAgent_isRejected() {
        User agent = agentEntity(9L, "agent@example.com", "already-hashed-password", true);
        when(userRepository.findById(9L)).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> service.resendInvite(9L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("already activated");
        verify(emailService, never()).send(anyString(), anyString(), anyString());
    }

    private void stubIdOnSave() {
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            return u;
        });
    }

    private User agentEntity(Long id, String email, String passwordHash, boolean active) {
        User user = new User();
        user.setId(id);
        user.setName("Agent " + id);
        user.setEmail(email);
        user.setRole(Role.SUPPORT_AGENT);
        user.setPasswordHash(passwordHash);
        user.setActive(active);
        return user;
    }
}
