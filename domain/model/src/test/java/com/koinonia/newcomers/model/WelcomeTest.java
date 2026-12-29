package com.koinonia.newcomers.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WelcomeTest {
    private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(60);
    private final UUID ana = UUID.randomUUID();
    private final UUID helper = UUID.randomUUID();

    @Test
    void keepsOnlyWhatIsNeededToReachThem() {
        final Request call = Request.of(Channel.CALL, "300 123 4567", Set.of(Interest.KNOW), "  Hola ");
        assertThat(call.phone()).isEqualTo("+573001234567");
        assertThat(call.message()).isEqualTo("Hola");
        final Request there = Request.of(Channel.IN_PERSON, "300 123 4567", null, " ");
        assertThat(there.phone()).isNull();
        assertThat(there.message()).isNull();
        assertThat(there.interests()).isEmpty();
        assertThatThrownBy(() -> Request.of(null, null, null, null)).isInstanceOf(NewcomerException.class);
        assertThatThrownBy(() -> Request.of(Channel.WHATSAPP, "123", null, null)).hasMessageContaining("Teléfono");
        assertThatThrownBy(() -> Request.of(Channel.IN_PERSON, null, null, "a".repeat(301)))
                .hasMessageContaining("300");
        assertThat(call).hasToString("Request[hidden]");
    }

    @Test
    void goesFromWaitingToBeingAccompaniedAndBack() {
        final Request request = Request.of(Channel.IN_PERSON, null, null, null);
        final Welcome asked = Welcome.ask(ana, request, NOW);
        assertThat(asked.isWaiting()).isTrue();
        assertThat(asked.isWith(helper)).isFalse();
        assertThatThrownBy(() -> asked.giveTo(ana, LATER)).isInstanceOf(NewcomerException.class);
        final Welcome met = asked.giveTo(helper, LATER).contacted(" El domingo en la entrada ", LATER);
        assertThat(met.isWith(helper)).isTrue();
        assertThat(met.nextStep()).isEqualTo("El domingo en la entrada");
        assertThat(met.contactedAt()).isEqualTo(LATER);
        assertThat(met.contacted(null, LATER).nextStep()).isNull();
        assertThatThrownBy(() -> met.contacted("a".repeat(301), LATER)).hasMessageContaining("300");
        final Welcome corrected = met.correct(Request.of(Channel.CALL, "3001234567", null, null), LATER);
        assertThat(corrected.companionId()).isEqualTo(helper);
        assertThat(corrected.release(LATER).isWaiting()).isTrue();
        assertThat(corrected.version()).isEqualTo(4);
        assertThat(asked.toString()).doesNotContain("Request");
    }

    @Test
    void aVisitorNeedsAName() {
        final Request request = Request.of(Channel.IN_PERSON, null, null, null);
        assertThat(Welcome.register(" Eva ", request, NOW).guestName()).isEqualTo("Eva");
        for (final String name : new String[] {null, " a ", "a".repeat(81)}) {
            assertThatThrownBy(() -> Welcome.register(name, request, NOW)).hasMessageContaining("Nombre");
        }
    }

    /** They are read by someone who may be upset or in a hurry. */
    @Test
    void everyRefusalSaysWhatToDo() {
        assertThat(List.of(NewcomerException.notFound(), NewcomerException.changed(),
                NewcomerException.consentNeeded(), NewcomerException.onlyAdults(), NewcomerException.notAllowed(),
                NewcomerException.alreadyWaiting(), NewcomerException.cannotAccompany()))
                .allSatisfy(error -> assertThat(error.getMessage()).endsWith("."))
                .extracting(NewcomerException::getCode).doesNotHaveDuplicates();
        final WelcomeEvent event = new WelcomeEvent(ana, WelcomeEvent.Kind.ASKED, ana, null, NOW);
        assertThat(event.companionId()).isNull();
    }
}
