package com.koinonia.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneNumberTest {
    @Test
    void isKeptWithItsCountry() {
        assertThat(PhoneNumber.clean("(300) 123-45.67")).contains("+573001234567");
        assertThat(PhoneNumber.clean("+34 600 123 456")).contains("+34600123456");
        for (final String wrong : new String[] {null, "", "123", "2001234567", "+0123456789", "300123456a"}) {
            assertThat(PhoneNumber.clean(wrong)).isEmpty();
        }
        assertThat(PhoneNumber.isNone(null)).isTrue();
        assertThat(PhoneNumber.isNone(" - ")).isTrue();
        assertThat(PhoneNumber.isNone("1")).isFalse();
    }
}
