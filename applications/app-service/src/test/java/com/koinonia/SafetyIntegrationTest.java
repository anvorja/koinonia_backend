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

/** AT-15: reporting and blocking someone. */
class SafetyIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String MEMBER_ACCOUNT = ID.formatted("a000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String LEADER_ACCOUNT = ID.formatted("a000", "05");
    private static final String CARER = ID.formatted("9000", "09");
    private static final String CARER_ACCOUNT = ID.formatted("a000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String ADMIN = ID.formatted("9000", "13");
    private static final String REPORTS = "/safety/reports";
    private static final String QUEUE = "/admin/reports";

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE safety.report, safety.report_event, safety.report_access, safety.block, "
                + "safety.hidden_profile, privacy.consent_event, people.personal_data").update();
        jdbc.sql("DELETE FROM access.attempt").update();
        jdbc.sql("DELETE FROM access.role_assignment WHERE granted_by IS NOT NULL").update();
    }

    @Test
    void aReportReachesTheTeamAndItsAnswerReachesWhoSentIt() throws Exception {
        final String id = report(VISITOR, "HARASSMENT", LEADER_ACCOUNT, "NOBODY");
        assertThat(get(LEADER, REPORTS)).hasStatusOk().bodyText().isEqualTo("[]");
        assertThat(get(SECRETARY, QUEUE)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(CARER, QUEUE)).hasStatusOk().bodyText().contains(id, "Paola").doesNotContain("mensajes");

        final String one = QUEUE + "/" + id;
        assertThat(get(CARER, one)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"status":"RECEIVED","reporter":{"displayName":"Daniela"},"account":{"displayName":"Paola"},
                 "mine":false,"suspended":false,"profileHidden":false,"steps":[]}""");
        assertThat(post(CARER, one + "/notes", "{\"text\":\"Hablé con ella\"}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(post(CARER, one + "/assignment", "{\"version\":1}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(PASTOR, one + "/assignment", "{\"version\":1}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(post(CARER, one + "/notes", "{\"text\":\"Hablé con ella\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(VISITOR, REPORTS)).bodyText().contains("IN_REVIEW").doesNotContain("Hablé", "Gloria");
        assertThat(post(CARER, one + "/closure", "{\"outcome\":\"MEASURES\",\"answer\":\"Ya lo atendimos.\","
                + "\"version\":2}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(VISITOR, REPORTS)).bodyText().contains("CLOSED", "Ya lo atendimos.")
                .doesNotContain("MEASURES", "Gloria");
        assertThat(get(CARER, QUEUE)).bodyText().isEqualTo("[]");
        assertThat(get(CARER, QUEUE + "?closed=true")).bodyText().contains(id);

        assertThat(post(PASTOR, one + "/reopening", "{\"reason\":\"Llegó algo nuevo\",\"version\":3}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(PASTOR, one)).bodyJson().extractingPath("$.steps[*].kind").asArray()
                .containsExactly("TAKEN", "NOTE", "CLOSED", "REOPENED");
        assertThat(jdbc.sql("SELECT count(*) FROM safety.report_access").query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void nobodyReadsAReportAboutThemOrKeptFromThem() throws Exception {
        final String about = QUEUE + "/" + report(MEMBER, "HARASSMENT", CARER_ACCOUNT, "NOBODY");
        assertThat(get(CARER, QUEUE)).bodyText().isEqualTo("[]");
        assertThat(get(CARER, about)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post(CARER, about + "/assignment", "{\"version\":1}")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(PASTOR, about)).hasStatusOk();

        final String kept = QUEUE + "/" + report(MEMBER, "OTHER", null, "PASTORS");
        assertThat(get(PASTOR, kept)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(CARER, kept)).hasStatusOk();
        assertThat(get(ADMIN, kept)).hasStatusOk();

        final String own = QUEUE + "/" + report(PASTOR, "OTHER", null, "NOBODY");
        assertThat(get(PASTOR, own)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void theUrgentOnesGoFirst() throws Exception {
        report(MEMBER, "FRAUD", null, "NOBODY");
        report(MEMBER, "MINOR_AT_RISK", null, "NOBODY");
        assertThat(get(CARER, QUEUE)).bodyJson().extractingPath("$[*].category").asArray()
                .containsExactly("MINOR_AT_RISK", "FRAUD");
    }

    @Test
    void theTeamFindsTheAccountAndTakesItsProfileOutOfTheCommunity() throws Exception {
        showLeader();
        final String one = QUEUE + "/" + report(MEMBER, "CONTENT", null, "NOBODY");
        assertThat(post(CARER, one + "/assignment", "{\"version\":1}")).hasStatus(HttpStatus.NO_CONTENT);
        final String hide = "{\"text\":\"Texto ofensivo\"}";
        assertThat(put(CARER, one + "/hidden-profile", hide)).hasStatus(HttpStatus.CONFLICT);
        assertThat(put(CARER, one + "/account", "{\"code\":\"FFFFFFFF\",\"version\":2}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(put(CARER, one + "/account", "{\"code\":\"Paola\",\"version\":2}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(put(CARER, one + "/account", "{\"code\":\"00000005\",\"version\":2}"))
                .hasStatus(HttpStatus.NO_CONTENT);

        final String profile = "/community/people/" + LEADER_ACCOUNT;
        assertThat(get(MEMBER, profile)).hasStatusOk();
        assertThat(put(CARER, one + "/hidden-profile", hide)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(put(CARER, one + "/hidden-profile", hide)).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(MEMBER, profile)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(LEADER, "/me/data")).bodyText().contains("WITHHELD").doesNotContain("Texto ofensivo");
        assertThat(request(HttpMethod.DELETE, CARER, one + "/hidden-profile", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, profile)).hasStatusOk();
        assertThat(put(CARER, one + "/account", "{\"code\":\"\",\"version\":3}")).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void aBlockWorksInBothDirectionsAndIsNotTold() {
        showLeader();
        final String profile = "/community/people/" + LEADER_ACCOUNT;
        final String block = "/safety/blocks/" + MEMBER_ACCOUNT;
        assertThat(get(MEMBER, profile)).hasStatusOk();
        assertThat(put(LEADER, block, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(put(LEADER, block, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, "/safety/blocks")).bodyJson().extractingPath("$[*].displayName").asArray()
                .containsExactly("Marcela");
        assertThat(get(MEMBER, profile)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(MEMBER, "/safety/blocks")).bodyText().isEqualTo("[]");
        // Only who blocked can undo it.
        assertThat(request(HttpMethod.DELETE, MEMBER, "/safety/blocks/" + LEADER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, profile)).hasStatus(HttpStatus.NOT_FOUND);

        // The one who blocks stops seeing the other too.
        assertThat(request(HttpMethod.DELETE, LEADER, block, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(put(MEMBER, "/safety/blocks/" + LEADER_ACCOUNT, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, profile)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(put(MEMBER, block, "")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(put(MEMBER, "/safety/blocks/" + MEMBER, "")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void nobodyFloodsTheTeam() throws Exception {
        for (int sent = 0; sent < 10; sent++) {
            report(VISITOR, "OTHER", null, "NOBODY");
        }
        assertThat(post(VISITOR, REPORTS, body("OTHER", null, "NOBODY"))).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(post(MEMBER, REPORTS, "{\"category\":\"OTHER\",\"description\":\" \"}"))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        // An account that does not exist gives no clue.
        report(MEMBER, "OTHER", ID.formatted("b000", "99"), "NOBODY");
    }

    private void showLeader() {
        for (final String purpose : new String[] {"PERSONAL_DATA", "COMMUNITY_PROFILE"}) {
            assertThat(put(LEADER, "/me/privacy/" + purpose,
                    "{\"granted\":true,\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
        }
        assertThat(put(LEADER, "/me/data", "{\"about\":\"Me gusta cantar\",\"birthDate\":\"1990-05-14\"}"))
                .hasStatusOk();
    }

    private String report(String subject, String category, String accountId, String avoid)
            throws UnsupportedEncodingException {
        final MvcTestResult sent = post(subject, REPORTS, body(category, accountId, avoid));
        assertThat(sent).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(sent.getResponse().getContentAsString(), "$.id");
    }

    private static String body(String category, String accountId, String avoid) {
        return ("{\"category\":\"%s\",\"description\":\"Me envía mensajes que no quiero\","
                + "\"accountId\":%s,\"avoid\":\"%s\"}")
                .formatted(category, accountId == null ? "null" : "\"" + accountId + "\"", avoid);
    }

    private MvcTestResult get(String subject, String path) {
        return request(HttpMethod.GET, subject, path, "");
    }

    private MvcTestResult post(String subject, String path, String body) {
        return request(HttpMethod.POST, subject, path, body);
    }

    private MvcTestResult put(String subject, String path, String body) {
        return request(HttpMethod.PUT, subject, path, body);
    }

    private MvcTestResult request(HttpMethod method, String subject, String path, String body) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
