package com.koinonia.people.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.CommunityVerifier;
import com.koinonia.access.VerificationDesk;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.model.Baptism;
import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.Membership;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.RecordFacts;
import com.koinonia.people.usecase.PersonalDataUseCasesTest.Direct;
import com.koinonia.people.usecase.PersonalDataUseCasesTest.FakePeople;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DeclarationUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final LocalDate BIRTH = LocalDate.of(1980, 3, 2);
    private static final String SUPPORT = "La reconoció el pastor";

    private final Moving clock = new Moving();
    private final FakePeople people = new FakePeople();
    private final Allowed consents = new Allowed();
    private final Verifier verifier = new Verifier();
    private final InMemoryRecords records = new InMemoryRecords();
    private final InMemoryDeclarations declarations = new InMemoryDeclarations();
    private final SentNotices notices = new SentNotices();
    private final DeclareUseCase declare =
            new DeclareUseCase(people, new Desk(), consents, declarations, notices, new Direct(), clock);
    private final AnswerDeclarationsUseCase answer =
            new AnswerDeclarationsUseCase(people, verifier, declarations, records, notices,
                    new Direct(), clock);
    private final UUID ana = people.add("ana").id();
    private final UUID secretary = people.add("secretary").id();

    @BeforeEach
    void anaIsOutside() {
        people.outside().add(ana);
    }

    @Test
    void aDeclarationNeedsConsentAnAdultAndSomeoneOutside() {
        consents.given = Set.of();
        assertRejected("CONSENT_NEEDED", () -> send(BIRTH));
        consents.given = Set.of(Purpose.PERSONAL_DATA);
        assertRejected("INVALID_DATA", () -> send(null));
        assertRejected("UNDERAGE", () -> send(LocalDate.of(2012, 1, 1)));
        assertThat(declare.view("ana")).isEmpty();
        assertThat(send(BIRTH).phone()).isEqualTo("+573001234567");
        people.outside().clear();
        assertRejected("ALREADY_IN_COMMUNITY", () -> send(BIRTH));
        declare.withdraw("ana");
        assertThat(declare.view("ana")).isEmpty();
    }

    @Test
    void correctingItKeepsThePlaceAndARejectionCanBeSentAgain() {
        send(BIRTH);
        clock.now = NOW.plus(Duration.ofHours(1));
        assertThat(send(BIRTH)).satisfies(sent -> {
            assertThat(sent.version()).isEqualTo(2);
            assertThat(sent.sentAt()).isEqualTo(NOW);
        });
        assertRejected("DECLARATION_CHANGED", () -> answer.reject("secretary", ana, "No la conocemos", 1));
        assertRejected("INVALID_DATA", () -> answer.reject("secretary", ana, " ", 2));
        answer.reject("secretary", ana, "No la conocemos", 2);
        assertThat(declare.view("ana")).get().extracting(Declaration::answer).isEqualTo("No la conocemos");
        assertThat(told(ana)).containsExactly(NoticeKind.ACCOUNT_ANSWERED);
        assertThat(told(secretary)).containsExactly(NoticeKind.VERIFICATION_WAITING);
        assertThat(answer.open("secretary")).isEmpty();
        assertRejected("DECLARATION_CHANGED", () -> answer.review("secretary", ana));
        assertThat(send(BIRTH)).satisfies(sent -> {
            assertThat(sent.answer()).isNull();
            assertThat(sent.sentAt()).isEqualTo(clock.now);
        });
        assertThat(told(secretary)).hasSize(2);
        declarations.busy = true;
        assertRejected("DECLARATION_CHANGED", () -> send(BIRTH));
        assertRejected("DECLARATION_CHANGED", () -> answer.reject("secretary", ana, "No la conocemos", 3));
        assertRejected("DECLARATION_CHANGED", () -> answer.join("secretary", ana, UUID.randomUUID(), SUPPORT, 3));
    }

    @Test
    void someoneKnownIsJoinedToTheirRecordWhichDoesNotChange() {
        final UUID old = record("Ana Maria Prueba", BIRTH, null);
        record("Otra Persona", BIRTH, null);
        send(BIRTH);
        final AnswerDeclarationsUseCase.Review review = answer.review("secretary", ana);
        assertThat(review.similar()).extracting(OfficialRecord::id).containsExactly(old);
        assertThat(review.withdrawn()).isFalse();
        assertThat(records.reads).contains(ana);
        assertRejected("NOT_FOUND", () -> answer.join("secretary", ana, UUID.randomUUID(), SUPPORT, 1));
        send(BIRTH);
        answer.join("secretary", ana, old, SUPPORT, 1);
        assertThat(records.findByAccount(ana)).get().satisfies(joined -> {
            assertThat(joined.id()).isEqualTo(old);
            assertThat(joined.facts().baptism()).isEqualTo(Baptism.UNVERIFIED);
        });
        assertThat(records.history(old).getFirst().note()).isEqualTo(SUPPORT);
        assertThat(verifier.verified).containsExactly(ana);
        assertThat(declarations.stored).isEmpty();
    }

    @Test
    void theRecordOfAnotherPersonOrOfAMinorIsNeverJoined() {
        final UUID taken = record("Ana Prueba", BIRTH, UUID.randomUUID());
        final UUID minor = record("Ana Prueba", LocalDate.of(2012, 1, 1), null);
        send(BIRTH);
        assertRejected("RECORD_ALREADY_LINKED", () -> answer.join("secretary", ana, taken, SUPPORT, 1));
        send(BIRTH);
        assertRejected("ADULTS_ONLY", () -> answer.join("secretary", ana, minor, SUPPORT, 1));
        assertThat(verifier.verified).isEmpty();
    }

    @Test
    void anAccountThatAlreadyHasARecordOnlySeesThatOne() {
        final UUID own = record("Nombre Distinto", null, ana);
        record("Ana Prueba", BIRTH, null);
        send(BIRTH);
        assertThat(answer.review("secretary", ana).similar()).extracting(OfficialRecord::id).containsExactly(own);
        answer.join("secretary", ana, own, SUPPORT, 1);
        assertThat(records.findByAccount(ana)).get().satisfies(joined -> {
            assertThat(joined.facts().legalName()).isEqualTo("Nombre Distinto");
            assertThat(joined.facts().birthDate()).isEqualTo(BIRTH);
        });
        assertThat(verifier.verified).containsExactly(ana);
    }

    @Test
    void someoneNewGetsARecordWithWhatTheOfficeConfirmed() {
        send(BIRTH);
        final RecordFacts confirmed = facts("Ana Prueba", BIRTH, Baptism.UNVERIFIED);
        assertRejected("ADULTS_ONLY", () -> answer.register("secretary", ana,
                facts("Ana Prueba", null, null), checked(false), 1));
        final UUID similar = record("Ana Prueba", BIRTH, null);
        assertRejected("POSSIBLE_DUPLICATE",
                () -> answer.register("secretary", ana, confirmed, checked(false), 1));
        assertThat(verifier.verified).isEmpty();
        assertThat(told(ana)).isEmpty();
        answer.register("secretary", ana, confirmed, checked(true), 1);
        assertThat(told(ana)).containsExactly(NoticeKind.ACCOUNT_VERIFIED);
        assertThat(records.findByAccount(ana)).get().satisfies(created -> {
            assertThat(created.id()).isNotEqualTo(similar);
            assertThat(created.facts().baptism()).isEqualTo(Baptism.UNVERIFIED);
        });
        assertThat(verifier.verified).containsExactly(ana);
        send(BIRTH);
        records.busy = true;
        assertRejected("RECORD_ALREADY_LINKED",
                () -> answer.register("secretary", ana, confirmed, checked(true), 1));
    }

    @Test
    void whatWasDeclaredIsNotKeptWithoutCheckingItOneByOne() {
        send(BIRTH);
        final RecordFacts declared = facts("Ana Prueba", BIRTH, Baptism.CONFIRMED);
        assertRejected("INVALID_DATA", () -> answer.register("secretary", ana, declared,
                new AnswerDeclarationsUseCase.Check(SUPPORT, Set.of(), true), 1));
        send(BIRTH);
        assertRejected("INVALID_DATA", () -> answer.register("secretary", ana, declared, checked(true),
                declarations.stored.get(ana).version()));
        assertThat(verifier.verified).isEmpty();
        send(BIRTH);
        answer.register("secretary", ana, declared,
                new AnswerDeclarationsUseCase.Check(SUPPORT, EnumSet.allOf(RecordFacts.Field.class), true),
                declarations.stored.get(ana).version());
        assertThat(records.findByAccount(ana).orElseThrow().facts().baptism()).isEqualTo(Baptism.CONFIRMED);
    }

    private static AnswerDeclarationsUseCase.Check checked(boolean anyway) {
        return new AnswerDeclarationsUseCase.Check(SUPPORT, Set.of(RecordFacts.Field.LEGAL_NAME,
                RecordFacts.Field.BIRTH_DATE, RecordFacts.Field.MEMBERSHIP), anyway);
    }

    @Test
    void onlyTheOfficeAnswersAndNeverThemselves() {
        send(BIRTH);
        assertThat(answer.open("secretary")).singleElement()
                .satisfies(waiting -> assertThat(waiting.author().id()).isEqualTo(ana));
        assertRejected("FORBIDDEN", () -> answer.open("ana"));
        assertRejected("FORBIDDEN", () -> answer.review("ana", ana));
        assertRejected("OWN_RECORD", () -> answer.reject("secretary", secretary, "No la conocemos", 1));
        assertRejected("OWN_RECORD", () -> answer.join("secretary", secretary, secretary, SUPPORT, 1));
    }

    private List<NoticeKind> told(UUID person) {
        return notices.all().stream().filter(sent -> sent.accountId().equals(person)).map(SentNotices.Sent::kind)
                .toList();
    }

    private Declaration send(LocalDate birth) {
        return declare.send("ana", facts("Ana Prueba", birth, Baptism.CONFIRMED), "300 123 4567", "El coro");
    }

    private UUID record(String name, LocalDate birth, UUID account) {
        final OfficialRecord stored = new OfficialRecord(UUID.randomUUID(), account, null,
                facts(name, birth, Baptism.UNVERIFIED), false, 1);
        records.stored.put(stored.id(), stored);
        return stored.id();
    }

    private static RecordFacts facts(String name, LocalDate birth, Baptism baptism) {
        return new RecordFacts(name, birth, Membership.MEMBER, null, null, baptism, null, null, null, null, null, null);
    }

    private static void assertRejected(String code, Runnable action) {
        assertThatThrownBy(action::run).extracting("code").isEqualTo(code);
    }

    /** The person who asks also serves here, and is never told about themselves. */
    private final class Desk implements VerificationDesk {
        @Override
        public void ask(String subject) {
            assertThat(subject).isEqualTo("ana");
        }

        @Override
        public List<UUID> attendants() {
            return List.of(secretary, ana);
        }
    }

    private static final class Allowed implements Consents {
        @Override
        public int policyVersion() {
            return 1;
        }

        private Set<Purpose> given = Set.of(Purpose.PERSONAL_DATA);

        @Override
        public Set<Purpose> given(UUID accountId) {
            return given;
        }

        @Override
        public Set<Purpose> givenUntilCommit(UUID accountId) {
            return given;
        }
    }

    private static final class Verifier implements CommunityVerifier {
        private final List<UUID> verified = new ArrayList<>();

        @Override
        public void verify(String subject, UUID accountId) {
            verified.add(accountId);
        }

        @Override
        public boolean wasWithdrawn(UUID accountId) {
            return false;
        }
    }

    private static final class Moving extends Clock {
        private Instant now = NOW;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
