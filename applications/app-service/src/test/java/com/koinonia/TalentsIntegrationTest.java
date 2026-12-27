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

/** From what a person writes about themselves to the moment two people talk. */
class TalentsIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String MEMBER_ACCOUNT = ID.formatted("a000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String LEADER_ACCOUNT = ID.formatted("a000", "05");
    private static final String CARER = ID.formatted("9000", "09");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String OWN = "/me/talents";
    private static final String SEARCH = "/community/talents";
    private static final String CONTACTS = "/connections";
    private static final String QUEUE = "/admin/talent-reviews";

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE talents.talent, talents.talent_review, talents.connection, safety.block, "
                + "privacy.consent_event, people.personal_data").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @Test
    void othersFindATalentOnlyWhileItsOwnerShowsIt() throws Exception {
        assertThat(post(LEADER, OWN, talent("TRADE", "Electricista", "PAID"))).hasStatus(HttpStatus.CONFLICT);
        show(LEADER);
        final String id = add(LEADER, "TRADE", "Instalación eléctrica", "BOTH");
        assertThat(get(MEMBER, SEARCH)).hasStatusOk().bodyText().contains("Paola", "\"verified\":false")
                .doesNotContain("300123", "Laureles", "1990", "review");
        for (final String filter : new String[] {"category=HOME_REPAIR", "kind=TRADE", "terms=PAID",
            "terms=VOLUNTEER", "text=ELECTRICA"}) {
            assertThat(get(MEMBER, SEARCH + "?" + filter)).bodyText().contains(id);
        }
        for (final String filter : new String[] {"category=MUSIC", "kind=TALENT", "terms=NOT_OFFERED",
            "text=%25", "neighborhood=Laureles", "after=ffffffff-ffff-ffff-ffff-ffffffffffff"}) {
            assertThat(get(MEMBER, SEARCH + "?" + filter)).hasStatusOk().bodyText().doesNotContain(id);
        }
        assertThat(get(MEMBER, SEARCH + "?category=NOPE")).hasStatus(HttpStatus.BAD_REQUEST);
        accept(LEADER, "COMMUNITY_NEIGHBORHOOD", true);
        assertThat(get(MEMBER, SEARCH + "?neighborhood=laureles")).bodyText().contains(id);
        final String person = "/community/people/" + LEADER_ACCOUNT + "/talents";
        assertThat(get(MEMBER, person)).bodyText().contains(id);
        assertThat(get(VISITOR, SEARCH)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1" + SEARCH)).hasStatus(HttpStatus.UNAUTHORIZED);

        accept(LEADER, "COMMUNITY_TALENTS", false);
        assertThat(get(MEMBER, SEARCH)).bodyText().doesNotContain(id);
        assertThat(get(MEMBER, person)).bodyText().isEqualTo("[]");
        accept(LEADER, "PERSONAL_DATA", false);
        assertThat(jdbc.sql("SELECT count(*) FROM talents.talent").query(Integer.class).single()).isZero();
    }

    @Test
    void theOfficeConfirmsAProfessionAndTheChangeOfItsTextUndoesIt() throws Exception {
        show(LEADER);
        final String id = add(LEADER, "PROFESSION", "Abogada", "PAID");
        assertThat(post(LEADER, OWN + "/" + id + "/review", "")).hasStatusOk();
        assertThat(get(MEMBER, SEARCH)).bodyText().contains("\"verified\":false").doesNotContain("ASKED");
        assertThat(get(SECRETARY, QUEUE)).hasStatusOk().bodyText().contains(id, "Paola");
        final String answer = "{\"accepted\":true,\"note\":\"Vi la tarjeta profesional\",\"version\":2}";
        assertThat(post(SECRETARY, QUEUE + "/" + id, answer)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(SECRETARY, QUEUE + "/" + id, answer)).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(MEMBER, SEARCH)).bodyText().contains("\"verified\":true").doesNotContain("tarjeta");
        assertThat(jdbc.sql("SELECT note FROM talents.talent_review").query(String.class).single())
                .isEqualTo("Vi la tarjeta profesional");
        assertThat(request(HttpMethod.PUT, LEADER, OWN + "/" + id, "{\"kind\":\"PROFESSION\",\"category\":"
                + "\"HEALTH\",\"title\":\"Médica\",\"terms\":\"PAID\",\"version\":3}")).hasStatusOk();
        assertThat(get(MEMBER, SEARCH)).bodyText().contains("Médica", "\"verified\":false");
        assertThat(request(HttpMethod.DELETE, MEMBER, OWN + "/" + id, "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(request(HttpMethod.DELETE, LEADER, OWN + "/" + id, "")).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void aReportedTalentIsReadByTheTeamAsItWas() throws Exception {
        show(LEADER);
        final String id = add(LEADER, "TRADE", "Electricista", "PAID");
        final String report = "{\"category\":\"FRAUD\",\"description\":\"Pide dinero por adelantado\","
                + "\"accountId\":\"" + LEADER_ACCOUNT + "\",\"talentId\":\"" + id + "\",\"avoid\":\"NOBODY\"}";
        final MvcTestResult sent = post(MEMBER, "/safety/reports", report);
        assertThat(sent).hasStatus(HttpStatus.CREATED).bodyText().doesNotContain("Electricista");
        assertThat(request(HttpMethod.DELETE, LEADER, OWN + "/" + id, "")).hasStatus(HttpStatus.NO_CONTENT);
        final String one = "/admin/reports/" + JsonPath.read(text(sent), "$.id");
        assertThat(get(CARER, one)).hasStatusOk().bodyJson().extractingPath("$.talent").asString()
                .startsWith("Electricista");
        assertThat(get(CARER, "/admin/reports")).bodyText().doesNotContain("Electricista");
        jdbc.sql("TRUNCATE safety.report, safety.report_event, safety.report_access, safety.hidden_profile").update();
    }

    @Test
    void twoPeopleTalkOnlyWhenBothWant() throws Exception {
        show(LEADER);
        final String ask = "{\"talentId\":\"" + add(LEADER, "TRADE", "Electricista", "PAID")
                + "\",\"message\":\"¿Me ayudas con una lámpara?\",\"sharePhone\":true}";
        assertThat(post(MEMBER, CONTACTS, ask)).hasStatus(HttpStatus.CONFLICT);
        show(MEMBER);
        assertThat(post(MEMBER, CONTACTS, ask)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(MEMBER, CONTACTS, ask)).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(LEADER, CONTACTS)).bodyText().contains("Marcela", "lámpara").doesNotContain("+57");
        final String one = CONTACTS + "/" + JsonPath.read(text(get(LEADER, CONTACTS)), "$[0].id");
        final String yes = "{\"accepted\":true,\"answer\":\"Claro\",\"sharePhone\":false}";
        assertThat(post(MEMBER, one + "/answer", yes)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post(SECRETARY, one + "/answer", yes)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post(LEADER, one + "/answer", yes)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, CONTACTS)).bodyText().contains("+573001234567");
        assertThat(get(MEMBER, CONTACTS)).bodyText().contains("ACCEPTED", "Claro").doesNotContain("+57");

        assertThat(request(HttpMethod.PUT, SECRETARY, one + "/result", "{\"done\":true}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(request(HttpMethod.PUT, MEMBER, one + "/result", "{\"done\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(request(HttpMethod.PUT, LEADER, one + "/result", "{\"done\":false}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, CONTACTS)).bodyText().contains("\"done\":true", "\"otherDone\":false");
        assertThat(request(HttpMethod.PUT, LEADER, one + "/result", "{\"done\":null}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, CONTACTS)).bodyText().contains("\"done\":true", "\"otherDone\":null");

        assertThat(request(HttpMethod.PUT, LEADER, "/safety/blocks/" + MEMBER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, CONTACTS)).bodyText().isEqualTo("[]");
        assertThat(get(MEMBER, CONTACTS)).bodyText().isEqualTo("[]");
        assertThat(get(MEMBER, SEARCH)).bodyText().doesNotContain("Paola");
        assertThat(post(MEMBER, CONTACTS, ask)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(request(HttpMethod.DELETE, LEADER, "/safety/blocks/" + MEMBER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(request(HttpMethod.DELETE, LEADER, one, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, CONTACTS)).bodyText().contains("ENDED").doesNotContain("+57");
        assertThat(post(MEMBER, CONTACTS, ask)).hasStatus(HttpStatus.CONFLICT);
    }

    /** Everything that this person needs to be found, with a phone and a neighborhood that are not shown. */
    private void show(String subject) {
        accept(subject, "PERSONAL_DATA", true);
        assertThat(request(HttpMethod.PUT, subject, "/me/data", "{\"phone\":\"3001234567\",\"neighborhood\":"
                + "\"Laureles\",\"birthDate\":\"1990-05-14\"}")).hasStatusOk();
        accept(subject, "COMMUNITY_PROFILE", true);
        accept(subject, "COMMUNITY_TALENTS", true);
    }

    private void accept(String subject, String purpose, boolean granted) {
        assertThat(request(HttpMethod.PUT, subject, "/me/privacy/" + purpose,
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private String add(String subject, String kind, String title, String terms) throws UnsupportedEncodingException {
        final MvcTestResult added = post(subject, OWN, talent(kind, title, terms));
        assertThat(added).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(text(added), "$.talents[0].id");
    }

    private static String talent(String kind, String title, String terms) {
        return "{\"kind\":\"%s\",\"category\":\"HOME_REPAIR\",\"title\":\"%s\",\"terms\":\"%s\"}"
                .formatted(kind, title, terms);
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

    private MvcTestResult request(HttpMethod method, String subject, String path, String body) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
