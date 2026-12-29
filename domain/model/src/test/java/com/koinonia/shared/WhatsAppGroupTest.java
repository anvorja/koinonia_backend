package com.koinonia.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WhatsAppGroupTest {
    @ParameterizedTest
    @ValueSource(strings = {"https://chat.whatsapp.com/ABCDEF123456", " https://chat.whatsapp.com/ABCDEF123456/ ",
        "https://chat.whatsapp.com/ABCDEF123456?mode=ems_copy_t", "https://chat.whatsapp.com/invite/ABCDEF123456"})
    void keepsOnlyTheInvitation(String given) {
        assertThat(WhatsAppGroup.clean(given)).contains("https://chat.whatsapp.com/ABCDEF123456");
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://chat.whatsapp.com/ABCDEF123456", "https://chat.whatsapp.com.evil.test/ABCDEF123456",
        "https://evil.test/https://chat.whatsapp.com/ABCDEF123456", "javascript:alert(1)", "https://wa.me/573000000000",
        "https://chat.whatsapp.com/ABCDEF123456 x", "https://chat.whatsapp.com@evil.test/ABCDEF123456"})
    void nothingElseIsALink(String given) {
        assertThat(WhatsAppGroup.clean(given)).isEmpty();
    }

    @Test
    void withoutTextThereIsNone() {
        assertThat(WhatsAppGroup.isNone(null)).isTrue();
        assertThat(WhatsAppGroup.isNone(" ")).isTrue();
        assertThat(WhatsAppGroup.isNone("x")).isFalse();
    }
}
