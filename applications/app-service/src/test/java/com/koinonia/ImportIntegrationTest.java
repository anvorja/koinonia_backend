package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.access.usecase.CleanAccessUseCase;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class ImportIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-9000-0000000000%s";
    private static final String MEMBER = ID.formatted("01");
    private static final String SECRETARY = ID.formatted("11");
    private static final String ADMIN = ID.formatted("12");
    private static final String JOBS = "/admin/import-jobs";
    private static final String[] HEADERS = {"id_origen", "nombres", "apellidos", "fecha_nacimiento", "correo",
        "estado_membresia", "inicio_membresia", "sector", "contraseña"};
    private static final String[] ROSA =
        {"K-1", "Rosa", "Muñoz Ejemplo", "1991-02-03", "rosa@ejemplo.test", "Miembro", "2020-03-01", "Belén", "x"};
    private static final String[] LUIS =
        {"K-2", "Luis", "Prueba Ejemplo", "2013-02-03", "luis@ejemplo.test", "Asistente", "", "", ""};
    private static final String[] WRONG = {"K-3", "Sin", "Estado", "", "", "Amigo", "", "", ""};

    @Autowired
    private CleanAccessUseCase cleanAccess;

    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE people.import_job, people.import_row, people.import_result, people.record_access, "
                + "people.record_export, people.record_export_person").update();
        jdbc.sql("DELETE FROM people.official_record_change WHERE record_id IN "
                + "(SELECT id FROM people.official_record WHERE source_code IS NOT NULL)").update();
        jdbc.sql("DELETE FROM people.official_record WHERE source_code IS NOT NULL").update();
    }

    @Test
    void aFileIsReviewedConfirmedAndForgotten() throws Exception {
        final String job = upload(ROSA, LUIS, WRONG);
        assertThat(count("people.official_record WHERE source_code IS NOT NULL")).isZero();
        final String review = text(send(HttpMethod.GET, SECRETARY, JOBS + "/" + job, ""));
        assertThat(JsonPath.<List<String>>read(review, "$.rows[*].status")).containsExactly("NEW", "NEW", "INVALID");
        assertThat(JsonPath.<List<String>>read(review, "$.job.ignoredColumns")).containsExactly("contraseña");
        assertThat(confirm(job, review, "")).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("{\"totals\":{\"created\":2,\"updated\":0,\"skipped\":0,\"rejected\":1}}");
        assertThat(confirm(job, review, "")).hasStatus(HttpStatus.CONFLICT);
        assertThat(count("people.import_row")).isZero();
        assertThat(send(HttpMethod.GET, SECRETARY, JOBS + "/" + job, "")).bodyJson()
                .extractingPath("$.results[*].outcome").asArray().containsExactly("CREATED", "CREATED", "REJECTED");

        final String again = upload(ROSA, LUIS);
        assertThat(confirm(again, text(send(HttpMethod.GET, SECRETARY, JOBS + "/" + again, "")), "")).bodyJson()
                .extractingPath("$.totals.skipped").isEqualTo(2);
        assertThat(send(HttpMethod.GET, SECRETARY, "/admin/records?name=munoz", "")).bodyJson().isLenientlyEqualTo("""
                {"total":1,"items":[{"legalName":"Rosa Muñoz Ejemplo","sourceCode":"K-1","hasAccount":false,
                "roles":[]}]}""");
    }

    @Test
    void theFiguresHideTheSmallGroups() throws Exception {
        final String[][] people = new String[12][];
        for (int row = 0; row < people.length; row++) {
            people[row] = new String[] {"K-" + row, "Persona", "Inventada " + (char) ('A' + row), "",
                "k" + row + "@ejemplo.test", row < 10 ? "Miembro" : "Asistente", "", "", ""};
        }
        final long before = count("people.official_record");
        final String job = upload(people);
        confirm(job, text(send(HttpMethod.GET, SECRETARY, JOBS + "/" + job, "")), "");
        final String figures = text(send(HttpMethod.GET, SECRETARY, "/admin/indicators", ""));
        assertThat(JsonPath.<Integer>read(figures, "$.people").longValue()).isEqualTo(before + 12);
        assertThat(JsonPath.<Integer>read(figures, "$.minimum")).isEqualTo(5);
        assertThat(JsonPath.<Integer>read(figures, "$.lastImport.totals.created")).isEqualTo(12);
        for (final String kind : List.of("NEWCOMER", "RECOGNIZED", "MEMBER", "INACTIVE")) {
            final long exact = count("people.official_record WHERE membership = '" + kind + "'");
            final Integer shown = JsonPath.read(figures, "$.membership." + kind);
            if (exact > 0 && exact < 5) {
                assertThat(shown).isNull();
            } else if (shown != null) {
                assertThat(shown.longValue()).isEqualTo(exact);
            }
        }
        assertThat(JsonPath.<Integer>read(figures, "$.missing.BIRTH_DATE").longValue())
                .isEqualTo(count("people.official_record WHERE birth_date IS NULL"));
        assertThat(JsonPath.<Integer>read(figures, "$.roles.with") + JsonPath.<Integer>read(figures, "$.roles.without"))
                .isEqualTo((int) count("access.account"));
        assertThat(JsonPath.<Integer>read(figures, "$.roles.byRole.SECRETARY").longValue())
                .isEqualTo(count("access.role_assignment WHERE role = 'SECRETARY' AND ended_at IS NULL"));
        assertThat(figures).doesNotContain("Inventada");
        assertThat(send(HttpMethod.GET, MEMBER, "/admin/indicators", "")).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void aListLeavesOnlyWithAReasonAndLeavesEvidence() throws Exception {
        final String job = upload(ROSA, LUIS);
        confirm(job, text(send(HttpMethod.GET, SECRETARY, JOBS + "/" + job, "")), "");
        final String asked = """
                {"reason":"%s","memberships":["MEMBER","RECOGNIZED","NEWCOMER"],"fields":["EMAIL","NEIGHBORHOOD"]}""";
        assertThat(send(HttpMethod.POST, MEMBER, "/admin/record-exports", asked.formatted("Invitar al retiro")))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.POST, SECRETARY, "/admin/record-exports", asked.formatted("x")))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(count("people.record_export")).isZero();

        final MvcTestResult done =
                send(HttpMethod.POST, SECRETARY, "/admin/record-exports", asked.formatted("Invitar al retiro"));
        assertThat(done).hasStatusOk().headers().hasValue(HttpHeaders.CACHE_CONTROL, "no-store")
                .hasValue(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"personas.xlsx\"");
        final List<String> names = new ArrayList<>();
        try (XSSFWorkbook book =
                     new XSSFWorkbook(new ByteArrayInputStream(done.getResponse().getContentAsByteArray()))) {
            book.getSheetAt(0).forEach(row -> names.add(row.getCell(0).getStringCellValue()));
        }
        assertThat(names).contains("Nombre", "Rosa Muñoz Ejemplo").doesNotContain("Luis Prueba Ejemplo");
        assertThat(count("people.record_export_person")).isEqualTo(names.size() - 1);
        assertThat(send(HttpMethod.GET, SECRETARY, "/admin/record-exports", "")).bodyJson().isLenientlyEqualTo("""
                [{"reason":"Invitar al retiro","fields":["EMAIL","NEIGHBORHOOD"],"people":%d}]"""
                .formatted(names.size() - 1));
    }

    @Test
    void aChangeInTheFileNeedsApproval() throws Exception {
        final String first = upload(ROSA, LUIS);
        confirm(first, text(send(HttpMethod.GET, SECRETARY, JOBS + "/" + first, "")), "");
        final String[] moved = ROSA.clone();
        moved[7] = "Laureles";
        moved[6] = "";
        final String next = upload(moved,
                new String[] {"K-9", "Luis", "Prueba", "2013-02-03", "", "Asistente", "", "", ""});
        final String review = text(send(HttpMethod.GET, SECRETARY, JOBS + "/" + next, ""));
        assertThat(JsonPath.<List<String>>read(review, "$.rows[*].status"))
                .containsExactly("CHANGED", "POSSIBLE_DUPLICATE");
        assertThat(JsonPath.<List<String>>read(review, "$.rows[0].differences[*].field"))
                .containsExactly("NEIGHBORHOOD");
        assertThat(confirm(next, review.replace("\"review\":\"", "\"review\":\"0"), "")).hasStatus(HttpStatus.CONFLICT);
        assertThat(confirm(next, review, "2")).bodyJson().extractingPath("$.totals.updated").isEqualTo(1);
        assertThat(count("people.official_record WHERE source_code = 'K-1' AND neighborhood = 'Laureles' "
                + "AND member_since = '2020-03-01'")).isOne();
    }

    @Test
    void anAbandonedFileIsErasedTheNextDay() throws Exception {
        upload(ROSA);
        jdbc.sql("UPDATE people.import_job SET created_at = now() - interval '25 hours'").update();
        final String next = upload(LUIS);
        assertThat(count("people.import_row")).isOne();
        assertThat(send(HttpMethod.DELETE, SECRETARY, JOBS + "/" + next, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("people.import_row")).isZero();
        assertThat(send(HttpMethod.GET, SECRETARY, JOBS, "")).bodyJson().extractingPath("$[*].status").asArray()
                .containsOnly("DISCARDED");
    }

    @Test
    void onlyTheOfficeWithASecondFactorEnters() throws Exception {
        for (final String who : new String[] {MEMBER, ADMIN, PASSWORD_ONLY + SECRETARY}) {
            assertThat(file(who, book(ROSA))).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(send(HttpMethod.GET, who, JOBS, "")).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(send(HttpMethod.GET, who, "/admin/records", "")).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(send(HttpMethod.POST, who, "/admin/record-accesses",
                    "{\"recordIds\":[\"" + UUID.randomUUID() + "\"]}")).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(file(SECRETARY, new byte[] {1, 2})).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(mvc.perform(MockMvcRequestBuilders.multipart("/api/v1" + JOBS).with(bearer(SECRETARY))))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send(HttpMethod.POST, SECRETARY, "/admin/record-accesses", "{\"recordIds\":[]}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void anAdultGetsAnAccountJoinedToTheirRecordAndAMinorDoesNot() throws Exception {
        final String job = upload(ROSA, LUIS);
        confirm(job, text(send(HttpMethod.GET, SECRETARY, JOBS + "/" + job, "")), "");
        final List<String> ids = jdbc.sql("SELECT id::text FROM people.official_record WHERE source_code LIKE 'K-%' "
                + "ORDER BY source_code").query(String.class).list();
        final String subject = UUID.randomUUID().toString();
        when(credentials.create(eq("rosa@ejemplo.test"), eq("Rosa Muñoz Ejemplo"), any()))
                .thenReturn(Optional.of(subject));
        final String body = "{\"recordIds\":[\"" + String.join("\",\"", ids) + "\"]}";
        final MvcTestResult given = send(HttpMethod.POST, SECRETARY, "/admin/record-accesses", body);
        assertThat(given).hasStatusOk().hasHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        final String password = JsonPath.read(text(given), "$[0].temporaryPassword");
        verify(credentials).create("rosa@ejemplo.test", "Rosa Muñoz Ejemplo", password);
        verify(credentials, never()).create(eq("luis@ejemplo.test"), any(), any());
        assertThat(JsonPath.<String>read(text(given), "$[1].problem")).contains("mayor de edad");

        assertThat(send(HttpMethod.GET, subject, "/me", "")).bodyJson().extractingPath("$.displayName")
                .isEqualTo("Rosa Muñoz Ejemplo");
        assertThat(send(HttpMethod.GET, subject, "/me/data", "")).bodyJson().isLenientlyEqualTo("""
                {"official":{"neighborhood":"Belén","reviewed":false,"baptism":"UNVERIFIED"}}""");
        assertThat(send(HttpMethod.GET, SECRETARY, "/admin/records/" + ids.getFirst(), "")).bodyJson()
                .extractingPath("$.displayName").isEqualTo("Rosa Muñoz Ejemplo");
        assertThat(JsonPath.<String>read(text(given), "$[0].expiresAt")).isNotBlank();
        assertThat(cleanAccess.endTemporaryPasswords()).isZero();
        jdbc.sql("UPDATE access.temporary_access SET expires_at = now() - interval '1 minute'").update();
        assertThat(cleanAccess.endTemporaryPasswords()).isOne();
        verify(credentials).expire(subject);
        assertThat(count("access.temporary_access")).isZero();

        final String access = "/admin/records/" + ids.getFirst() + "/access";
        when(credentials.isUnused(subject)).thenReturn(true);
        assertThat(send(HttpMethod.GET, SECRETARY, access, "")).bodyJson().extractingPath("$.ownPassword")
                .isEqualTo(false);
        when(credentials.isUnused(subject)).thenReturn(false);
        assertThat(send(HttpMethod.GET, SECRETARY, access, "")).bodyJson().extractingPath("$.ownPassword")
                .isEqualTo(true);
        when(credentials.renew(eq(subject), any())).thenReturn(false);
        assertThat(send(HttpMethod.POST, SECRETARY, "/admin/record-accesses", body)).bodyJson()
                .extractingPath("$[0].problem").asString().contains("ya eligió");
        assertThat(count("access.temporary_access")).isZero();
    }

    @Test
    void theOfficeRegistersSomeoneFromTheApplication() throws Exception {
        final String person = """
                {"legalName":"Nora Prueba","birthDate":"1970-01-01","membership":"RECOGNIZED","version":0,
                 "note":"Formulario en papel","anyway":%s}""";
        final MvcTestResult created = send(HttpMethod.POST, SECRETARY, "/admin/records", person.formatted("false"));
        assertThat(created).hasStatus(HttpStatus.CREATED);
        final String path = "/admin/records/" + JsonPath.read(text(created), "$.id");
        assertThat(send(HttpMethod.POST, SECRETARY, "/admin/records", person.formatted("false"))).bodyJson()
                .extractingPath("$.code").isEqualTo("POSSIBLE_DUPLICATE");
        assertThat(send(HttpMethod.GET, SECRETARY, path, "")).bodyJson().isLenientlyEqualTo("""
                {"displayName":null,"official":{"figures":{"age":56,"ageGroup":"ADULT"},"version":1}}""");
        assertThat(send(HttpMethod.PUT, SECRETARY, path,
                person.formatted("false").replace("\"version\":0", "\"version\":1")))
                .hasStatus(HttpStatus.NO_CONTENT);
        jdbc.sql("DELETE FROM people.official_record_change WHERE legal_name = 'Nora Prueba'").update();
        jdbc.sql("DELETE FROM people.official_record WHERE legal_name = 'Nora Prueba'").update();
    }

    private String upload(String[]... rows) throws Exception {
        final MvcTestResult result = file(SECRETARY, book(rows));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(text(result), "$.id");
    }

    private MvcTestResult file(String who, byte[] content) {
        return mvc.perform(MockMvcRequestBuilders.multipart("/api/v1" + JOBS)
                .file(new MockMultipartFile("file", "personas.xlsx", null, content)).with(bearer(who)));
    }

    private MvcTestResult confirm(String job, String review, String approved) {
        return send(HttpMethod.POST, SECRETARY, JOBS + "/" + job + "/confirm", "{\"review\":\""
                + JsonPath.read(review, "$.review") + "\",\"approvedRows\":[" + approved + "]}");
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String json) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String text(MvcTestResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private static byte[] book(String[]... rows) throws IOException {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            final Sheet sheet = book.createSheet("Personas");
            write(sheet.createRow(0), HEADERS);
            for (final String[] row : rows) {
                write(sheet.createRow(sheet.getLastRowNum() + 1), row);
            }
            book.write(bytes);
            return bytes.toByteArray();
        }
    }

    private static void write(Row row, String... values) {
        for (int column = 0; column < values.length; column++) {
            row.createCell(column).setCellValue(values[column]);
        }
    }
}
