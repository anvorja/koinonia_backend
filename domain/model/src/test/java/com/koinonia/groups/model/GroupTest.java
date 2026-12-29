package com.koinonia.groups.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.ErrorKind;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GroupTest {
    private static final Instant NOW = Instant.parse("2026-12-27T15:00:00Z");
    private static final LocalTime EVENING = LocalTime.of(19, 30);
    private static final Group.Details DETAILS = details("Grupo  Norte ", 8);
    private final UUID ana = UUID.randomUUID();
    private final UUID beto = UUID.randomUUID();

    @Test
    void oneInTheHomeOfWhoProposesItIsReadyForThePastor() {
        final Group group = Group.atHome(ana, DETAILS, " Calle falsa 123 ", NOW);
        assertThat(group.details().name()).isEqualTo("Grupo Norte");
        assertThat(group.place()).isEqualTo("Calle falsa 123");
        assertThat(group.isHostedBy(ana)).isTrue();
        assertThat(group.isOfficial()).isFalse();
        assertThat(group.toString()).doesNotContain("falsa");
        final Group official = group.approve(NOW);
        assertThat(official.isOfficial()).isTrue();
        assertThat(official.version()).isEqualTo(2);
        assertThatThrownBy(() -> official.approve(NOW)).isInstanceOf(GroupException.class);
    }

    @Test
    void nobodyApprovesItWithoutTheHost() {
        final Group group = Group.hostedBy(beto, ana, DETAILS, NOW);
        assertThat(group.place()).isNull();
        assertThatThrownBy(() -> group.approve(NOW)).hasMessageContaining("recibe").isInstanceOf(GroupException.class);
        assertThat(group.open("Calle falsa 123", NOW).approve(NOW).place()).isEqualTo("Calle falsa 123");
        final Group left = group.open("Calle falsa 123", NOW).withoutHost(NOW);
        assertThat(left.place()).isNull();
        assertThat(left.hostId()).isNull();
        assertThat(left.isHostedBy(beto)).isFalse();
    }

    @Test
    void whatIsReturnedIsCorrectedAndWhatIsRejectedStays() {
        final Group group = Group.atHome(ana, DETAILS, "Calle falsa 123", NOW);
        final Group returned = group.giveBack("Otra hora, por favor", NOW);
        assertThat(returned.note()).isEqualTo("Otra hora, por favor");
        assertThatThrownBy(() -> returned.approve(NOW)).isInstanceOf(GroupException.class);
        assertThat(returned.edit(DETAILS, NOW).status()).isEqualTo(GroupStatus.PROPOSED);
        final Group moved = returned.moveTo(beto, null, NOW);
        assertThat(moved.status()).isEqualTo(GroupStatus.PROPOSED);
        assertThat(moved.hostAgreed()).isFalse();
        assertThat(moved.place()).isNull();
        final Group rejected = group.reject("Ya hay uno igual", NOW);
        assertThatThrownBy(() -> rejected.edit(DETAILS, NOW)).isInstanceOf(GroupException.class);
        assertThatThrownBy(() -> rejected.moveTo(ana, "Calle falsa 123", NOW)).isInstanceOf(GroupException.class);
        assertThatThrownBy(() -> group.reject("no", NOW)).isInstanceOf(GroupException.class);
        assertThatThrownBy(() -> group.giveBack(null, NOW)).isInstanceOf(GroupException.class);
    }

    @Test
    void anOfficialOneChangesWithoutLosingItsNameNorItsApproval() {
        final Group official = Group.atHome(ana, DETAILS, "Calle falsa 123", NOW).approve(NOW);
        final Group edited = official.edit(details("Otro nombre", 20), NOW);
        assertThat(edited.isOfficial()).isTrue();
        assertThat(edited.details().name()).isEqualTo("Grupo Norte");
        assertThat(edited.details().capacity()).isEqualTo(20);
        final Group moved = official.moveTo(ana, "Carrera falsa 9", NOW);
        assertThat(moved.isOfficial()).isTrue();
        assertThat(moved.place()).isEqualTo("Carrera falsa 9");
        assertThat(official.withoutProposer(NOW).proposedBy()).isNull();
    }

    @Test
    void anOfficialOneStopsForAWhileAndGoesOn() {
        final Group proposed = Group.atHome(ana, DETAILS, "Calle falsa 123", NOW);
        assertThatThrownBy(() -> proposed.pause("Falta alguien", NOW)).isInstanceOf(GroupException.class);
        final Group official = proposed.approve(NOW);
        assertThatThrownBy(() -> official.resume(NOW)).isInstanceOf(GroupException.class);
        assertThatThrownBy(() -> official.pause("no", NOW)).isInstanceOf(GroupException.class);
        final Group paused = official.pause(" Falta alguien ", NOW);
        assertThat(paused.pausedWhy()).isEqualTo("Falta alguien");
        assertThat(paused.isOfficial()).isTrue();
        assertThat(paused.edit(DETAILS, NOW).withoutHost(NOW).isPaused()).isTrue();
        assertThatThrownBy(() -> paused.pause("Falta alguien", NOW)).isInstanceOf(GroupException.class);
        final Group resumed = paused.resume(NOW);
        assertThat(resumed.isPaused()).isFalse();
        assertThat(resumed.version()).isEqualTo(4);
    }

    @Test
    void onlyAnOfficialOneHasAWhatsAppGroup() {
        final Group proposed = Group.atHome(ana, DETAILS, "Calle falsa 123", NOW);
        assertThatThrownBy(() -> proposed.chatAt("https://chat.whatsapp.com/ABCDEF123456", NOW))
                .isInstanceOf(GroupException.class);
        final Group official = proposed.approve(NOW);
        final Group linked = official.chatAt("https://chat.whatsapp.com/ABCDEF123456?mode=ems", NOW);
        assertThat(linked.chat()).isEqualTo("https://chat.whatsapp.com/ABCDEF123456");
        assertThat(linked.version()).isEqualTo(official.version() + 1);
        assertThatThrownBy(() -> linked.chatAt("https://otra.test/x", NOW)).hasMessageContaining("WhatsApp");
        assertThat(linked.chatAt(null, NOW).chat()).isNull();
    }

    @Test
    void incompleteDetailsAreExplained() {
        for (final Group.Details wrong : List.of(details("a", 8), details(null, 8), details("Norte", 1),
                details("Norte", 51), details("x".repeat(81), 8),
                new Group.Details("Norte", "Corto", "Centro", DayOfWeek.MONDAY, EVENING, 8),
                new Group.Details("Norte", "Leemos y oramos", "C", DayOfWeek.MONDAY, EVENING, 8),
                new Group.Details("Norte", "Leemos y oramos", "Centro", null, EVENING, 8),
                new Group.Details("Norte", "Leemos y oramos", "Centro", DayOfWeek.MONDAY, null, 8))) {
            assertThatThrownBy(() -> Group.hostedBy(beto, ana, wrong, NOW)).isInstanceOf(GroupException.class);
        }
        assertThatThrownBy(() -> Group.atHome(ana, DETAILS, "", NOW)).isInstanceOf(GroupException.class);
    }

    @Test
    void aNoWaitsThirtyDaysAndForgetsTheMessage() {
        final Membership asked = Membership.ask(UUID.randomUUID(), ana, " Hola ", NOW);
        assertThat(asked.message()).isEqualTo("Hola");
        assertThat(asked.blocksAsking(NOW)).isTrue();
        assertThat(asked.answer(true, NOW).isIn()).isTrue();
        final Membership declined = asked.answer(false, NOW);
        assertThat(declined.isIn()).isFalse();
        assertThat(declined.message()).isNull();
        assertThat(declined.blocksAsking(NOW.plus(Duration.ofDays(29)))).isTrue();
        assertThat(declined.blocksAsking(NOW.plus(Duration.ofDays(30)))).isFalse();
        assertThatThrownBy(() -> declined.answer(true, NOW)).isInstanceOf(GroupException.class);
        assertThat(Membership.ask(UUID.randomUUID(), ana, null, NOW).message()).isNull();
        assertThat(Membership.ask(UUID.randomUUID(), ana, " ", NOW).message()).isNull();
        assertThatThrownBy(() -> Membership.ask(UUID.randomUUID(), ana, "x".repeat(301), NOW))
                .isInstanceOf(GroupException.class);
    }

    @Test
    void everyRefusalTellsTheReaderWhatToDo() {
        assertThat(List.of(GroupException.notFound(), GroupException.personNotFound()))
                .extracting(GroupException::getKind).containsOnly(ErrorKind.NOT_FOUND);
        assertThat(List.of(GroupException.onlyCommunity(), GroupException.ownGroup(),
                GroupException.ownPause(), GroupException.ownLeadership()))
                .extracting(GroupException::getKind).containsOnly(ErrorKind.FORBIDDEN);
        assertThat(List.of(GroupException.full(), GroupException.askLater(), GroupException.tooMany(),
                GroupException.paused(), GroupException.noMeeting(), GroupException.notReady("Falta algo")))
                .extracting(GroupException::getKind).containsOnly(ErrorKind.CONFLICT);
        assertThat(GroupException.tooMany()).hasMessageContaining("3");
        assertThat(new GroupEvent(ana, GroupEvent.Kind.APPROVED, beto, NOW).by()).isEqualTo(beto);
    }

    private static Group.Details details(String name, int capacity) {
        return new Group.Details(name, "Leemos la Biblia y oramos", "Centro", DayOfWeek.THURSDAY, EVENING, capacity);
    }
}
