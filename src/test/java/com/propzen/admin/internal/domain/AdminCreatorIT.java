package com.propzen.admin.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AdminCreatorIT {

    @Autowired
    private AdminCreator creator;

    @Test
    void theFirstAdminCommandRefusesOnceAnyAdminExists() {
        creator.create(randomEmail(), "Existing Admin", randomMobile());

        assertThatThrownBy(() -> creator.createFirst(randomEmail(), "Second Admin", randomMobile()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void createsAnAdminWithoutAPasswordAndATidiedPhone() {
        String mobile = randomMobile();

        Admin admin = creator.create(randomEmail(), "  Yakshit   Gupta ", mobile.substring(0, 5) + " " + mobile.substring(5));

        assertThat(admin.phone()).isEqualTo("+91" + mobile);
        assertThat(admin.name()).isEqualTo("Yakshit Gupta");
        assertThat(admin.passwordHash()).isEmpty();
        assertThat(admin.status()).isEqualTo(AdminStatus.ACTIVE);
    }

    @Test
    void refusesForeignNumbersBadEmailsAndDuplicates() {
        String email = randomEmail();
        String mobile = randomMobile();
        creator.create(email, "First", mobile);

        assertThatThrownBy(() -> creator.create(randomEmail(), "Abroad", "+971501234567")).hasMessageContaining("Indian mobile");
        assertThatThrownBy(() -> creator.create("not-an-email", "Bad", randomMobile())).hasMessageContaining("valid email");
        assertThatThrownBy(() -> creator.create(email.toUpperCase(), "Same email", randomMobile())).hasMessageContaining("email already exists");
        assertThatThrownBy(() -> creator.create(randomEmail(), "Same phone", mobile)).hasMessageContaining("mobile number already exists");
    }

    private static String randomEmail() {
        return "creator" + ThreadLocalRandom.current().nextLong(1_000_000_000L) + "@propzen.test";
    }

    private static String randomMobile() {
        return "96" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
    }
}
