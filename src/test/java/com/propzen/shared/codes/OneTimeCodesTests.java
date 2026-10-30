package com.propzen.shared.codes;

import static org.assertj.core.api.Assertions.assertThat;

import com.propzen.shared.codes.CodeProperties;
import java.time.Duration;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class OneTimeCodesTests {

    private final OneTimeCodes codes = new OneTimeCodes(propertiesWithSecret("secret-one"));

    @RepeatedTest(50)
    void generatesSixDigitCodes() {
        assertThat(codes.generate()).matches("\\d{6}");
    }

    @Test
    void matchesTheRightCodeOnly() {
        String hash = codes.hash("048213");

        assertThat(codes.matches("048213", hash)).isTrue();
        assertThat(codes.matches(" 048213 ", hash)).isTrue();
        assertThat(codes.matches("48213", hash)).isFalse();
        assertThat(codes.matches("048214", hash)).isFalse();
        assertThat(codes.matches(null, hash)).isFalse();
    }

    @Test
    void neverStoresTheCodeItself() {
        assertThat(codes.hash("048213")).doesNotContain("048213").hasSize(64);
    }

    @Test
    void hashesDependOnTheSecret() {
        var otherServer = new OneTimeCodes(propertiesWithSecret("secret-two"));

        assertThat(otherServer.hash("048213")).isNotEqualTo(codes.hash("048213"));
    }

    static CodeProperties propertiesWithSecret(String secret) {
        return new CodeProperties(secret, Duration.ofMinutes(10), 5, Duration.ofSeconds(30), 3, 30, Duration.ofMinutes(10));
    }
}
