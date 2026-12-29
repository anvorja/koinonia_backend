package com.koinonia.emergency.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.DomainException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmergencyModelTest {
    private static final Instant NOW = Instant.parse("2026-12-29T15:00:00Z");
    private static final UUID ID = UUID.randomUUID();
    private static final UUID ANA = UUID.randomUUID();
    private static final UUID LEO = UUID.randomUUID();
    private static final UUID LUZ = UUID.randomUUID();
    private static final Emergency.Summary SUMMARY = new Emergency.Summary(3, 2, 1, 9, 4);
    private static final String INVALID = "INVALID_EMERGENCY";
    private static final String CHANGED = "EMERGENCY_CHANGED";

    @Test
    void anEmergencyIsOpenedAvoidsZonesAndCloses() {
        final Emergency open = Emergency.open(" Creciente ", "Alfonso López", " ", ANA, NOW);
        assertThat(open.title()).isEqualTo("Creciente");
        assertThat(open.closedZones()).isNull();
        assertThat(open.isOpen()).isTrue();
        final Emergency warned = open.avoid("Orilla del río", 1);
        assertThat(warned.closedZones()).isEqualTo("Orilla del río");
        fails(CHANGED, () -> warned.avoid("Otra", 1));
        final Emergency closed = warned.close(SUMMARY, 2, NOW);
        assertThat(closed.isOpen()).isFalse();
        assertThat(closed.summary()).isEqualTo(SUMMARY);
        fails(CHANGED, () -> closed.avoid("Otra", 3));
        fails(INVALID, () -> Emergency.open("x", "Cali", null, ANA, NOW));
        fails(INVALID, () -> Emergency.open("Creciente", null, null, ANA, NOW));
        fails(INVALID, () -> open.avoid("z".repeat(301), 1));
    }

    @Test
    void whatAnAuthoritySaysCarriesItsNameAndTheChurchNeverPretendsToBeOne() {
        final Bulletin church = Bulletin.write(ID, "Quédate en casa", false, "Bomberos", "https://x.co", ANA, NOW);
        assertThat(church.isOfficial()).isFalse();
        assertThat(church.link()).isNull();
        final Bulletin official = Bulletin.write(ID, "Evacuar ya", true, "Bomberos", "https://bomberos.co/a", ANA, NOW);
        assertThat(official.isOfficial()).isTrue();
        assertThat(official.link()).isEqualTo("https://bomberos.co/a");
        assertThat(Bulletin.write(ID, "Evacuar ya", true, "Bomberos", null, ANA, NOW).link()).isNull();
        fails(INVALID, () -> Bulletin.write(ID, "Evacuar ya", true, " ", null, ANA, NOW));
        for (final String wrong : List.of("http://x.co", "javascript:alert(1)", "https://", "https://a b",
                "https://yo:clave@x.co")) {
            fails(INVALID, () -> Bulletin.write(ID, "Evacuar ya", true, "Bomberos", wrong, ANA, NOW));
        }
    }

    @Test
    void anAnswerSaysOnlyWhatIsNeeded() {
        final Answer well = Answer.well(ID, ANA, 3, NOW);
        assertThat(well.isWell()).isTrue();
        assertThat(well.waits()).isFalse();
        final Answer help = Answer.needHelp(ID, ANA, Set.of(Need.FOOD), 2, " ", null, NOW);
        assertThat(help.place()).isNull();
        assertThat(help.waits()).isTrue();
        assertThat(help.attended().waits()).isFalse();
        assertThat(help.attended().isWell()).isFalse();
        fails(INVALID, () -> Answer.needHelp(ID, ANA, Set.of(), 2, null, null, NOW));
        fails(INVALID, () -> Answer.needHelp(ID, ANA, null, 2, null, null, NOW));
        fails(INVALID, () -> Answer.needHelp(ID, ANA, Set.of(Need.FOOD), 2, "ahí", null, NOW));
        fails(INVALID, () -> Answer.well(ID, ANA, 0, NOW));
        fails(INVALID, () -> Answer.well(ID, ANA, 51, NOW));
        assertThat(Offer.give(ID, ANA, Set.of(Aid.CAR), "Una moto", NOW).aids()).containsExactly(Aid.CAR);
        fails(INVALID, () -> Offer.give(ID, ANA, Set.of(), null, NOW));
        fails(INVALID, () -> Offer.give(ID, ANA, null, null, NOW));
    }

    @Test
    void nobodyGoesAloneNorBeforeAllAccept() {
        fails(INVALID, () -> Mission.send(ID, ANA, null, true, NOW));
        fails(INVALID, () -> Mission.send(ID, ANA, List.of(LEO, LEO), true, NOW));
        fails(INVALID, () -> Mission.send(ID, ANA, List.of(LEO, LUZ), false, NOW));
        fails("CANNOT_GO", () -> Mission.send(ID, ANA, List.of(LEO, ANA), true, NOW));
        final Mission sent = Mission.send(ID, ANA, List.of(LEO, LUZ), true, NOW);
        fails(CHANGED, () -> sent.accept(LEO).finish(LEO));
        fails("NOT_FOUND", () -> sent.accept(ANA));
        final Mission going = sent.accept(LEO).accept(LUZ);
        assertThat(sent.accept(LEO).isGoing()).isFalse();
        assertThat(going.isGoing()).isTrue();
        final Mission done = going.finish(LUZ);
        assertThat(done.status()).isEqualTo(Mission.Status.DONE);
        assertThat(done.isGoing()).isFalse();
        fails(CHANGED, done::cancel);
        fails("NOT_FOUND", () -> done.accept(LEO));
        assertThat(sent.cancel().isOpen()).isFalse();
    }

    private static void fails(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }
}
