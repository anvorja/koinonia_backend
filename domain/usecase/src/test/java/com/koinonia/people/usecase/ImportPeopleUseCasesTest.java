package com.koinonia.people.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.AccountOpener;
import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.ImportJob.RowResult;
import com.koinonia.people.model.ImportJob.Totals;
import com.koinonia.people.model.ImportRow;
import com.koinonia.people.model.OfficialRecord;
import com.koinonia.people.model.PeopleSheet;
import com.koinonia.people.model.SheetRow;
import com.koinonia.people.model.gateways.ImportRepository;
import com.koinonia.people.usecase.GiveAccessUseCase.Given;
import com.koinonia.people.usecase.PersonalDataUseCasesTest.Direct;
import com.koinonia.people.usecase.PersonalDataUseCasesTest.FakePeople;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.ErrorKind;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** From a file to people who can sign in. */
class ImportPeopleUseCasesTest {
    private static final List<String> HEADERS =
            List.of("id_origen", "nombres", "apellidos", "estado_membresia", "fecha_nacimiento", "correo", "clave");

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);
    private final UnitOfWork direct = new Direct();
    private final FakePeople people = new FakePeople();
    private final InMemoryRecords records = new InMemoryRecords();
    private final Imports jobs = new Imports();
    private final List<SheetRow> file = new ArrayList<>(List.of(row(2, "K-1", "Ana", "1990-05-14", "ana@ejemplo.test"),
            row(3, "K-2", "Beto", "2012-05-14", "beto@ejemplo.test"), row(4, "K-3", "Clara", "1980-05-14", ""),
            row(5, "K-4", "Dora", "mañana", "")));
    private final ImportPeopleUseCase imports = new ImportPeopleUseCase(people, records, jobs,
            content -> new PeopleSheet(HEADERS, file), direct, clock);
    private final Opener opener = new Opener();
    private final GiveAccessUseCase access = new GiveAccessUseCase(people, opener, records, direct, clock);
    private final UUID secretary = people.add("secretary").id();

    ImportPeopleUseCasesTest() {
        people.add("ana");
    }

    @Test
    void nothingHappensUntilSomeoneConfirmsAndRepeatingTheFileAddsNobody() {
        final ImportJob job = upload();
        assertThat(job.ignoredColumns()).containsExactly("clave");
        assertThat(records.stored).isEmpty();
        assertThat(confirm(job, Set.of()).totals()).isEqualTo(new Totals(3, 0, 0, 1));
        assertThat(imports.view("secretary", job.id())).satisfies(view -> {
            assertThat(view.review().rows()).isEmpty();
            assertThat(view.results()).hasSize(4);
        });
        assertThat(confirm(upload(), Set.of()).totals()).isEqualTo(new Totals(0, 0, 3, 1));
        assertThat(records.stored).hasSize(3);

        file.set(0, row(2, "K-1", "Ana", "1990-05-15", ""));
        assertThat(confirm(upload(), Set.of()).totals().updated()).isZero();
        assertThat(confirm(upload(), Set.of(2)).totals().updated()).isOne();
        assertThat(records.stored.values()).extracting(OfficialRecord::facts).first().satisfies(facts -> {
            assertThat(facts.birthDate()).isEqualTo("1990-05-15");
            assertThat(facts.email()).isEqualTo("ana@ejemplo.test");
        });
        assertThat(imports.latest("secretary")).hasSize(4);
    }

    @Test
    void onlyWhatWasReviewedIsConfirmed() {
        final ImportJob job = upload();
        final String seen = review(job);
        final ImportJob other = upload();
        confirm(other, Set.of());
        assertRejected("IMPORT_OUTDATED", () -> imports.confirm("secretary", job.id(), seen, Set.of()));
        imports.discard("secretary", job.id());
        assertRejected("IMPORT_FINISHED", () -> imports.discard("secretary", job.id()));
        assertRejected("IMPORT_NOT_FOUND", () -> imports.view("secretary", UUID.randomUUID()));
        assertRejected("IMPORT_NOT_FOUND", () -> imports.discard("secretary", UUID.randomUUID()));
        assertRejected("IMPORT_NOT_FOUND",
                () -> imports.confirm("secretary", UUID.randomUUID(), seen, Set.of()));
        records.stored.clear();
        records.busy = true;
        final ImportJob late = upload();
        assertRejected("IMPORT_OUTDATED", () -> confirm(late, Set.of()));
    }

    @Test
    void onlyTheOfficeImportsAndGivesAccess() {
        assertRejected("FORBIDDEN", () -> imports.upload("ana", "x.xlsx", new byte[0]));
        assertRejected("FORBIDDEN", () -> imports.latest("ana"));
        assertRejected("FORBIDDEN", () -> access.give("ana", List.of(UUID.randomUUID())));
        assertRejected("FORBIDDEN", () -> access.hasOwnPassword("ana", UUID.randomUUID()));
    }

    @Test
    void eachPersonGetsTheirPasswordOrTheReasonWhyNot() {
        confirm(upload(), Set.of());
        final List<UUID> ids = new ArrayList<>(records.stored.keySet());
        ids.add(UUID.randomUUID());
        final List<Given> given = access.give("secretary", ids);
        assertThat(given).extracting(Given::temporaryPassword).containsExactly("password-1", null, null, null);
        assertThat(given).extracting(Given::problem).satisfiesExactly(none -> assertThat(none).isNull(),
                minor -> assertThat(minor).contains("mayor de edad"), mail -> assertThat(mail).contains("correo"),
                unknown -> assertThat(unknown).contains("No encontramos"));
        assertThat(given.getFirst().toString()).doesNotContain("password");
        assertThat(records.findById(ids.getFirst()).orElseThrow().accountId()).isNotNull();
        assertThat(access.give("secretary", ids.subList(0, 1))).extracting(Given::temporaryPassword)
                .containsExactly("password-2");
        assertThat(access.hasOwnPassword("secretary", ids.getFirst())).isFalse();
        opener.used = true;
        assertThat(access.hasOwnPassword("secretary", ids.getFirst())).isTrue();
        assertThat(access.hasOwnPassword("secretary", ids.get(1))).as("without an account").isFalse();
        assertThatThrownBy(() -> access.hasOwnPassword("secretary", UUID.randomUUID()))
                .hasMessageContaining("No encontramos");
        assertThat(access.give("secretary", ids.subList(0, 1))).extracting(Given::problem)
                .containsExactly("Ya la usó");
    }

    @Test
    void aRecordIsJoinedToOneAccountOnly() {
        confirm(upload(), Set.of());
        final UUID ana = records.stored.keySet().iterator().next();
        records.busy = true;
        assertThat(access.give("secretary", List.of(ana)).getFirst().problem()).contains("ya están unidas");
        records.busy = false;
        records.link(ana, secretary, clock.instant());
        assertThat(access.give("secretary", List.of(ana)).getFirst().problem()).contains("otra persona");
    }

    private ImportJob upload() {
        return imports.upload("secretary", "personas.xlsx", new byte[] {1});
    }

    private String review(ImportJob job) {
        return imports.view("secretary", job.id()).review().fingerprint();
    }

    private ImportJob confirm(ImportJob job, Set<Integer> approved) {
        return imports.confirm("secretary", job.id(), review(job), approved);
    }

    private static SheetRow row(int number, String code, String name, String birthDate, String email) {
        return new SheetRow(number, Map.of("id_origen", code, "nombres", name, "apellidos", "Prueba",
                "estado_membresia", "Asistente", "fecha_nacimiento", birthDate, "correo", email, "clave", "x"),
                Set.of());
    }

    private static void assertRejected(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(DomainException.class).extracting("code").isEqualTo(code);
    }

    private static final class Opener implements AccountOpener {
        private int count;
        private boolean used;

        @Override
        public Opened open(String subject, String email, String name) {
            return new Opened(UUID.randomUUID(), "password-" + ++count, Instant.MAX);
        }

        @Override
        public Opened renew(String subject, UUID accountId) {
            if (used) {
                throw new AlreadyUsed();
            }
            return new Opened(accountId, "password-" + ++count, Instant.MAX);
        }

        @Override
        public boolean hasOwnPassword(String subject, UUID accountId) {
            return used;
        }
    }

    private static final class AlreadyUsed extends DomainException {
        AlreadyUsed() {
            super("USED", ErrorKind.CONFLICT, "Ya la usó");
        }
    }

    private static final class Imports implements ImportRepository {
        private final Map<UUID, ImportJob> stored = new HashMap<>();
        private final Map<UUID, List<ImportRow>> waiting = new HashMap<>();
        private final Map<UUID, List<RowResult>> done = new HashMap<>();

        @Override
        public void add(ImportJob job, List<ImportRow> rows) {
            stored.put(job.id(), job);
            waiting.put(job.id(), rows);
        }

        @Override
        public Optional<ImportJob> find(UUID id) {
            return Optional.ofNullable(stored.get(id));
        }

        @Override
        public Optional<ImportJob> lock(UUID id) {
            return find(id);
        }

        @Override
        public List<ImportRow> rows(UUID id) {
            return waiting.get(id);
        }

        @Override
        public List<RowResult> results(UUID id) {
            return done.get(id);
        }

        @Override
        public void finish(ImportJob job, UUID finishedBy, List<RowResult> results) {
            stored.put(job.id(), job);
            done.put(job.id(), results);
        }

        @Override
        public void expire(Instant createdBefore, Instant now) {
            assertThat(createdBefore).isBefore(now);
        }

        @Override
        public List<ImportJob> findLatest(int limit) {
            return List.copyOf(stored.values());
        }
    }
}
