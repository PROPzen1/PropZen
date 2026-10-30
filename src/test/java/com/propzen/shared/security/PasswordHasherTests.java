package com.propzen.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PasswordHasherTests {

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void producesAnArgon2idHashThatDoesNotContainThePassword() {
        String hash = hasher.hash("my house in Pune 2026");

        assertThat(hash).startsWith("$argon2id$").doesNotContain("Pune");
    }

    @Test
    void matchesTheRightPasswordAndRejectsAWrongOne() {
        String hash = hasher.hash("my house in Pune 2026");

        assertThat(hasher.matches("my house in Pune 2026", hash)).isTrue();
        assertThat(hasher.matches("my house in pune 2026", hash)).isFalse();
        assertThat(hasher.matches("", hash)).isFalse();
    }

    @Test
    void hashesTheSamePasswordDifferentlyEachTime() {
        // A random salt per hash means two users with the same password get different hashes.
        assertThat(hasher.hash("same password")).isNotEqualTo(hasher.hash("same password"));
    }
}
