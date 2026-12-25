package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** What someone hostile would write in the fields and files that the application accepts. */
class AttackIntegrationTest extends IntegrationTest {
    private static final String ADMIN = "/api/v1/admin";
    private static final String SECRETARY = "0193f000-0000-7000-9000-000000000011";
    private static final String SCRIPT = "<script>alert(1)</script>";

    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE people.import_job, people.import_row, people.import_result, people.record_access").update();
        jdbc.sql("DELETE FROM people.official_record_change WHERE record_id IN "
                + "(SELECT id FROM people.official_record WHERE source_code LIKE 'X-%')").update();
        jdbc.sql("DELETE FROM people.official_record WHERE source_code LIKE 'X-%'").update();
        jdbc.sql("DELETE FROM access.scope WHERE created_by IS NOT NULL").update();
        jdbc.sql("DELETE FROM access.invitation").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "x' OR '1'='1", "x%' OR 1=1 --", "x'; DROP TABLE access.account; --", "x' UNION SELECT NULL, version() --",
        "x\\' OR 1=1 --", "x' AND pg_sleep(5) IS NULL --", "%' OR legal_name LIKE '%", "$$; SELECT 1; $$", "%%", "__"})
    void sqlInASearchIsOnlyText(String attack) {
        final int accounts = count("access.account");
        final long start = System.nanoTime();
        assertThat(mvc.get().uri(ADMIN + "/accounts").param("query", attack).with(bearer(SECRETARY))).hasStatusOk()
                .bodyJson().extractingPath("$").asArray().isEmpty();
        assertThat(mvc.get().uri(ADMIN + "/records").param("name", attack).with(bearer(SECRETARY))).hasStatusOk()
                .bodyJson().extractingPath("$.total").isEqualTo(0);
        assertThat(System.nanoTime() - start).isLessThan(4_000_000_000L);
        assertThat(count("access.account")).isEqualTo(accounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1' OR '1'='1", "0193f000-0000-7000-a000-000000000001'--", "../../etc/passwd"})
    void anIdThatIsNotAnIdIsRefused(String attack) {
        for (final String path : List.of("/records/{id}", "/accounts/{id}/record", "/import-jobs/{id}")) {
            assertThat(mvc.get().uri(ADMIN + path, attack).with(bearer(SECRETARY)).exchange().getResponse()
                    .getStatus()).isBetween(400, 404);
        }
    }

    /** It is kept as written and answered as JSON that no browser runs; the web shows it as text. */
    @Test
    void aScriptInAFieldIsNeverServedAsAPage() {
        final String sql = "Rob'); DROP TABLE access.scope; --";
        for (final String name : List.of(SCRIPT, sql)) {
            assertThat(post("/scopes", "{\"kind\":\"GROUP\",\"name\":\"" + name + "\"}")).hasStatus(HttpStatus.CREATED);
        }
        final MvcTestResult answer = mvc.get().uri(ADMIN + "/scopes").with(bearer(SECRETARY)).exchange();
        assertThat(answer).hasStatusOk().hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .hasHeader("X-Content-Type-Options", "nosniff").hasHeader("X-Frame-Options", "DENY");
        assertThat(answer).bodyJson().extractingPath("$[*].name").asArray().contains(SCRIPT, sql);
        assertThat(mvc.get().uri(ADMIN + "/scopes/" + SCRIPT).with(bearer(SECRETARY)).exchange()).bodyText()
                .doesNotContain("<script>");
    }

    @Test
    void whatComesInTheExcelIsOnlyText() throws Exception {
        final MvcTestResult sent = upload(sheet("X-1", SCRIPT, "'); DELETE FROM access.account; --"));
        assertThat(sent).hasStatus(HttpStatus.CREATED);
        final String job = JsonPath.read(sent.getResponse().getContentAsString(), "$.id");
        assertThat(mvc.get().uri(ADMIN + "/import-jobs/" + job).with(bearer(SECRETARY))).hasStatusOk()
                .bodyJson().extractingPath("$.rows").asArray().hasSize(1);
        assertThat(count("access.account")).isPositive();
    }

    /** A file that tries to read another one of the server, and one that is tiny until it is opened. */
    @Test
    void aTrapInTheExcelIsRefused() throws Exception {
        final byte[] good = sheet("X-2", "Ana", "Prueba");
        final byte[] entity = replace(good, """
                <?xml version="1.0"?><!DOCTYPE x [<!ENTITY f SYSTEM "file:///etc/passwd">]>
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>&f;</t></si></sst>"""
                .getBytes(StandardCharsets.UTF_8));
        final MvcTestResult read = upload(entity);
        assertThat(read).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(read).bodyText().doesNotContain("root:");
        assertThat(upload(replace(good, new byte[30 * 1024 * 1024]))).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(count("people.import_job")).isZero();
    }

    /** A header that is not a token does not get past the protection against forged requests. */
    @Test
    void onlyAWellFormedTokenIsTreatedAsOne() {
        final int sessions = count("access.web_session");
        assertThat(mvc.post().uri(ADMIN + "/scopes").header("Authorization", "Bearer no es un token"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(count("access.web_session")).isEqualTo(sessions);
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post().uri(ADMIN + path).with(bearer(SECRETARY)).contentType(MediaType.APPLICATION_JSON)
                .content(json).exchange();
    }

    private MvcTestResult upload(byte[] file) {
        return mvc.perform(MockMvcRequestBuilders.multipart(ADMIN + "/import-jobs")
                .file(new MockMultipartFile("file", SCRIPT + ".xlsx", null, file)).with(bearer(SECRETARY)));
    }

    private static byte[] sheet(String code, String name, String surname) throws IOException {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            final Sheet sheet = book.createSheet("Personas");
            write(sheet.createRow(0), "id_origen", "nombres", "apellidos", "estado_membresia");
            write(sheet.createRow(1), code, name, surname, "Miembro");
            book.write(out);
            return out.toByteArray();
        }
    }

    private static void write(Row row, String... values) {
        for (int i = 0; i < values.length; i++) {
            row.createCell(i).setCellValue(values[i]);
        }
    }

    /** The same workbook with other shared texts inside. */
    private static byte[] replace(byte[] workbook, byte[] texts) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(workbook));
             ByteArrayOutputStream out = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(out)) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                zip.putNextEntry(new ZipEntry(entry.getName()));
                zip.write("xl/sharedStrings.xml".equals(entry.getName()) ? texts : in.readAllBytes());
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        }
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }
}
