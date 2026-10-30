package com.propzen.identity.internal.domain;

/**
 * Tidies people's names the same way everywhere: "  Asha   Rao " becomes "Asha Rao".
 */
final class Names {

    private Names() {
    }

    static String tidy(String fullName) {
        return fullName.strip().replaceAll("\\s+", " ");
    }
}
