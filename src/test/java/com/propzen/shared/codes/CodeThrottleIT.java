package com.propzen.shared.codes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class CodeThrottleIT {

    private static final ChallengePurpose PURPOSE = new ChallengePurpose("test", "sample");
    private static final ChallengePurpose OTHER_PURPOSE = new ChallengePurpose("test", "other");

    @Autowired
    private CodeThrottle throttle;

    @Autowired
    private StringRedisTemplate redis;

    @Test
    void makesTheUserWaitBeforeASecondCodeToTheSameDestination() {
        String phone = randomPhoneKey();

        assertThat(throttle.check(PURPOSE, phone, List.of(phone), randomIp())).isEmpty();
        assertThat(throttle.check(PURPOSE, phone, List.of(phone), randomIp()))
                .hasValueSatisfying(wait -> assertThat(wait.toSeconds()).isBetween(1L, 30L));
    }

    @Test
    void allowsThreeCodesPerContactInTenMinutes() {
        String phone = randomPhoneKey();

        for (int i = 0; i < 3; i++) {
            endCooldown(PURPOSE, phone);
            assertThat(throttle.check(PURPOSE, phone, List.of(phone), randomIp())).as("code %d", i + 1).isEmpty();
        }
        endCooldown(PURPOSE, phone);

        assertThat(throttle.check(PURPOSE, phone, List.of(phone), randomIp()))
                .hasValueSatisfying(wait -> assertThat(wait.toMinutes()).isBetween(9L, 10L));
    }

    @Test
    void eachPurposeHasItsOwnAllowance() {
        String phone = randomPhoneKey();

        assertThat(throttle.check(PURPOSE, phone, List.of(phone), randomIp())).isEmpty();
        assertThat(throttle.check(OTHER_PURPOSE, phone, List.of(phone), randomIp())).isEmpty();
    }

    @Test
    void everyContactCountsAgainstItsOwnAllowance() {
        String phone = randomPhoneKey();
        String email = "email:" + UUID.randomUUID() + "@example.com";
        for (int i = 0; i < 3; i++) {
            String otherPhone = randomPhoneKey();
            assertThat(throttle.check(PURPOSE, otherPhone, List.of(otherPhone, email), randomIp())).isEmpty();
        }

        // A fourth request naming the same email is refused, even with a fresh phone.
        assertThat(throttle.check(PURPOSE, phone, List.of(phone, email), randomIp())).isPresent();
    }

    private void endCooldown(ChallengePurpose purpose, String destination) {
        redis.delete(purpose.module() + ":ratelimit:code:" + purpose.name() + ":cooldown:" + destination);
    }

    private static String randomPhoneKey() {
        return "phone:+9198" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
    }

    private static String randomIp() {
        var random = ThreadLocalRandom.current();
        return "10." + random.nextInt(256) + "." + random.nextInt(256) + "." + random.nextInt(256);
    }
}
