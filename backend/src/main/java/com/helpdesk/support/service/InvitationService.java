package com.helpdesk.support.service;

import com.helpdesk.support.dto.request.AcceptInvitationRequest;
import com.helpdesk.support.dto.response.InvitationValidationResponse;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.exception.InvalidRequestException;
import com.helpdesk.support.lib.SecureTokens;
import com.helpdesk.support.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * The public (unauthenticated) half of the agent-invitation flow - see AgentService's javadoc
 * for how a token is minted. Both methods here look the incoming raw token up by hashing it and
 * querying {@code findByInviteTokenHash} - a deterministic SHA-256 digest, not a password hash,
 * is exactly what makes that direct lookup possible (see SecureTokens' javadoc).
 *
 * These endpoints must be reachable with no JWT (the invitee has no account/session yet) - see
 * JwtAuthFilter.PUBLIC_PATHS, which allow-lists their exact paths.
 */
@Service
@Transactional(readOnly = true)
public class InvitationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public InvitationService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public InvitationValidationResponse validate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return InvitationValidationResponse.invalid("invalid");
        }
        Optional<User> match = userRepository.findByInviteTokenHash(SecureTokens.hash(rawToken));
        if (match.isEmpty()) {
            return InvitationValidationResponse.invalid("invalid");
        }
        User user = match.get();
        if (user.getPasswordHash() != null) {
            // The token column is cleared the moment accept() succeeds, so in practice this only
            // fires if the same (already-superseded) link is opened again after activation.
            return InvitationValidationResponse.invalid("used");
        }
        if (user.getInviteExpiresAt() == null || user.getInviteExpiresAt().isBefore(Instant.now())) {
            return InvitationValidationResponse.invalid("expired");
        }
        return InvitationValidationResponse.valid(user.getName(), user.getEmail());
    }

    @Transactional
    public void accept(AcceptInvitationRequest request) {
        User user = userRepository.findByInviteTokenHash(SecureTokens.hash(request.token()))
                .orElseThrow(() -> new InvalidRequestException("This invitation link is invalid."));
        if (user.getPasswordHash() != null) {
            throw new InvalidRequestException("This invitation has already been used.");
        }
        if (user.getInviteExpiresAt() == null || user.getInviteExpiresAt().isBefore(Instant.now())) {
            throw new InvalidRequestException("This invitation link has expired. Ask an administrator to resend it.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setActive(true);
        user.setInviteAcceptedAt(Instant.now());
        // Cleared, not just superseded - see SecureTokens' javadoc: a hash column with a stale
        // value would still deterministically match a re-submission of the same raw token, so
        // "used" must mean "no token stored at all", enforced here rather than only inferred from
        // passwordHash being non-null.
        user.setInviteTokenHash(null);
        user.setInviteExpiresAt(null);
        userRepository.save(user);
    }
}
