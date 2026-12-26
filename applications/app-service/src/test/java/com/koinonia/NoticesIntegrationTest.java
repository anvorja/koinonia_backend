package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Who is told about an urgent report, and that nobody else learns that it exists. */
class NoticesIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String CARER = ID.formatted("9000", "09");
    private static final String CARER_ACCOUNT = ID.formatted("a000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String ADMIN = ID.formatted("9000", "13");
    private static final String NOTICES = "/api/v1/me/notices";

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE safety.report, safety.report_event, safety.report_access, "
                + "safety.hidden_profile, notices.notice").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @Test
    void theTeamIsToldWithoutDetails() throws Exception {
        report(MEMBER, "FRAUD", null, "NOBODY");
        assertThat(unread(CARER)).isZero();
        report(MEMBER, "VIOLENCE", null, "NOBODY");
        assertThat(get(CARER)).hasStatusOk().bodyText().contains("URGENT_REPORT", "Denuncia urgente")
                .doesNotContain("Algo", "VIOLENCE", "Marcela");
        assertThat(unread(PASTOR)).isEqualTo(1);
        assertThat(unread(ADMIN)).isEqualTo(1);
        assertThat(unread(SECRETARY)).isZero();
        assertThat(unread(MEMBER)).isZero();
    }

    @Test
    void whoMayNotReadItIsNotTold() throws Exception {
        report(MEMBER, "VIOLENCE", null, "PASTORS");
        assertThat(unread(PASTOR)).isZero();
        assertThat(unread(CARER)).isEqualTo(1);
        report(MEMBER, "VIOLENCE", CARER_ACCOUNT, "NOBODY");
        assertThat(unread(CARER)).isEqualTo(1);
        report(PASTOR, "MINOR_AT_RISK", null, "NOBODY");
        assertThat(unread(PASTOR)).isEqualTo(1);
    }

    @Test
    void openingTheListReadsOnlyWhatWasThere() throws Exception {
        report(MEMBER, "VIOLENCE", null, "NOBODY");
        final String seen = JsonPath.read(get(CARER).getResponse().getContentAsString(), "$.notices[0].createdAt");
        report(MEMBER, "VIOLENCE", null, "NOBODY");
        assertThat(read(CARER, "{\"until\":\"" + seen + "\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(unread(CARER)).isEqualTo(1);
        assertThat(get(CARER)).bodyJson().extractingPath("$.notices[*].read").asArray().containsExactly(false, true);
        assertThat(unread(PASTOR)).isEqualTo(2);
        assertThat(read(CARER, "{}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri(NOTICES)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private MvcTestResult get(String subject) {
        return mvc.get().uri(NOTICES).with(bearer(subject)).exchange();
    }

    private MvcTestResult read(String subject, String body) {
        return mvc.put().uri(NOTICES + "/read").with(bearer(subject)).contentType(MediaType.APPLICATION_JSON)
                .content(body).exchange();
    }

    private int unread(String subject) throws Exception {
        return JsonPath.read(get(subject).getResponse().getContentAsString(), "$.unread");
    }

    private void report(String subject, String category, String accountId, String avoid) {
        final String account = accountId == null ? "null" : "\"" + accountId + "\"";
        assertThat(mvc.post().uri("/api/v1/safety/reports").with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"" + category + "\",\"description\":\"Algo que preocupa mucho\",\"accountId\":"
                        + account + ",\"avoid\":\"" + avoid + "\"}")).hasStatus2xxSuccessful();
    }
}
