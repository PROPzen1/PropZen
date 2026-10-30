package com.propzen.shared.phone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneNumbersTests {

    private final PhoneNumbers phoneNumbers = new PhoneNumbers();

    @ParameterizedTest
    @ValueSource(strings = {
            "9876543210",
            "09876543210",
            "98765 43210",
            "98765-43210",
            "+91 98765 43210",
            "+919876543210",
            "0091 9876543210",
            " (+91) 98765-43210 "
    })
    void normalisesEveryWayOfTypingAnIndianMobile(String typed) {
        var number = phoneNumbers.normalise(typed, "IN");

        assertThat(number.international()).isEqualTo("+919876543210");
        assertThat(number.regionCode()).isEqualTo("IN");
        assertThat(number.isIndian()).isTrue();
    }

    @Test
    void usesTheSelectedCountryForNumbersWithoutACountryCode() {
        var number = phoneNumbers.normalise("050 123 4567", "AE");

        assertThat(number.international()).isEqualTo("+971501234567");
        assertThat(number.regionCode()).isEqualTo("AE");
        assertThat(number.isIndian()).isFalse();
    }

    @Test
    void trustsATypedCountryCodeOverTheSelectedCountry() {
        var number = phoneNumbers.normalise("+971 50 123 4567", "IN");

        assertThat(number.international()).isEqualTo("+971501234567");
        assertThat(number.isIndian()).isFalse();
    }

    @Test
    void acceptsCountryCodeInLowerCase() {
        assertThat(phoneNumbers.normalise("9876543210", "in").international()).isEqualTo("+919876543210");
    }

    @Test
    void acceptsNumbersFromCountriesThatDontSeparateMobilesFromLandlines() {
        var number = phoneNumbers.normalise("(650) 253-0000", "US");

        assertThat(number.international()).isEqualTo("+16502530000");
        assertThat(number.isIndian()).isFalse();
    }

    @Test
    void masksTheMiddleDigits() {
        assertThat(phoneNumbers.normalise("9876543210", "IN").masked()).isEqualTo("+91 98*****210");
        assertThat(phoneNumbers.normalise("501234567", "AE").masked()).isEqualTo("+971 50****567");
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "987654321", "98765432101", "abcdefghij", "1234567890"})
    void rejectsNumbersThatCantExist(String typed) {
        assertThatThrownBy(() -> phoneNumbers.normalise(typed, "IN"))
                .isInstanceOf(InvalidPhoneNumberException.class);
    }

    @Test
    void rejectsIndianLandlines() {
        assertThatThrownBy(() -> phoneNumbers.normalise("080 2222 3333", "IN"))
                .isInstanceOf(InvalidPhoneNumberException.class)
                .hasMessage("Enter a mobile number, not a landline.");
    }

    @Test
    void rejectsAnEmptyNumber() {
        assertThatThrownBy(() -> phoneNumbers.normalise("  ", "IN"))
                .isInstanceOf(InvalidPhoneNumberException.class)
                .hasMessage("Enter your mobile number.");
    }

    @Test
    void rejectsANumberWithNoCountryCodeAndNoCountrySelected() {
        assertThatThrownBy(() -> phoneNumbers.normalise("9876543210", null))
                .isInstanceOf(InvalidPhoneNumberException.class);
    }
}
