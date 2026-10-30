package com.propzen.shared.codes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * The shared "park, send a code, check it" machinery, against the test Redis.
 */
@SpringBootTest
@ActiveProfiles("test")
class CodeChallengesIT {

    private static final ChallengePurpose PURPOSE = new ChallengePurpose("test", "sample");
    private static final ChallengePurpose OTHER_PURPOSE = new ChallengePurpose("test", "other");

    @Autowired
    private CodeChallenges challenges;

    @Autowired
    private StringRedisTemplate redis;

    @Test
    void theRightCodeReturnsTheDetailsExactlyOnce() {
        var details = newDetails();
        var issued = challenges.start(PURPOSE, details);

        assertThat(challenges.verify(PURPOSE, issued.id(), issued.code(), Details.class)).isEqualTo(new CodeCheck.Verified<>(details));
        assertThat(challenges.verify(PURPOSE, issued.id(), issued.code(), Details.class)).isInstanceOf(CodeCheck.Expired.class);
        assertThat(redis.keys("test:code:sample:" + issued.id() + "*")).isEmpty();
    }

    @Test
    void aCodeForOnePurposeCantBeUsedForAnother() {
        var issued = challenges.start(PURPOSE, newDetails());

        assertThat(challenges.verify(OTHER_PURPOSE, issued.id(), issued.code(), Details.class)).isInstanceOf(CodeCheck.Expired.class);
        assertThat(challenges.verify(PURPOSE, issued.id(), issued.code(), Details.class)).isInstanceOf(CodeCheck.Verified.class);
    }

    @Test
    void keepsKeysUnderTheOwningModuleAndNeverStoresThePlainCode() {
        var issued = challenges.start(PURPOSE, newDetails());

        String details = redis.opsForValue().get("test:code:sample:" + issued.id());
        String codeHash = redis.opsForValue().get("test:code:sample:" + issued.id() + ":code");

        assertThat(details).contains("secret-ish-value").doesNotContain(issued.code());
        assertThat(codeHash).isNotEqualTo(issued.code()).hasSize(64);
    }

    @Test
    void everyKeyExpires() {
        var issued = challenges.start(PURPOSE, newDetails());
        challenges.verify(PURPOSE, issued.id(), wrongCodeFor(issued), Details.class);

        for (String key : redis.keys("test:code:sample:" + issued.id() + "*")) {
            assertThat(redis.getExpire(key)).as(key).isBetween(1L, 600L);
        }
    }

    @Test
    void aWrongCodeSaysHowManyTriesAreLeft() {
        var issued = challenges.start(PURPOSE, newDetails());

        assertThat(challenges.verify(PURPOSE, issued.id(), wrongCodeFor(issued), Details.class)).isEqualTo(new CodeCheck.WrongCode<>(4));
        assertThat(challenges.verify(PURPOSE, issued.id(), wrongCodeFor(issued), Details.class)).isEqualTo(new CodeCheck.WrongCode<>(3));
        assertThat(challenges.verify(PURPOSE, issued.id(), issued.code(), Details.class)).isInstanceOf(CodeCheck.Verified.class);
    }

    @Test
    void theFifthWrongCodeThrowsTheRequestAway() {
        var issued = challenges.start(PURPOSE, newDetails());
        for (int i = 0; i < 4; i++) {
            challenges.verify(PURPOSE, issued.id(), wrongCodeFor(issued), Details.class);
        }

        assertThat(challenges.verify(PURPOSE, issued.id(), wrongCodeFor(issued), Details.class)).isInstanceOf(CodeCheck.TooManyAttempts.class);
        assertThat(challenges.verify(PURPOSE, issued.id(), issued.code(), Details.class)).isInstanceOf(CodeCheck.Expired.class);
    }

    @Test
    void resendingReplacesTheCodeAndResetsTheTries() {
        var first = challenges.start(PURPOSE, newDetails());
        challenges.verify(PURPOSE, first.id(), wrongCodeFor(first), Details.class);

        var second = challenges.newCode(PURPOSE, first.id()).orElseThrow();

        assertThat(second.id()).isEqualTo(first.id());
        if (!second.code().equals(first.code())) {
            assertThat(challenges.verify(PURPOSE, first.id(), first.code(), Details.class)).isEqualTo(new CodeCheck.WrongCode<>(4));
        }
        assertThat(challenges.verify(PURPOSE, second.id(), second.code(), Details.class)).isInstanceOf(CodeCheck.Verified.class);
    }

    @Test
    void unknownOrMalformedIdsAreTreatedAsExpired() {
        assertThat(challenges.verify(PURPOSE, "AAAAAAAAAAAAAAAAAAAAAA", "123456", Details.class)).isInstanceOf(CodeCheck.Expired.class);
        assertThat(challenges.verify(PURPOSE, "test:code:*", "123456", Details.class)).isInstanceOf(CodeCheck.Expired.class);
        assertThat(challenges.newCode(PURPOSE, "AAAAAAAAAAAAAAAAAAAAAA")).isEmpty();
        assertThat(challenges.peek(PURPOSE, null, Details.class)).isEmpty();
    }

    record Details(String id, String value) {
    }

    private static Details newDetails() {
        return new Details(UUID.randomUUID().toString(), "secret-ish-value");
    }

    private static String wrongCodeFor(IssuedCode issued) {
        return issued.code().equals("000000") ? "111111" : "000000";
    }
}
