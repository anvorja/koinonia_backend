package com.koinonia.access.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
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
        final StatusChange suspension = StatusChange.suspension(ANY, " Cuenta robada ", null, ANY, Instant.EPOCH);
        assertThat(suspension.reason()).isEqualTo("Cuenta robada");
        assertThat(suspension.current()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(StatusChange.suspension(ANY, "a".repeat(300), null, ANY, Instant.EPOCH).reason()).hasSize(300);
        assertThat(StatusChange.reactivation(ANY, ANY, Instant.EPOCH).current()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void aSuspensionMayEndByItselfInLessThanAYear() {
        final Instant week = Instant.EPOCH.plus(Duration.ofDays(7));
        assertThat(StatusChange.suspension(ANY, "Pausa", week, ANY, Instant.EPOCH).until()).isEqualTo(week);
        for (final Instant wrong : List.of(Instant.EPOCH, Instant.EPOCH.plus(Duration.ofDays(367)))) {
            assertThatThrownBy(() -> StatusChange.suspension(ANY, "Pausa", wrong, ANY, Instant.EPOCH))
                    .hasMessageContaining("hasta qué día");
        }
        assertThat(StatusChange.lapse(ANY, week).changedBy()).isNull();
        assertThat(AccountNotActiveException.until(Instant.parse("2027-01-06T05:00:00Z")))
                .hasMessageContaining("hasta el 5 de enero de 2027");
    }

    @Test
    void aClosureNeedsTheCodeOfThePersonAndGivesTimeToRegret() {
        final Account ana = Account.visitor(UUID.randomUUID(), "ana");
        final StatusChange closure = StatusChange.closure(ana, " Lo pidió ", ana.code().toLowerCase(Locale.ROOT), ANY,
                Instant.EPOCH);
        assertThat(closure.reason()).isEqualTo("Lo pidió");
        assertThat(closure.previous()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(closure.until()).isEqualTo(Instant.parse("1970-01-31T05:00:00Z"));
        for (final String wrong : new String[] {null, "", "12345"}) {
            assertThatThrownBy(() -> StatusChange.closure(ana, "x", wrong, ANY, Instant.EPOCH))
                    .hasMessageContaining("código");
        }
        final Account closed = new Account(ana.id(), "ana", null, AccountStatus.CLOSED, ana.verification());
        assertThatThrownBy(() -> StatusChange.closure(closed, "x", ana.code(), ANY, Instant.EPOCH))
                .hasMessageContaining("ya cambió");
        assertThat(StatusChange.reopening(ana.id(), ANY, Instant.EPOCH).current()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(AccountNotActiveException.closed(Instant.parse("2027-01-28T12:00:00Z")))
                .hasMessageContaining("después del 28 de enero de 2027");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void anEmptyReasonIsRejected(String reason) {
        assertThatThrownBy(() -> StatusChange.suspension(ANY, reason, null, ANY, Instant.EPOCH))
                .hasMessageContaining("motivo");
        assertThatThrownBy(() -> StatusChange.suspension(ANY, "a".repeat(301), null, ANY, Instant.EPOCH))
                .hasMessageContaining("motivo");
    }

    /** Whoever verifies, suspends or gives roles has power over others, so a new role cannot forget the rule. */
    @ParameterizedTest
    @EnumSource(Role.class)
    void everyRoleWithPowerOverOthersNeedsASecondFactor(Role role) {
        if (role.verifiesPeople() || role.suspendsPeople() || role.closesAccounts() || !role.grants().isEmpty()) {
            assertThat(role.needsSecondFactor()).isTrue();
        }
        assertThat(Role.GROUP_LEADER.needsSecondFactor()).isFalse();
    }
}
