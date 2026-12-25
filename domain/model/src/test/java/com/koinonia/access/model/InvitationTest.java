package com.koinonia.access.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.ErrorKind;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class InvitationTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    @Test
    void aCodeIsRecognizedAsPeopleTypeIt() {
        final InvitationCode code = InvitationCode.generate(new Random(7));
        assertThat(code.formatted()).matches("([0-9A-Z]{4}-){3}[0-9A-Z]{4}");
        assertThat(InvitationCode.parse(" " + code.formatted().toLowerCase().replace("-", " - ")))
                .hasValueSatisfying(typed -> assertThat(typed.hash()).isEqualTo(code.hash()));
        assertThat(InvitationCode.parse("OIL0-1111-1111-1111").orElseThrow().formatted())
                .isEqualTo("0110-1111-1111-1111");
        assertThat(code.hash()).hasSize(64).isNotEqualTo(InvitationCode.generate(new Random(8)).hash());
        assertThat(code).asString().doesNotContain(code.formatted()).contains("hidden");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "ABCD", "ABCD-1234-EFGH-567", "ABCD-1234-EFGH-567U", "ABCD-1234-EFGH-56789"})
    void anythingElseIsNotACode(String text) {
        assertThat(InvitationCode.parse(text)).isEmpty();
    }

    @Test
    void anInvitationIsPendingUntilItIsUsedCancelledOrExpires() {
        final UUID any = UUID.randomUUID();
        final Invitation invitation = Invitation.create("  Rosa   Lara ", any, NOW);
        final Instant end = NOW.plus(Invitation.VALIDITY);
        assertThat(invitation.invitee()).isEqualTo("Rosa Lara");
        assertThat(invitation.status(end.minusSeconds(1))).isEqualTo(Invitation.Status.PENDING);
        assertThat(invitation.status(end)).isEqualTo(Invitation.Status.EXPIRED);
        assertThat(new Invitation(any, "Rosa", any, NOW, end, any, null).status(end)).isEqualTo(Invitation.Status.USED);
        assertThat(new Invitation(any, "Rosa", any, NOW, end, null, NOW).status(end))
                .isEqualTo(Invitation.Status.CANCELLED);
    }

    @Test
    void anInvitationNeedsToSayWhoItIsFor() {
        for (final String name : new String[] {null, "  ", "a".repeat(121)}) {
            assertThatThrownBy(() -> Invitation.create(name, UUID.randomUUID(), NOW))
                    .isInstanceOf(InvitationException.class).hasMessageContaining("para quién");
        }
        assertThat(InvitationException.notValid().getKind()).isEqualTo(ErrorKind.INVALID);
        assertThat(Stream.of(InvitationException.alreadyVerified(), InvitationException.needsReview(),
                InvitationException.notPending()).map(InvitationException::getKind)).containsOnly(ErrorKind.CONFLICT);
    }
}
