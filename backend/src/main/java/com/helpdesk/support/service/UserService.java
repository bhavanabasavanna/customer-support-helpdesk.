package com.helpdesk.support.service;

import com.helpdesk.support.dto.response.UserSummaryResponse;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public List<UserSummaryResponse> getUsers(Role role) {
        List<User> users = role != null ? userRepository.findByRole(role) : userRepository.findAll();
        return users.stream()
                .map(u -> new UserSummaryResponse(u.getId(), u.getName(), u.getEmail(), u.getRole()))
                .toList();
    }

    /**
     * Find-or-create by email (case-insensitive), matching the {@code users.email} unique
     * constraint. Used wherever a requester is identified by email rather than an existing
     * record: manual ticket creation on behalf of a customer (TicketService) and inbound email
     * (EmailToTicketService) both go through this one implementation rather than duplicating it.
     * On a unique-violation race (two callers resolving the same brand-new email at once),
     * re-reads the row that won instead of failing the caller.
     */
    @Transactional
    public User findOrCreateCustomer(String email, String displayName) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Optional<User> existing = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existing.isPresent()) {
            return existing.get();
        }
        User user = new User();
        user.setEmail(normalizedEmail);
        user.setName(deriveName(displayName, normalizedEmail));
        user.setRole(Role.CUSTOMER);
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            return userRepository.findByEmailIgnoreCase(normalizedEmail).orElseThrow(() -> e);
        }
    }

    private String deriveName(String displayName, String email) {
        if (displayName != null && !displayName.isBlank()) {
            return displayName.trim();
        }
        String localPart = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        if (localPart.isBlank()) {
            return "Customer";
        }
        return Character.toUpperCase(localPart.charAt(0)) + localPart.substring(1);
    }
}
