package com.helpdesk.support.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.helpdesk.support.config.CorsProperties;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.exception.ErrorResponse;
import com.helpdesk.support.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;

/**
 * Requires a valid Bearer token on every request except {@code /api/auth/login} and
 * {@code /api/health}. Runs as a plain servlet {@link OncePerRequestFilter}, not Spring
 * Security - this app has no other authentication/authorization concern (no sessions, no
 * multiple auth providers, no method-security annotations to support), so pulling in the full
 * Spring Security filter chain would add configuration surface (CSRF, formLogin/httpBasic
 * defaults, its own CORS handling) with real risk of colliding with the existing, working
 * {@code WebConfig} CORS setup - for one authentication check, this is simpler and safer.
 *
 * On success, resolves the token's user and publishes it via {@link CurrentUserContext} for the
 * rest of the request; on failure, writes the same {@link ErrorResponse} shape the rest of the
 * API already uses via GlobalExceptionHandler, so the frontend has one error shape to handle
 * everywhere.
 *
 * IMPORTANT: because a rejection here returns directly without calling the filter chain, Spring
 * MVC's CORS handling (WebConfig's addCorsMappings, which only runs for requests that reach the
 * DispatcherServlet) never gets a chance to add Access-Control-Allow-Origin to a 401 response -
 * without doing it here too, the browser would surface a CORS error instead of a readable 401,
 * making every expired-session logout look like a network failure. So this filter adds that
 * header itself, from the same configured allow-list WebConfig uses.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/auth/login", "/api/health", "/api/auth/invitations/validate", "/api/auth/invitations/accept");

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final CorsProperties corsProperties;

    public JwtAuthFilter(JwtService jwtService, UserRepository userRepository,
                          ObjectMapper objectMapper, CorsProperties corsProperties) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.corsProperties = corsProperties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || PUBLIC_PATHS.contains(path)) {
            chain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        String token = (header != null && header.startsWith("Bearer ")) ? header.substring(7) : null;
        if (token == null) {
            reject(request, response, "Missing authentication token");
            return;
        }

        try {
            JwtService.ParsedToken parsed = jwtService.parse(token);
            User user = userRepository.findById(parsed.userId()).orElse(null);
            if (user == null || !user.isActive()) {
                reject(request, response, "Invalid or expired session");
                return;
            }
            CurrentUserContext.set(new CurrentUser(user.getId(), user.getName(), user.getEmail(), user.getRole()));
            chain.doFilter(request, response);
        } catch (InvalidTokenException e) {
            reject(request, response, e.getMessage());
        } finally {
            CurrentUserContext.clear();
        }
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, String message) throws IOException {
        String origin = request.getHeader("Origin");
        if (origin != null && corsProperties.getAllowedOrigins().contains(origin)) {
            response.setHeader("Access-Control-Allow-Origin", origin);
            response.setHeader("Vary", "Origin");
        }
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ErrorResponse body = new ErrorResponse(401, "Unauthorized", message, request.getRequestURI(), Instant.now());
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
