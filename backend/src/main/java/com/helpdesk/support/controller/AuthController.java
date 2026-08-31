package com.helpdesk.support.controller;

import com.helpdesk.support.auth.CurrentUserContext;
import com.helpdesk.support.dto.request.AcceptInvitationRequest;
import com.helpdesk.support.dto.request.LoginRequest;
import com.helpdesk.support.dto.response.InvitationValidationResponse;
import com.helpdesk.support.dto.response.LoginResponse;
import com.helpdesk.support.dto.response.UserSummaryResponse;
import com.helpdesk.support.service.AuthService;
import com.helpdesk.support.service.InvitationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final InvitationService invitationService;

    public AuthController(AuthService authService, InvitationService invitationService) {
        this.authService = authService;
        this.invitationService = invitationService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Lets the frontend validate a stored token (and re-fetch the current name/role) on app
     * load, instead of trusting a possibly-stale localStorage blob indefinitely.
     */
    @GetMapping("/me")
    public ResponseEntity<UserSummaryResponse> me() {
        return ResponseEntity.ok(authService.me(CurrentUserContext.require()));
    }

    /**
     * Public - the invitee has no account/session yet. See JwtAuthFilter.PUBLIC_PATHS, which
     * allow-lists this exact path (the token travels as a query param, not part of the path, so
     * the filter's plain string-equality check needs no change to cover it).
     */
    @GetMapping("/invitations/validate")
    public ResponseEntity<InvitationValidationResponse> validateInvitation(@RequestParam String token) {
        return ResponseEntity.ok(invitationService.validate(token));
    }

    /** Public for the same reason as {@link #validateInvitation} - see JwtAuthFilter.PUBLIC_PATHS. */
    @PostMapping("/invitations/accept")
    public ResponseEntity<Void> acceptInvitation(@Valid @RequestBody AcceptInvitationRequest request) {
        invitationService.accept(request);
        return ResponseEntity.ok().build();
    }
}
