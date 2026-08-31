package com.helpdesk.support.service;

import com.helpdesk.support.config.AppFrontendProperties;
import com.helpdesk.support.dto.request.CreateAgentRequest;
import com.helpdesk.support.dto.request.UpdateAgentRequest;
import com.helpdesk.support.dto.response.AgentInvitationResponse;
import com.helpdesk.support.dto.response.AgentResponse;
import com.helpdesk.support.email.EmailContent;
import com.helpdesk.support.email.EmailSendException;
import com.helpdesk.support.email.EmailService;
import com.helpdesk.support.email.EmailTemplates;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.AgentStatus;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.entity.enums.TicketStatus;
import com.helpdesk.support.exception.InvalidRequestException;
import com.helpdesk.support.exception.ResourceNotFoundException;
import com.helpdesk.support.lib.SecureTokens;
import com.helpdesk.support.repository.TicketRepository;
import com.helpdesk.support.repository.TicketRepository.AgentOpenTicketCount;
import com.helpdesk.support.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Manages ADMIN/SUPPORT_AGENT accounts (the "Agents" page). Deliberately separate from
 * {@link UserService}: that one lists any role for dropdowns (assignment, customer selection)
 * with a thin response shape; this one is agent-management-specific (create/edit/activate,
 * password resets, open-ticket counts) and enforces ADMIN-only access at the controller.
 *
 * <h2>Invitation flow - read before changing {@link #createAgent}/{@link #resendInvite}</h2>
 * An admin never sets or sees an agent's password. {@link #createAgent} persists the user with
 * {@code passwordHash = null} (so {@link AuthService#login} already rejects any login attempt -
 * no separate "is invited" gate needed there) plus a hashed one-time token and a 24h expiry, then
 * emails the *raw* token as a link built from {@link AppFrontendProperties}. Only the hash is
 * ever persisted - see {@link SecureTokens}. {@link InvitationService#accept} is what finally
 * sets a real password hash and clears the token, at which point {@link #computeStatus} reports
 * {@code ACTIVE} instead of {@code INVITED} - there is no separate status column to keep in sync.
 *
 * The email send happens inline, after the user row is already saved, wrapped in its own
 * try/catch that never rethrows - a mail outage must never undo a successful account creation
 * (see {@link AgentInvitationResponse}'s javadoc). This is simpler than the AFTER_COMMIT event
 * pattern {@code TicketNotificationService} uses for ticket email, and correctly so: that
 * pattern exists because ticket notifications are published *during* the ticket's own
 * transaction and must survive a mid-transaction failure elsewhere; here the user is already
 * saved by the time {@code emailService.send} runs, and catching its exception without
 * rethrowing is suffient for the same "never roll back the primary write" guarantee.
 */
@Service
@Transactional
public class AgentService {

    private static final Logger log = LoggerFactory.getLogger(AgentService.class);
    private static final Duration INVITE_VALIDITY = Duration.ofHours(24);
    private static final List<TicketStatus> CLOSED_STATUSES = List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED);
    private static final List<Role> AGENT_ROLES = List.of(Role.ADMIN, Role.SUPPORT_AGENT);

    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final AppFrontendProperties frontendProperties;

    public AgentService(UserRepository userRepository, TicketRepository ticketRepository, PasswordEncoder passwordEncoder,
                         EmailService emailService, AppFrontendProperties frontendProperties) {
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.frontendProperties = frontendProperties;
    }

    @Transactional(readOnly = true)
    public List<AgentResponse> getAgents() {
        List<User> agents = userRepository.findByRoleIn(AGENT_ROLES);
        Map<Long, Long> openCounts = openTicketCountsByAgent();
        return agents.stream()
                .map(a -> toResponse(a, openCounts.getOrDefault(a.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public AgentResponse getAgent(Long id) {
        User agent = requireAgent(id);
        return toResponse(agent, openTicketCountsByAgent().getOrDefault(id, 0L));
    }

    public AgentInvitationResponse createAgent(CreateAgentRequest request) {
        requireManageableRole(request.role());
        userRepository.findByEmailIgnoreCase(request.email()).ifPresent(u -> {
            throw new InvalidRequestException("An account already exists with this email.");
        });

        User agent = new User();
        agent.setName(request.name().trim());
        agent.setEmail(request.email().trim());
        agent.setRole(request.role());
        agent.setActive(true);
        agent.setPasswordHash(null);
        String rawToken = issueInviteToken(agent);
        User saved = userRepository.save(agent);

        return sendInvitationEmail(saved, rawToken);
    }

    /**
     * Only valid while the agent hasn't yet redeemed an invite (status INVITED) - resending to an
     * already-active agent would silently invalidate a password they've already set without any
     * of the "forgot password" UX a real reset flow would need, so it's refused outright rather
     * than half-implemented.
     */
    public AgentInvitationResponse resendInvite(Long id) {
        User agent = requireAgent(id);
        if (computeStatus(agent) != AgentStatus.INVITED) {
            throw new InvalidRequestException("This agent has already activated their account.");
        }
        String rawToken = issueInviteToken(agent);
        User saved = userRepository.save(agent);
        return sendInvitationEmail(saved, rawToken);
    }

    /**
     * Mutates {@code agent} in place with a fresh token hash + expiry (overwriting - not
     * appending to - the single invite-token column), so redeeming or resending always leaves
     * exactly one valid token, never several. Returns the raw token, which is never persisted.
     */
    private String issueInviteToken(User agent) {
        String rawToken = SecureTokens.generate();
        agent.setInviteTokenHash(SecureTokens.hash(rawToken));
        agent.setInviteExpiresAt(Instant.now().plus(INVITE_VALIDITY));
        agent.setInviteAcceptedAt(null);
        return rawToken;
    }

    private AgentInvitationResponse sendInvitationEmail(User agent, String rawToken) {
        String link = frontendProperties.getBaseUrl() + "/accept-invite?token=" + rawToken;
        AgentResponse response = toResponse(agent, openTicketCountsByAgent().getOrDefault(agent.getId(), 0L));
        try {
            EmailContent content = EmailTemplates.agentInvitation(agent, link);
            emailService.send(agent.getEmail(), content.subject(), content.htmlBody());
            return new AgentInvitationResponse(response, true, null);
        } catch (EmailSendException e) {
            log.warn("Failed to send invitation email to agent {}: {}", agent.getId(), e.getMessage());
            return new AgentInvitationResponse(response, false, "Agent saved, but the invitation email could not be sent.");
        }
    }

    public AgentResponse updateAgent(Long id, UpdateAgentRequest request) {
        User agent = requireAgent(id);

        if (request.name() != null && !request.name().isBlank()) {
            agent.setName(request.name().trim());
        }
        if (request.email() != null && !request.email().isBlank()) {
            agent.setEmail(request.email().trim());
        }
        if (request.role() != null) {
            requireManageableRole(request.role());
            agent.setRole(request.role());
        }
        if (request.active() != null) {
            agent.setActive(request.active());
        }
        if (request.password() != null && !request.password().isBlank()) {
            agent.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        User saved = userRepository.saveAndFlush(agent);
        return toResponse(saved, openTicketCountsByAgent().getOrDefault(id, 0L));
    }

    private void requireManageableRole(Role role) {
        if (!AGENT_ROLES.contains(role)) {
            throw new InvalidRequestException("role must be ADMIN or SUPPORT_AGENT");
        }
    }

    private User requireAgent(Long id) {
        User user = userRepository.findById(id)
                .filter(u -> AGENT_ROLES.contains(u.getRole()))
                .orElseThrow(() -> new ResourceNotFoundException("Agent not found with id " + id));
        return user;
    }

    private Map<Long, Long> openTicketCountsByAgent() {
        return ticketRepository.countOpenTicketsGroupedByAgent(CLOSED_STATUSES).stream()
                .collect(Collectors.toMap(AgentOpenTicketCount::getAgentId, AgentOpenTicketCount::getOpenCount));
    }

    private AgentStatus computeStatus(User user) {
        if (!user.isActive()) {
            return AgentStatus.INACTIVE;
        }
        return user.getPasswordHash() == null ? AgentStatus.INVITED : AgentStatus.ACTIVE;
    }

    private AgentResponse toResponse(User user, long openTicketCount) {
        return new AgentResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(),
                user.isActive(), computeStatus(user), openTicketCount, user.getCreatedAt());
    }
}
