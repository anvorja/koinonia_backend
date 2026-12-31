package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class PersonalDataIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String MEMBER_ACCOUNT = ID.formatted("a000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String LEADER_ACCOUNT = ID.formatted("a000", "05");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String SECRETARY_ACCOUNT = ID.formatted("a000", "11");
    private static final String ADMIN = ID.formatted("9000", "12");
    private static final String DATA = """
            {"phone":"300 123 4567","neighborhood":"La Floresta","about":"Me gusta cantar","birthDate":"1990-05-14"}
            """;

    @BeforeEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE privacy.consent_event, people.personal_data, people.data_request, people.record_access, "
                + "notices.notice")
                .update();
        jdbc.sql("DELETE FROM privacy.policy WHERE title = 'Nueva'").update();
        jdbc.sql("DELETE FROM people.official_record_change WHERE version > 1").update();
        jdbc.sql("UPDATE people.official_record SET version = 1, reviewed_at = NULL, neighborhood = NULL, "
                + "occupation = NULL").update();
    }

    @Test
    void anyoneReadsThePolicyButNobodyElseReadsTheChoicesOfAPerson() {
        assertThat(mvc.get().uri("/api/v1/privacy/policy")).hasStatusOk().bodyJson().extractingPath("$.body")
                .asString()
                .contains("Quién cuida tus datos\nLa responsable de tus datos es la Primera Iglesia Bautista",
                        "\n\nDónde se guardan\n", "\n\nTalentos y contacto\n", "\n\nDenuncias y bloqueos\n",
                        "\n\nCuando la oficina descarga datos\n", "\n\nCuánto tiempo los guardamos\n",
                        "Superintendencia de Industria y Comercio", "\n\nDesde cuándo rige\n")
                .doesNotContain("La iglesia es responsable de los datos que guarda aquí");
        assertThat(mvc.get().uri("/api/v1/me/privacy")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get(MEMBER, "/me/privacy")).hasStatusOk().bodyJson().extractingPath("$.choices[*].status")
                .asArray().containsOnly("NOT_GIVEN");
    }

    @Test
    void whatOthersSeeFollowsEachDecisionAtOnce() throws Exception {
        assertThat(put(MEMBER, "/me/data", DATA)).hasStatus(HttpStatus.CONFLICT);
        accept(MEMBER, "PERSONAL_DATA");
        assertThat(put(MEMBER, "/me/data", DATA)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"visibility":"HIDDEN","personal":{"phone":"+573001234567"}}""");
        final String profile = "/community/people/" + MEMBER_ACCOUNT;
        assertThat(get(LEADER, profile)).hasStatus(HttpStatus.NOT_FOUND);
        accept(MEMBER, "COMMUNITY_PROFILE");
        accept(MEMBER, "COMMUNITY_MEMBERSHIP");
        final String seen = get(LEADER, profile).getResponse().getContentAsString();
        assertThat(seen).contains("Me gusta cantar", "2019")
                .doesNotContain("Floresta", "300123", "1990", "Prueba Ejemplo", "2019-08", "2018");
        assertThat(get(VISITOR, profile)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(decide(MEMBER, "COMMUNITY_PROFILE", false)).hasStatusOk();
        assertThat(get(LEADER, profile)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void withdrawingErasesTheDataAndKeepsTheEvidence() {
        accept(MEMBER, "PERSONAL_DATA");
        assertThat(put(MEMBER, "/me/data", DATA)).hasStatusOk();
        assertThat(decide(MEMBER, "PERSONAL_DATA", false)).hasStatusOk().bodyJson()
                .extractingPath("$.history[*].granted").asArray().containsExactly(false, true);
        assertThat(get(MEMBER, "/me/data")).bodyJson().isLenientlyEqualTo("{\"personal\":null}");
        assertThat(count("people.personal_data")).isZero();
        assertThatThrownBy(() -> jdbc.sql("UPDATE privacy.consent_event SET granted = true").update())
                .hasMessageContaining("evidence");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM privacy.consent_event").update())
                .hasMessageContaining("evidence");
    }

    @Test
    void aNewVersionAsksAgainOnlyForWhatItChanged() {
        accept(MEMBER, "PERSONAL_DATA");
        accept(MEMBER, "CHURCH_CONTACT");
        final int read = currentPolicy();
        jdbc.sql("INSERT INTO privacy.policy (version, title, body, renews, published_at) "
                + "SELECT max(version) + 1, 'Nueva', 'Texto', '{CHURCH_CONTACT}', now() FROM privacy.policy").update();
        assertThat(get(MEMBER, "/me/privacy")).bodyJson().extractingPath("$.choices[*].status").asArray()
                .startsWith("GIVEN", "RENEWAL_NEEDED");
        assertThat(decide(MEMBER, "CHURCH_CONTACT", true, read)).hasStatus(HttpStatus.CONFLICT);
        // This text does not explain the assistant, so nobody can accept it.
        assertThat(get(MEMBER, "/me/privacy")).bodyJson().extractingPath("$.choices[*].purpose").asArray()
                .contains("PERSONAL_DATA").doesNotContain("ASSISTANT");
        assertThat(decide(MEMBER, "ASSISTANT", true, currentPolicy())).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void aPersonDoesNotChangeTheirOfficialData() {
        accept(MEMBER, "PERSONAL_DATA");
        assertThat(put(MEMBER, "/me/data", "{\"baptizedOn\":\"2000-01-01\",\"membership\":\"INACTIVE\"}"))
                .hasStatusOk().bodyJson().isLenientlyEqualTo("""
                        {"official":{"membership":"MEMBER","baptizedOn":"2018-11-25"}}""");
        for (final String who : new String[] {MEMBER, LEADER, ADMIN, PASSWORD_ONLY + SECRETARY}) {
            assertThat(get(who, file(MEMBER_ACCOUNT))).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(put(who, file(MEMBER_ACCOUNT), record(1))).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(get(who, "/admin/data-requests")).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(put(SECRETARY, file(SECRETARY_ACCOUNT), record(0))).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void aPersonReviewsTheirRecordAndChangesOnlyWhatTheyKnowBetter() {
        assertThat(get(MEMBER, "/me/data")).bodyJson().isLenientlyEqualTo("""
                {"official":{"reviewed":false,"figures":{"ageGroup":"ADULT"}}}""");
        final String body = """
                {"neighborhood":"Laureles","occupation":"Docente","legalName":"Otra","version":1}""";
        assertThat(put(MEMBER, "/me/record", body)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"official":{"reviewed":true,"occupation":"Docente","legalName":"Marcela Prueba Ejemplo",
                 "version":2}}""");
        assertThat(put(MEMBER, "/me/record", body)).hasStatus(HttpStatus.CONFLICT);
        assertThat(put(LEADER, "/me/record", body)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(SECRETARY, file(MEMBER_ACCOUNT))).bodyJson().extractingPath("$.history[0].note")
                .isEqualTo("Lo actualizó la persona");
    }

    @Test
    void aCorrectionIsAskedAnsweredAndLeavesATrace() throws Exception {
        final MvcTestResult asked = send(HttpMethod.POST, MEMBER, "/me/data-requests",
                "{\"kind\":\"CORRECTION\",\"message\":\"Mi fecha de bautismo\"}");
        assertThat(asked).hasStatus(HttpStatus.CREATED);
        final String id = JsonPath.read(asked.getResponse().getContentAsString(), "$.id");
        assertThat(get(SECRETARY, "/admin/data-requests")).bodyJson().extractingPath("$[0].displayName")
                .isEqualTo("Marcela");
        assertThat(get(SECRETARY, file(MEMBER_ACCOUNT))).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("{\"contact\":null,\"official\":{\"version\":1}}");
        assertThat(count("people.record_access")).isOne();
        assertThat(put(SECRETARY, file(MEMBER_ACCOUNT), record(1))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(put(SECRETARY, file(MEMBER_ACCOUNT), record(1))).hasStatus(HttpStatus.CONFLICT);
        final String answer = "/admin/data-requests/" + id + "/answer";
        final String accepted = "{\"accepted\":true,\"answer\":\"Corregida con el acta\"}";
        assertThat(send(HttpMethod.POST, SECRETARY, answer, accepted)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.POST, SECRETARY, answer, accepted)).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(MEMBER, "/me/notices")).bodyJson().isLenientlyEqualTo("""
                {"unread":2,"notices":[{"kind":"DATA_ANSWERED"},{"kind":"DATA_CHANGED"}]}""");
        assertThat(get(MEMBER, "/me/data")).bodyJson().isLenientlyEqualTo("""
                {"official":{"baptizedOn":"2018-12-02"},
                 "requests":[{"status":"ACCEPTED","answer":"Corregida con el acta"}]}""");
        assertThat(get(SECRETARY, file(MEMBER_ACCOUNT))).bodyJson().extractingPath("$.history").asArray()
                .hasSize(2);
        assertThat(put(SECRETARY, file(LEADER_ACCOUNT), record(1))).hasStatus(HttpStatus.CONFLICT);
        assertThat(put(MEMBER, "/me/data", "{\"birthDate\":\"ayer\"}")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void savingWhileWithdrawingNeverLeavesDataBehind() throws Exception {
        for (int round = 0; round < 10; round++) {
            accept(MEMBER, "PERSONAL_DATA");
            final Callable<Integer> save = () -> put(MEMBER, "/me/data", DATA).getResponse().getStatus();
            final Callable<Integer> withdraw =
                    () -> decide(MEMBER, "PERSONAL_DATA", false).getResponse().getStatus();
            try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
                threads.invokeAll(List.of(save, withdraw)).forEach(answer ->
                        assertThat(answer.resultNow()).isIn(200, 409));
            }
            assertThat(count("people.personal_data")).isZero();
        }
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private void accept(String who, String purpose) {
        assertThat(decide(who, purpose, true)).hasStatusOk();
    }

    private MvcTestResult decide(String who, String purpose, boolean granted) {
        return decide(who, purpose, granted, currentPolicy());
    }

    private MvcTestResult decide(String who, String purpose, boolean granted, int version) {
        return put(who, "/me/privacy/" + purpose,
                "{\"granted\":" + granted + ",\"policyVersion\":" + version + "}");
    }

    private static String file(String account) {
        return "/admin/accounts/" + account + "/record";
    }

    private static String record(int version) {
        return """
                {"legalName":"Marcela Prueba Ejemplo","birthDate":"1990-05-14","membership":"MEMBER",
                 "attendingSince":"2017-02-05","memberSince":"2019-08-18","baptizedOn":"2018-12-02",
                 "version":%d,"note":"Acta de bautismo"}""".formatted(version);
    }

    private MvcTestResult get(String who, String path) {
        return mvc.get().uri("/api/v1" + path).with(bearer(who)).exchange();
    }

    private MvcTestResult put(String who, String path, String json) {
        return send(HttpMethod.PUT, who, path, json);
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String json) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
