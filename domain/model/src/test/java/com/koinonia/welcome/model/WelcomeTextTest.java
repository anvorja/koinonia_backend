package com.koinonia.welcome.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class WelcomeTextTest {
    @Test
    void theAddressComesFromTheTitle() {
        assertThat(new WelcomeText(" ¿En qué  creemos? ", "b", "c").validate().slug()).isEqualTo("en-que-creemos");
        assertThat(new WelcomeText("¿?", "b", "c").slug()).isEqualTo("texto");
        assertThat(new WelcomeText("a".repeat(59) + " b c", "b", "c").slug()).isEqualTo("a".repeat(59));
    }

    @Test
    void everyPartIsNeededAndHasALimit() {
        assertThat(new WelcomeText("a", "b\n b", " c\n\nd ").validate())
                .isEqualTo(new WelcomeText("a", "b b", "c\n\nd"));
        for (final WelcomeText wrong : new WelcomeText[] {new WelcomeText(null, "b", "c"),
            new WelcomeText("a", " ", "c"), new WelcomeText("a", "b", null),
            new WelcomeText("a".repeat(81), "b", "c"), new WelcomeText("a", "b", "c".repeat(6001))}) {
            assertThatThrownBy(wrong::validate).isInstanceOf(WelcomeException.class);
        }
        assertThat(WelcomeException.notFound()).hasMessageContaining("No encontramos");
        assertThat(WelcomeException.tooMany(3)).hasMessageContaining("3");
    }
}
