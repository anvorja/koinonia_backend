package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.gateways.SecondFactorDevices;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SetUpSecondFactorUseCaseTest {
    private boolean ready;
    private final SetUpSecondFactorUseCase setUp = new SetUpSecondFactorUseCase(new SecondFactorDevices() {
        @Override
        public Optional<String> findPending(String accessToken) {
            return ready ? Optional.empty() : Optional.of("ana+1@ejemplo.test");
        }

        @Override
        public String begin(String accessToken) {
            return "KEY";
        }

        @Override
        public boolean confirm(String accessToken, String code) {
            ready = "123456".equals(code);
            return ready;
        }
    });

    @Test
    void theAppIsAddedOnceAndOnlyWithItsCode() {
        assertThat(setUp.isPending("token")).isTrue();
        final var key = setUp.begin("token");
        assertThat(key.uri())
                .isEqualTo("otpauth://totp/Koinon%C3%ADa:ana%2B1%40ejemplo.test?secret=KEY&issuer=Koinon%C3%ADa");
        assertThat(key.toString()).doesNotContain("KEY");
        for (final String wrong : new String[] {null, "", "12345", "abcdef", "654321"}) {
            assertThatThrownBy(() -> setUp.confirm("token", wrong)).isInstanceOf(AccessException.class);
        }
        setUp.confirm("token", "123 456");
        assertThat(setUp.isPending("token")).isFalse();
        assertThatThrownBy(() -> setUp.begin("token")).isInstanceOf(AccessException.class);
    }
}
