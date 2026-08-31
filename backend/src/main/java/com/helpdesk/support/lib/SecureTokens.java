package com.helpdesk.support.lib;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Generates and hashes one-time tokens (agent invitations today; any future "emailed link"
 * feature tomorrow) - deliberately separate from password hashing. A password is a low-entropy,
 * human-chosen secret, so it needs a slow, salted algorithm (BCrypt, see PasswordEncoderConfig)
 * to resist offline guessing. A token minted here is 256 bits of {@link SecureRandom} output -
 * already unguessable - so a fast, deterministic digest (SHA-256) is the correct choice, and
 * critically the ONLY one that lets the database look a token up directly by its hash
 * ({@code findByInviteTokenHash}); BCrypt's per-hash random salt makes that kind of direct lookup
 * impossible (it would require hashing the incoming token against every stored hash instead).
 * Only the hash is ever persisted - see {@code User.inviteTokenHash} - so a database leak alone
 * never hands out a usable invitation link.
 */
public final class SecureTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private SecureTokens() {
    }

    /** A URL-safe, unpadded base64 string of 32 cryptographically random bytes (256 bits). */
    public static String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Hex-encoded SHA-256 digest of {@code rawToken} - what actually gets stored/compared. */
    public static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is a mandatory JDK algorithm (JLS/JCA baseline) - this can never actually
            // happen, but the checked exception still has to go somewhere.
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
