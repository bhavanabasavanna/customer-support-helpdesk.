package com.helpdesk.support.service;

import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Ensures there is always at least one way to log in: if no ADMIN account exists anywhere,
 * creates one from INITIAL_ADMIN_EMAIL/INITIAL_ADMIN_PASSWORD (documented local-dev defaults if
 * unset). This is a bootstrap credential, not a production one - change the password (via the
 * Agents page) or set the env vars before deploying anywhere real. Runs on every startup but is
 * a no-op the moment any ADMIN exists, so it never overwrites an admin who's already changed
 * their password.
 */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String seedEmail;
    private final String seedPassword;

    public AdminSeeder(UserRepository userRepository,
                        PasswordEncoder passwordEncoder,
                        @Value("${app.admin.seed-email}") String seedEmail,
                        @Value("${app.admin.seed-password}") String seedPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.seedEmail = seedEmail;
        this.seedPassword = seedPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!userRepository.findByRole(Role.ADMIN).isEmpty()) {
            return;
        }
        if (userRepository.findByEmailIgnoreCase(seedEmail).isPresent()) {
            log.warn("No ADMIN account exists, but the configured bootstrap admin email ({}) is already used by a "
                    + "different account - skipping automatic admin creation. Set INITIAL_ADMIN_EMAIL to an unused "
                    + "address, or promote an existing user to ADMIN via the database.", seedEmail);
            return;
        }

        User admin = new User();
        admin.setName("Administrator");
        admin.setEmail(seedEmail);
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setPasswordHash(passwordEncoder.encode(seedPassword));
        userRepository.save(admin);

        log.warn("No ADMIN account existed - created a bootstrap admin account ({}). This is a local-dev starting "
                + "point, not a production credential: change its password from the Agents page, or set "
                + "INITIAL_ADMIN_EMAIL/INITIAL_ADMIN_PASSWORD, before this is ever exposed anywhere real.", seedEmail);
    }
}
