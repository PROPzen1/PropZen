package com.propzen.shared.security;

import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Turns a password into an Argon2id hash for storing, and checks a typed password against a stored hash.
 * The password itself is never stored or logged.
 */
@Component
public class PasswordHasher {

    // OWASP's recommended minimum for Argon2id: 19 MiB of memory, 2 iterations, 1 thread.
    // Each hash takes tens of milliseconds on purpose, so guessing passwords from a stolen hash is very slow.
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int HASH_LENGTH_BYTES = 32;
    private static final int PARALLELISM = 1;
    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ITERATIONS = 2;

    private final Argon2PasswordEncoder encoder =
            new Argon2PasswordEncoder(SALT_LENGTH_BYTES, HASH_LENGTH_BYTES, PARALLELISM, MEMORY_KIB, ITERATIONS);

    public String hash(String password) {
        return encoder.encode(password);
    }

    public boolean matches(String password, String storedHash) {
        return encoder.matches(password, storedHash);
    }
}
