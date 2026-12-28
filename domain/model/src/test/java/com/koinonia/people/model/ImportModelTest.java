package com.koinonia.people.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.people.model.Figures.AgeGroup;
import com.koinonia.people.model.ImportReview.ReviewedRow;
import com.koinonia.people.model.ImportReview.Status;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImportModelTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
    private static final UUID KEEPER = UUID.randomUUID();
    private static final RecordFacts ANA = facts("Ana Prueba", LocalDate.of(1990, 5, 14), "ana@ejemplo.test");

    @ParameterizedTest
    @CsvSource({"2026-01-01,0,CHILD", "2014-12-25,12,TEENAGER", "2008-12-26,17,TEENAGER", "2008-12-25,18,YOUNG",
        "1997-12-25,29,ADULT", "1966-12-26,59,ADULT", "1966-12-25,60,SENIOR"})
    void theAgeAndItsGroupFollowTheBirthDate(LocalDate birth, int age, AgeGroup group) {
        final Figures figures = Figures.of(facts("Ana Prueba", birth, null), TODAY);
        assertThat(figures.age()).isEqualTo(age);
        assertThat(figures.ageGroup()).isEqualTo(group);
    }

    @ParameterizedTest
    @CsvSource({"1990-12-25,2026-12-25", "1990-12-24,2027-12-24", "1990-12-31,2026-12-31",
        "2004-02-29,2027-02-28"})
    void theNextBirthdayIsTodayOrLater(LocalDate birth, LocalDate next) {
        assertThat(Figures.of(facts("Ana Prueba", birth, null), TODAY).nextBirthday()).isEqualTo(next);
    }

    @Test
    void theYearsCountOnlyForWhoStillAttendsOrIsAMember() {
        final LocalDate since = LocalDate.of(2020, 1, 10);
        assertThat(Figures.of(related(Membership.MEMBER, since, since), TODAY))
                .isEqualTo(new Figures(null, null, null, 6, 6));
        assertThat(Figures.of(related(Membership.RECOGNIZED, since, null), TODAY).yearsAsMember()).isNull();
        assertThat(Figures.of(related(Membership.INACTIVE, since, since), TODAY))
                .isEqualTo(new Figures(null, null, null, null, null));
        assertThat(Figures.of(related(Membership.MEMBER, null, null), TODAY).yearsAttending()).isNull();
    }

    @Test
    void namesAreComparedAsPeopleDo() {
        final LocalDate birth = LocalDate.of(1990, 5, 14);
        assertThat(Names.fold("  JOSÉ   Muñoz ")).isEqualTo("jose munoz");
        assertThat(Names.maybeSame(ANA, facts("Otra Persona", null, "ana@ejemplo.test"))).isTrue();
        assertThat(Names.maybeSame(ANA, facts("ÁNA prueba", null, null))).isTrue();
        assertThat(Names.maybeSame(facts("Ana Prueba", null, null), ANA)).isTrue();
        assertThat(Names.maybeSame(ANA, facts("Ana María Prueba", birth, "otro@ejemplo.test"))).isTrue();
        assertThat(Names.maybeSame(ANA, facts("Ana Otra", birth, null))).isFalse();
        assertThat(Names.maybeSame(ANA, facts("Ana Prueba", birth.plusDays(1), null))).isFalse();
    }

    @Test
    void theFactsMustAgreeWithEachOther() {
        final LocalDate day = LocalDate.of(2020, 1, 10);
        assertInvalid(related(Membership.MEMBER, day, day.minusDays(1)), "antes de asistir");
        assertInvalid(new RecordFacts("Ana Prueba", null, Membership.MEMBER, null, null, Baptism.UNVERIFIED, day, null,
                null, null, null, null), "bautismo confirmado");
        assertInvalid(facts("Ana Prueba", null, "ana@ejemplo"), "correo");
        final RecordFacts clean = new RecordFacts("Ana Prueba", null, Membership.MEMBER, day, day, null, day,
                " ANA@Ejemplo.test ", " Laureles ", "", "Norte", null).validate(TODAY);
        assertThat(clean.baptism()).isEqualTo(Baptism.CONFIRMED);
        assertThat(clean.email()).isEqualTo("ana@ejemplo.test");
        assertThat(clean.occupation()).isNull();
        assertThat(ANA.validate(TODAY).baptism()).isEqualTo(Baptism.UNVERIFIED);
        assertThat(ANA.withOwnAnswers("Belén", "Docente").differences(ANA)).extracting("field")
                .containsExactly(RecordFacts.Field.NEIGHBORHOOD, RecordFacts.Field.OCCUPATION);
    }

    private static void assertInvalid(RecordFacts facts, String reason) {
        assertThatThrownBy(() -> facts.validate(TODAY)).hasMessageContaining(reason);
    }

    @Test
    void whatAFileLeavesEmptyErasesNothing() {
        final LocalDate day = LocalDate.of(2018, 3, 4);
        final RecordFacts current = new RecordFacts("Ana Prueba", day, Membership.MEMBER, day, day,
                Baptism.CONFIRMED, day, "ana@ejemplo.test", "Laureles", "Docente", "Norte", null);
        final RecordFacts empty = new RecordFacts("Ana Prueba", null, Membership.MEMBER, null, null,
                Baptism.UNVERIFIED, null, null, null, null, null, null);
        assertThat(current.updatedWith(empty)).isEqualTo(current);
        final RecordFacts other = current.updatedWith(new RecordFacts("Ana Prueba", null, Membership.RECOGNIZED, null,
                null, Baptism.NOT_BAPTIZED, null, null, "Belén", null, null, null));
        assertThat(other.memberSince()).isNull();
        assertThat(other.baptizedOn()).isNull();
        assertThat(other.neighborhood()).isEqualTo("Belén");
    }

    @Test
    void theDeclaredBirthDateOnlyFillsAnEmptyOneThatItDoesNotContradict() {
        final LocalDate since = LocalDate.of(2018, 3, 4);
        final LocalDate birth = LocalDate.of(1990, 5, 14);
        final RecordFacts current = new RecordFacts("Ana Prueba", null, Membership.RECOGNIZED, since, null,
                Baptism.UNVERIFIED, null, null, null, null, null, null);
        assertThat(current.withMissingBirthDate(null)).isSameAs(current);
        assertThat(current.withMissingBirthDate(since.plusDays(1))).isSameAs(current);
        final RecordFacts filled = current.withMissingBirthDate(birth);
        assertThat(filled.birthDate()).isEqualTo(birth);
        assertThat(filled.attendingSince()).isEqualTo(since);
        assertThat(filled.withMissingBirthDate(since)).isSameAs(filled);
    }

    @Test
    void aRowOfTheTemplateIsUnderstood() {
        final ImportRow row = ImportRow.read(row(2, Map.of("Barrio", "Laureles", "fecha_nacimiento", "14/5/1990",
                "inicio_membresia", "2019-08-18", "bautismo_confirmado", "Sí")), TODAY);
        assertThat(row.problems()).isEmpty();
        assertThat(row.facts().legalName()).isEqualTo("Ana Prueba");
        assertThat(row.facts().birthDate()).isEqualTo("1990-05-14");
        assertThat(row.facts().neighborhood()).isEqualTo("Laureles");
        assertThat(row.facts().baptism()).isEqualTo(Baptism.CONFIRMED);
        assertThat(row.facts().address()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"direccion", "Dirección", "Domicilio"})
    void theAddressIsOptionalAndLimited(String header) {
        final ImportRow row = ImportRow.read(row(2, Map.of(header, " Calle 1 # 2-3 ")), TODAY);
        assertThat(row.problems()).isEmpty();
        assertThat(row.facts().address()).isEqualTo("Calle 1 # 2-3");
        final String tooLong = "C".repeat(RecordFacts.ADDRESS_MAX + 1);
        assertThat(ImportRow.read(row(3, Map.of(header, tooLong)), TODAY).isUsable()).isFalse();
    }

    @Test
    void everyProblemOfARowIsToldAtOnce() {
        final Map<String, String> cells = new HashMap<>(Map.of("id_origen", "K 1", "apellidos", "P".repeat(130),
                "estado_membresia", "Amigo", "fecha_nacimiento", "31/2/1990", "correo", ""));
        final ImportRow row = ImportRow.read(new SheetRow(3, cells, Set.of("nombres", "clave")), TODAY);
        assertThat(row.isUsable()).isFalse();
        assertThat(row.label()).hasSize(RecordFacts.NAME_MAX);
        assertThat(row.problems()).hasSize(4).anyMatch(problem -> problem.contains("fórmula"))
                .anyMatch(problem -> problem.contains("letras, números"))
                .anyMatch(problem -> problem.startsWith("estado_membresia"))
                .anyMatch(problem -> problem.startsWith("fecha_nacimiento"));
        assertThat(ImportRow.read(new SheetRow(4, Map.of("nombres", "Ana"), Set.of()), TODAY).problems()).hasSize(3);
        assertThat(ImportRow.read(row(5, Map.of("correo", "nada")), TODAY).problems())
                .containsExactly("Revisa el correo.");
    }

    @Test
    void aFileWithoutTheNeededColumnsIsRejectedWhole() {
        final List<String> headers = List.of("id_origen", "nombres", "apellidos", "estado_membresia");
        final SheetRow person = row(2, Map.of());
        assertRejected(List.of("id_origen", "nombres"), List.of(person), "apellidos, estado_membresia");
        assertRejected(List.of("sector", "barrio"), List.of(person), "repetida");
        assertRejected(headers, List.of(), "no tiene personas");
        assertRejected(headers, new ArrayList<>(Collections.nCopies(501, person)), "500");
        final PeopleSheet sheet =
                new PeopleSheet(List.of("ID origen", "Nombres", "Apellidos", "Estado membresía", "Contraseña", "rol"),
                        List.of(person));
        assertThat(sheet.understand(TODAY)).hasSize(1);
        assertThat(sheet.ignoredHeaders()).containsExactly("Contraseña", "rol");
    }

    private static void assertRejected(List<String> headers, List<SheetRow> rows, String reason) {
        assertThatThrownBy(() -> new PeopleSheet(headers, rows).understand(TODAY)).hasMessageContaining(reason);
    }

    @Test
    void nothingDoubtfulIsDecidedAlone() {
        final OfficialRecord same = record("K-1", ANA, null);
        final OfficialRecord older = record("K-2", facts("Beto Prueba", null, null), null);
        final OfficialRecord mine = record("K-3", facts("Clara Prueba", null, null), KEEPER);
        final OfficialRecord baptized = record("K-4", new RecordFacts("Dora Prueba", LocalDate.of(1990, 1, 1),
                Membership.MEMBER, LocalDate.of(2015, 1, 1), null, Baptism.UNVERIFIED, null, null, null, null,
                null, null), null);
        final OfficialRecord noCode = record(null, facts("Eva Ejemplo", null, null), null);
        final RecordFacts tooEarly = new RecordFacts("Dora Prueba", null, Membership.MEMBER, null,
                LocalDate.of(2010, 1, 1), Baptism.UNVERIFIED, null, null, null, null, null, null);
        final ImportReview review = review(List.of(usable(2, "K-1", ANA),
                usable(3, "K-2", facts("Beto Prueba", LocalDate.of(1980, 1, 1), null)),
                usable(4, "K-3", facts("Clara Otra", null, null)), usable(5, "K-4", tooEarly),
                usable(6, "K-5", facts("Eva Ejemplo", null, null)), usable(7, "K-6", facts("Fe Uno", null, null)),
                usable(8, "K-7", facts("FE UNO", null, null)), usable(9, "K-8", facts("Gil Uno", null, null)),
                usable(10, "K-9", facts("Hugo Uno", null, null)), usable(11, "K-9", facts("Iris Uno", null, null)),
                new ImportRow(12, null, "", null, List.of("mal"))), same, older, mine, baptized, noCode);
        assertThat(review.rows()).extracting(ReviewedRow::status).containsExactly(Status.UNCHANGED, Status.CHANGED,
                Status.INVALID, Status.INVALID, Status.POSSIBLE_DUPLICATE, Status.POSSIBLE_DUPLICATE,
                Status.POSSIBLE_DUPLICATE, Status.NEW, Status.INVALID, Status.INVALID, Status.INVALID);
        assertThat(outcomes(review, false)).containsExactly("SKIPPED", "SKIPPED", "REJECTED", "REJECTED", "SKIPPED",
                "SKIPPED", "SKIPPED", "CREATED", "REJECTED", "REJECTED", "REJECTED");
        assertThat(outcomes(review, true)).startsWith("SKIPPED", "UPDATED").contains("CREATED");
        assertThat(review.rows().get(4).matches()).singleElement()
                .satisfies(match -> assertThat(match.recordId()).isEqualTo(noCode.id()));
        assertThat(review.rows().get(5).matches()).singleElement()
                .satisfies(match -> assertThat(match.row()).isEqualTo(8));
        assertThat(review.fingerprint()).isNotEqualTo(new ImportReview(review.rows().subList(0, 3)).fingerprint());
    }

    private static List<String> outcomes(ImportReview review, boolean approved) {
        return review.rows().stream().map(row -> row.outcome(approved).name()).toList();
    }

    private static ImportReview review(List<ImportRow> rows, OfficialRecord... existing) {
        return ImportReview.of(rows, Arrays.asList(existing), KEEPER, TODAY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "C:\\datos\\", "/home/"})
    void aFileWithoutANameGetsOne(String name) {
        assertThat(job(name).fileName()).isEqualTo("archivo.xlsx");
    }

    @Test
    void aLoadingFinishesOnceAndExpires() {
        assertThat(job(null).fileName()).isEqualTo("archivo.xlsx");
        assertThat(job("C:\\x\\personas.xlsx").fileName()).isEqualTo("personas.xlsx");
        assertThat(job("a".repeat(200)).fileName()).hasSize(120);
        assertThat(job("a".repeat(200_000) + "\n/x/personas.xlsx").fileName()).isEqualTo("personas.xlsx");
        final ImportJob open = job("personas.xlsx");
        assertThat(open.requirePending(Instant.EPOCH)).isEqualTo(open);
        assertThatThrownBy(() -> open.requirePending(Instant.EPOCH.plus(ImportJob.REVIEW_TIME)))
                .extracting("code").isEqualTo("IMPORT_FINISHED");
        assertThatThrownBy(() -> open.finish(ImportJob.Status.DISCARDED, null, Instant.EPOCH)
                .requirePending(Instant.EPOCH)).extracting("code").isEqualTo("IMPORT_FINISHED");
    }

    private static ImportJob job(String name) {
        return ImportJob.open(name, "hash", List.of("b".repeat(200)), KEEPER, Instant.EPOCH);
    }

    private static SheetRow row(int number, Map<String, String> more) {
        final Map<String, String> cells = new HashMap<>(Map.of("id_origen", "K-0001", "Nombres", "Ana",
                "Apellidos", "Prueba", "Estado membresía", "Miembro"));
        cells.putAll(more);
        return new SheetRow(number, cells, Set.of());
    }

    private static ImportRow usable(int number, String code, RecordFacts facts) {
        return new ImportRow(number, code, facts.legalName(), facts, List.of());
    }

    private static OfficialRecord record(String code, RecordFacts facts, UUID account) {
        return new OfficialRecord(UUID.randomUUID(), account, code, facts, false, 1);
    }

    private static RecordFacts facts(String name, LocalDate birthDate, String email) {
        return new RecordFacts(name, birthDate, Membership.MEMBER, null, null, Baptism.UNVERIFIED, null, email, null,
                null, null, null);
    }

    private static RecordFacts related(Membership membership, LocalDate attending, LocalDate member) {
        return new RecordFacts("Ana Prueba", null, membership, attending, member, Baptism.UNVERIFIED, null, null,
                null, null, null, null);
    }
}
