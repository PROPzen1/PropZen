package com.propzen.identity.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DealerDetailsTests {

    @Test
    void acceptsRealRegistrationNumbersFromDifferentStates() {
        assertThat(DealerDetails.tidy(null, "PRM/KA/RERA/1251/309/AG/180503/001234").reraNumber())
                .isEqualTo("PRM/KA/RERA/1251/309/AG/180503/001234");
        assertThat(DealerDetails.tidy(null, "A51900012345").reraNumber()).isEqualTo("A51900012345");
    }

    @Test
    void storesTheSameNumberTheSameWayHoweverItWasTyped() {
        assertThat(DealerDetails.tidy(null, "  prm/ka/rera/1251   ").reraNumber()).isEqualTo("PRM/KA/RERA/1251");
        assertThat(DealerDetails.tidy(null, "a519  0001 2345").reraNumber()).isEqualTo("A519 0001 2345");
    }

    @Test
    void tidiesTheCompanyNameAndTreatsBlankAsNotGiven() {
        assertThat(DealerDetails.tidy("  Kumar   Realty ", "A51900012345").companyName()).isEqualTo("Kumar Realty");
        assertThat(DealerDetails.tidy("   ", "A51900012345").companyName()).isNull();
        assertThat(DealerDetails.tidy(null, "A51900012345").companyName()).isNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "  AB   ",           // long enough only because of the spaces
            "A    B",            // shrinks to "A B" once spaces are tidied
            "A519#0001",         // characters outside letters, digits, spaces, / - .
            "RERA:12345",
            "1234567890123456789012345678901234567890123456789012345678901" // 61 characters
    })
    void rejectsNumbersThatCantBeRegistrationNumbers(String typed) {
        assertThatThrownBy(() -> DealerDetails.tidy(null, typed)).isInstanceOf(InvalidReraNumberException.class);
    }
}
