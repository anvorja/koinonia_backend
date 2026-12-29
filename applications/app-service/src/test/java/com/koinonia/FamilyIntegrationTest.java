package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class FamilyIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String LEADER_CODE = "00000005";
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String OWN = "/me/family";
    private static final String QUEUE = "/admin/minors";

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE family.tie, family.home, family.home_member, family.home_stay, "
                + "family.minor, family.minor_event, safety.block, privacy.consent_event, "
                + "people.personal_data").update();
        jdbc.sql("DELETE FROM people.official_record_change WHERE legal_name LIKE 'Sofía%'").update();
        jdbc.sql("DELETE FROM people.official_record WHERE legal_name LIKE 'Sofía%'").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @Test
    void twoAdultsAgreeToBeFamilyAndLearnNothingElse() throws Exception {
        assertThat(get(VISITOR, OWN)).hasStatusOk().bodyText().contains("VERIFICATION");
        ready(MEMBER);
        assertThat(propose(MEMBER, LEADER_CODE)).hasStatus(HttpStatus.NOT_FOUND);
        ready(LEADER);
        assertThat(propose(MEMBER, LEADER_CODE)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(propose(MEMBER, LEADER_CODE)).hasStatus(HttpStatus.CONFLICT);
        final String id = JsonPath.read(text(get(LEADER, OWN)), "$.relatives[0].id");
        assertThat(post(LEADER, OWN + "/relatives/" + id + "/answer", "{\"accepted\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, OWN)).bodyJson().isLenientlyEqualTo("""
                {"needs":null,"relatives":[{"name":"Paola","kind":"STEP_PARENT","status":"CONFIRMED","sent":true}]}""");
        assertThat(get(LEADER, OWN)).bodyText().contains("STEP_CHILD").doesNotContain("300123", "Laureles", "1990");
        assertThat(delete(LEADER, OWN + "/relatives/" + id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(jdbc.sql("SELECT status FROM family.tie").query(String.class).single()).isEqualTo("ENDED");
        assertThat(mvc.get().uri("/api/v1" + OWN)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aHomeOpensFillsAndCloses() throws Exception {
        ready(MEMBER);
        ready(LEADER);
        assertThat(post(MEMBER, OWN + "/home", "{\"name\":\"Casa Ejemplo\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(MEMBER, OWN + "/home/invitations", "{\"code\":\"" + LEADER_CODE + "\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        final String id = JsonPath.read(text(get(LEADER, OWN)), "$.invitations[0].id");
        final String answer = OWN + "/home/invitations/" + id + "/answer";
        assertThat(post(LEADER, answer, "{\"accepted\":true}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(LEADER, answer, "{\"accepted\":true}")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(LEADER, OWN)).bodyJson().extractingPath("$.home.residents[*].active").asArray()
                .containsExactly(true, true);
        assertThat(post(LEADER, OWN + "/home", "{\"name\":\"Otra casa\"}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(delete(MEMBER, OWN + "/home/members/" + id)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(delete(LEADER, OWN + "/home/members/" + id)).hasStatus(HttpStatus.NO_CONTENT);
        withdrawConsent(MEMBER);
        assertThat(count("family.home")).isZero();
    }

    @Test
    void aTieIsCorrectedAndWhatEndedStaysOnlyForThem() throws Exception {
        ready(MEMBER);
        ready(LEADER);
        propose(MEMBER, LEADER_CODE);
        final String id = JsonPath.read(text(get(LEADER, OWN)), "$.relatives[0].id");
        final String one = OWN + "/relatives/" + id;
        post(LEADER, one + "/answer", "{\"accepted\":true}");
        assertThat(post(MEMBER, one + "/correction", "{\"kind\":\"PARENT\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(LEADER, one + "/correction", "{\"kind\":\"OTHER\"}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(LEADER, OWN)).bodyJson().isLenientlyEqualTo("""
                {"relatives":[{"kind":"STEP_CHILD","change":{"kind":"CHILD","sent":false}}],"past":[]}""");
        assertThat(post(LEADER, one + "/correction/answer", "{\"accepted\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(delete(MEMBER, one)).hasStatus(HttpStatus.NO_CONTENT);

        post(MEMBER, OWN + "/home", "{\"name\":\"Casa Ejemplo\"}");
        assertThat(request(HttpMethod.PUT, MEMBER, OWN + "/home", "{\"name\":\"Casa Nueva\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        final String self = JsonPath.read(text(get(MEMBER, OWN)), "$.home.residents[0].id");
        assertThat(delete(MEMBER, OWN + "/home/members/" + self)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, OWN)).bodyJson().isLenientlyEqualTo("""
                {"home":null,"past":[{"name":"Casa Nueva","kind":null},{"name":"Paola","kind":"PARENT"}]}""");
        assertThat(get(LEADER, OWN)).bodyText().doesNotContain("Casa Nueva");
        final String stay = JsonPath.read(text(get(MEMBER, OWN)), "$.past[0].id");
        assertThat(delete(LEADER, OWN + "/history/" + stay)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(delete(MEMBER, OWN + "/history/" + stay)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("family.home_stay")).isZero();
        withdrawConsent(MEMBER);
        assertThat(count("family.tie")).isZero();
    }

    @Test
    void aMinorIsReadOnlyByWhoTheOfficeConfirmed() throws Exception {
        ready(MEMBER);
        ready(LEADER);
        assertThat(declare(MEMBER, currentPolicy() + 1)).hasStatus(HttpStatus.CONFLICT);
        assertThat(declare(MEMBER, currentPolicy())).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, OWN)).bodyText().doesNotContain("Sofía");
        final String id = JsonPath.read(text(get(SECRETARY, QUEUE)), "$[0].id");
        final String one = QUEUE + "/" + id;
        assertThat(get(SECRETARY, one)).hasStatusOk().bodyText().contains("Sofía", "\"similar\":[]");
        final String confirmation = "{\"note\":\"Vi el registro civil\",\"version\":1}";
        assertThat(post(SECRETARY, one + "/confirmation", confirmation)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(SECRETARY, one + "/confirmation", confirmation)).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(MEMBER, OWN)).bodyJson().isLenientlyEqualTo("""
                {"minors":[{"legalName":"Sofía Prueba Ejemplo","birthDate":"2015-03-10","status":"CONFIRMED"}]}""");
        assertThat(jdbc.sql("SELECT legal_name FROM family.minor").query(String.class).optional()).isEmpty();
        assertThat(post(MEMBER, OWN + "/home", "{\"name\":\"Casa Ejemplo\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(MEMBER, OWN + "/home/minors", "{\"minorId\":\"" + id + "\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, OWN)).bodyJson().extractingPath("$.home.residents[*].name").asArray()
                .contains("Sofía");

        // A second adult asks for the same minor: the office finds the record and does not create another.
        assertThat(declare(LEADER, currentPolicy())).hasStatus(HttpStatus.NO_CONTENT);
        final String second = QUEUE + "/" + JsonPath.read(text(get(SECRETARY, QUEUE)), "$[0].id");
        final String record = JsonPath.read(text(get(SECRETARY, second)), "$.similar[0].id");
        assertThat(post(SECRETARY, second + "/confirmation", confirmation)).hasStatus(HttpStatus.CONFLICT);
        assertThat(post(SECRETARY, second + "/confirmation", "{\"recordId\":\"" + record
                + "\",\"note\":\"Vi el registro civil\",\"version\":1}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(SECRETARY, second + "/end", "{\"reason\":\"Cambió la custodia\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, OWN)).bodyText().doesNotContain("Sofía");

        // From the day of the birthday nobody else reads it.
        jdbc.sql("UPDATE people.official_record SET birth_date = '2000-01-01' WHERE id = :id::uuid")
                .param("id", record).update();
        assertThat(get(MEMBER, OWN)).bodyText().doesNotContain("Sofía");
        withdrawConsent(MEMBER);
        assertThat(count("family.minor")).isZero();
        assertThat(count("family.minor_event")).isEqualTo(6);
    }

    @Test
    void theOfficeExplainsWhyItDoesNotConfirm() throws Exception {
        ready(MEMBER);
        declare(MEMBER, currentPolicy());
        final String id = JsonPath.read(text(get(SECRETARY, QUEUE)), "$[0].id");
        assertThat(post(SECRETARY, QUEUE + "/" + id + "/rejection",
                "{\"reason\":\"Falta el registro civil\",\"version\":1}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, OWN)).bodyText().contains("Falta el registro civil", "REJECTED");
        assertThat(delete(MEMBER, OWN + "/minors/" + id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, OWN)).bodyText().doesNotContain("Sofía");
    }

    private void ready(String subject) {
        consent(subject, true);
        assertThat(request(HttpMethod.PUT, subject, "/me/data", "{\"phone\":\"3001234567\",\"neighborhood\":"
                + "\"Laureles\",\"birthDate\":\"1990-05-14\"}")).hasStatusOk();
    }

    private void withdrawConsent(String subject) {
        consent(subject, false);
    }

    private void consent(String subject, boolean granted) {
        assertThat(request(HttpMethod.PUT, subject, "/me/privacy/PERSONAL_DATA",
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private MvcTestResult propose(String subject, String code) {
        return post(subject, OWN + "/relatives", "{\"code\":\"" + code + "\",\"kind\":\"STEP_PARENT\"}");
    }

    private MvcTestResult declare(String subject, int policy) {
        return post(subject, OWN + "/minors", "{\"kind\":\"PARENT\",\"legalName\":\"Sofía Prueba Ejemplo\","
                + "\"birthDate\":\"2015-03-10\",\"authorized\":true,\"policyVersion\":" + policy + "}");
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private static String text(MvcTestResult result) throws UnsupportedEncodingException {
        return result.getResponse().getContentAsString();
    }

    private MvcTestResult get(String subject, String path) {
        return request(HttpMethod.GET, subject, path, "");
    }

    private MvcTestResult post(String subject, String path, String body) {
        return request(HttpMethod.POST, subject, path, body);
    }

    private MvcTestResult delete(String subject, String path) {
        return request(HttpMethod.DELETE, subject, path, "");
    }

    private MvcTestResult request(HttpMethod method, String subject, String path, String body) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
