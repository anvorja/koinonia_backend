package com.koinonia.access.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class StatusChangeTest {
    private static final UUID ANY = UUID.randomUUID();

    @Test
    void aSuspensionNeedsAReasonAndItsEndDoesNot() {
        final StatusChange suspension = StatusChange.suspension(ANY, " Cuenta robada ", ANY, Instant.EPOCH);
        assertThat(suspension.reason()).isEqualTo("Cuenta robada");
        assertThat(suspension.current()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(StatusChange.suspension(ANY, "a".repeat(300), ANY, Instant.EPOCH).reason()).hasSize(300);
        assertThat(StatusChange.reactivation(ANY, ANY, Instant.EPOCH).current()).isEqualTo(AccountStatus.ACTIVE);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void anEmptyReasonIsRejected(String reason) {
        assertThatThrownBy(() -> StatusChange.suspension(ANY, reason, ANY, Instant.EPOCH))
                .hasMessageContaining("motivo");
        assertThatThrownBy(() -> StatusChange.suspension(ANY, "a".repeat(301), ANY, Instant.EPOCH))
                .hasMessageContaining("motivo");
    }

    /** Whoever verifies, suspends or gives roles has power over others, so a new role cannot forget the rule. */
    @ParameterizedTest
    @EnumSource(Role.class)
    void everyRoleWithPowerOverOthersNeedsASecondFactor(Role role) {
        if (role.verifiesPeople() || role.suspendsPeople() || !role.grants().isEmpty()) {
            assertThat(role.needsSecondFactor()).isTrue();
        }
        assertThat(Role.GROUP_LEADER.needsSecondFactor()).isFalse();
    }
}
