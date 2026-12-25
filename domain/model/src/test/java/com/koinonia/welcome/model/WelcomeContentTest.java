package com.koinonia.welcome.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

class WelcomeContentTest {
    @Test
    void everyPartIsRequired() {
        assertThat(new WelcomeContent("a", "b", "c", "d").body()).isEqualTo("d");
        assertThatNullPointerException().isThrownBy(() -> new WelcomeContent("a", "b", "c", null));
    }
}
