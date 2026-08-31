package com.helpdesk.support.service;

import com.helpdesk.support.auth.CurrentUser;
import com.helpdesk.support.auth.JwtService;
import com.helpdesk.support.dto.request.LoginRequest;
import com.helpdesk.support.dto.response.LoginResponse;
import com.helpdesk.support.dto.response.UserSummaryResponse;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.exception.ForbiddenException;
import com.helpdesk.support.exception.InvalidCredentialsException;
import com.helpdesk.support.exception.ResourceNotFoundException;
import com.helpdesk.support.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        // A null passwordHash covers customers (they never get one set) as well as any account
        // that genuinely has none yet - both correctly can't log in, no separate check needed.
        if (user.getPasswordHash() == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }
        if (!user.isActive()) {
            throw new ForbiddenException("This account has been deactivated. Contact an administrator.");
        }

        String token = jwtService.generateToken(user, request.rememberMe());
        return new LoginResponse(token, toSummary(user));
    }

    public UserSummaryResponse me(CurrentUser currentUser) {
        User user = userRepository.findById(currentUser.id())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + currentUser.id()));
        return toSummary(user);
    }

    private UserSummaryResponse toSummary(User user) {
        return new UserSummaryResponse(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }
}
