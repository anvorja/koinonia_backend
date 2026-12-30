package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Neighbours find each other, and only who was sent knows where someone lives. All the homes are made up. */
class NearbyIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String MEMBER_ACCOUNT = ID.formatted("a000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String OTHER_LEADER = ID.formatted("9000", "06");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String TECHNICAL = ID.formatted("9000", "12");
    private static final String SUPER_ADMIN = ID.formatted("9000", "13");
    private static final String LEADER_CODE = "00000005";
    private static final String OWN = "/me/nearby";
    private static final String NEAR = "/community/nearby?within=";
    private static final String VISITS = "/admin/visits";
    private static final String MINE = "/me/assigned-visits";

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE nearby.home, visits.visit, visits.visit_event, safety.block, privacy.consent_event, "
                + "people.personal_data").update();
        jdbc.sql("DELETE FROM access.attempt").update();
        jdbc.sql("DELETE FROM people.official_record_change WHERE record_id IN (SELECT id FROM people.official_record "
                + "WHERE legal_name = 'Olga Inventada Prueba')").update();
        jdbc.sql("DELETE FROM people.official_record WHERE legal_name = 'Olga Inventada Prueba'").update();
    }

    @Test
    void neighboursFindEachOtherButNeverTheHome() throws Exception {
        assertThat(get(VISITOR, OWN)).hasStatusOk().bodyText().contains("VERIFICATION");
        assertThat(mark(MEMBER, "3.37120", "-76.53040")).hasStatus(HttpStatus.CONFLICT);
        ready(MEMBER);
        ready(LEADER);
        assertThat(get(MEMBER, OWN)).bodyText().contains("HOME");
        assertThat(get(MEMBER, NEAR + "ONE_KM")).hasStatus(HttpStatus.CONFLICT);
        assertThat(mark(MEMBER, "40.4", "-3.7")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(mark(MEMBER, "null", "-76.5")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mark(MEMBER, "3.37120", "-76.53040")).hasStatusOk().bodyText().contains("APPEAR", "3.3712");
        // Some 800 meters to the north.
        assertThat(mark(LEADER, "3.37840", "-76.53040")).hasStatusOk();
        accept(MEMBER, "COMMUNITY_NEARBY", true);
        assertThat(get(MEMBER, NEAR + "ONE_KM")).hasStatusOk().bodyText().doesNotContain("Paola");
        accept(LEADER, "COMMUNITY_NEARBY", true);
        final String found = text(get(MEMBER, NEAR + "ONE_KM"));
        assertThat(found).contains("Paola", "ONE_KM").doesNotContain("Calle", "300123", "1990", "home", "Laureles");
        // Moved straight to the east, it keeps the latitude.
        assertThat(JsonPath.<Object>read(found, "$.found[0].point"))
                .isNotEqualTo(Map.of("latitude", 3.3784, "longitude", -76.5304));
        assertThat(text(get(MEMBER, NEAR + "ONE_KM"))).isEqualTo(found);
        assertThat(get(MEMBER, NEAR + "HALF_KM")).bodyText().doesNotContain("Paola");
        assertThat(get(MEMBER, NEAR + "9000")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(get(VISITOR, NEAR + "ONE_KM")).hasStatus(HttpStatus.CONFLICT);
        assertThat(mvc.get().uri("/api/v1" + NEAR + "ONE_KM")).hasStatus(HttpStatus.UNAUTHORIZED);

        // Who runs the platform sees the same points without having a home, and nobody else does.
        final String watched = text(get(SUPER_ADMIN, "/admin/nearby"));
        assertThat(watched).contains("Paola", "Marcela").doesNotContain("Calle", "3.3712,", "1990");
        assertThat(JsonPath.<List<Object>>read(watched, "$.people[?(@.displayName =~ /Paola.*/)].point"))
                .containsExactly(JsonPath.<Object>read(found, "$.found[0].point"));
        assertThat(get(SECRETARY, "/admin/nearby")).hasStatus(HttpStatus.FORBIDDEN);
        // They are two: the number is not told, neither here nor by subtraction.
        final String counted = text(get(SUPER_ADMIN, "/admin/community-by-comuna"));
        assertThat(counted).doesNotContain("Paola", "Marcela", "latitude");
        assertThat(JsonPath.<List<Object>>read(counted, "$.comunas[*].people")).isNotEmpty().containsOnlyNulls();
        assertThat(JsonPath.<Object>read(counted, "$.total")).isNull();
        assertThat(get(SUPER_ADMIN, NEAR + "ONE_KM")).hasStatus(HttpStatus.FORBIDDEN);

        assertThat(request(HttpMethod.PUT, LEADER, "/safety/blocks/" + MEMBER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, NEAR + "FIVE_KM")).bodyText().doesNotContain("Paola");
        assertThat(get(LEADER, NEAR + "FIVE_KM")).bodyText().contains("\"found\":[]");
        accept(LEADER, "PERSONAL_DATA", false);
        assertThat(jdbc.sql("SELECT count(*) FROM nearby.home").query(Integer.class).single()).isOne();
        assertThat(request(HttpMethod.DELETE, MEMBER, OWN + "/home", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(jdbc.sql("SELECT count(*) FROM nearby.home").query(Integer.class).single()).isZero();
    }

    @Test
    void movingTooOftenIsStopped() {
        ready(MEMBER);
        for (int each = 1; each <= 5; each++) {
            assertThat(mark(MEMBER, "3.37" + each, "-76.53")).hasStatusOk();
        }
        assertThat(mark(MEMBER, "3.379", "-76.53")).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void onlyWhoIsSentReadsTheAddressAndOnlyUntilTheVisitEnds() throws Exception {
        assertThat(post(MEMBER, "/me/visit", "")).hasStatus(HttpStatus.CONFLICT);
        ready(MEMBER);
        assertThat(post(MEMBER, "/me/visit", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(MEMBER, "/me/visit", "")).hasStatus(HttpStatus.CONFLICT);
        final String waiting = text(get(SECRETARY, VISITS));
        assertThat(waiting).contains("REQUESTED").doesNotContain("Calle Inventada");
        final String id = JsonPath.read(waiting, "$[0].id");
        assertThat(get(LEADER, MINE + "/" + id + "/address")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(assign(id, "00000003", 1)).hasStatus(HttpStatus.CONFLICT);
        assertThat(assign(id, LEADER_CODE, 1)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(assign(id, LEADER_CODE, 1)).hasStatus(HttpStatus.CONFLICT);

        assertThat(get(MEMBER, "/me/visit")).bodyText().contains("ASSIGNED", "Paola");
        assertThat(get(LEADER, MINE)).bodyText().contains(id).doesNotContain("Calle Inventada");
        assertThat(get(LEADER, MINE + "/" + id + "/address")).hasStatusOk().bodyText().contains("Calle Inventada 1")
                .doesNotContain("+57");
        assertThat(get(OTHER_LEADER, MINE + "/" + id + "/address")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(MEMBER, VISITS + "/" + id + "/address")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(LEADER, VISITS + "/" + id + "/address")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(TECHNICAL, VISITS + "/" + id + "/address")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(SUPER_ADMIN, VISITS + "/" + id + "/address")).hasStatusOk().bodyText().contains("Calle");
        assertThat(jdbc.sql("SELECT count(*) FROM visits.visit_event WHERE kind = 'READ'").query(Integer.class)
                .single()).isEqualTo(2);

        assertThat(post(LEADER, MINE + "/" + id + "/end", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, MINE + "/" + id + "/address")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(LEADER, MINE)).bodyText().isEqualTo("[]");
        assertThat(get(MEMBER, "/me/visit")).bodyText().contains("null");
    }

    @Test
    void theOfficeOpensOneForWhoDoesNotUseTheApplication() throws Exception {
        final String person = "{\"legalName\":\"Olga Inventada Prueba\",\"membership\":\"MEMBER\","
                + "\"baptism\":\"UNVERIFIED\",\"birthDate\":\"1950-02-01\",\"address\":%s,\"version\":%d,"
                + "\"note\":\"Lo pidió por teléfono\"}";
        final String record = JsonPath.read(text(post(SECRETARY, "/admin/records", person.formatted("null", 0))),
                "$.id");
        final String body = "{\"recordId\":\"" + record + "\"}";
        assertThat(post(SECRETARY, VISITS, body)).hasStatus(HttpStatus.CONFLICT);
        assertThat(request(HttpMethod.PUT, SECRETARY, "/admin/records/" + record,
                person.formatted("\"Carrera Inventada 2\"", 1))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(SECRETARY, "/admin/records/" + record)).bodyText().contains("Carrera Inventada 2");
        assertThat(post(SECRETARY, VISITS, body)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(SECRETARY, VISITS, body)).hasStatus(HttpStatus.CONFLICT);
        final String id = JsonPath.read(text(get(SECRETARY, VISITS)), "$[0].id");
        assertThat(get(SECRETARY, VISITS + "/" + id + "/address")).bodyText().contains("Carrera Inventada 2");
        assertThat(post(SECRETARY, VISITS + "/" + id + "/end", "{\"done\":false,\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(SECRETARY, VISITS)).bodyText().isEqualTo("[]");
        assertThat(get(SECRETARY, VISITS + "/" + id + "/address")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void whoErasesTheirDataIsNoLongerVisited() {
        ready(MEMBER);
        assertThat(post(MEMBER, "/me/visit", "")).hasStatus(HttpStatus.NO_CONTENT);
        accept(MEMBER, "PERSONAL_DATA", false);
        assertThat(get(SECRETARY, VISITS)).bodyText().isEqualTo("[]");
        assertThat(jdbc.sql("SELECT count(*) FROM people.personal_data").query(Integer.class).single()).isZero();
    }

    private void ready(String subject) {
        accept(subject, "PERSONAL_DATA", true);
        assertThat(request(HttpMethod.PUT, subject, "/me/data", "{\"phone\":\"3001234567\",\"neighborhood\":"
                + "\"Laureles\",\"birthDate\":\"1990-05-14\",\"address\":\"Calle Inventada 1\"}")).hasStatusOk()
                .bodyText().contains("Calle Inventada 1");
        accept(subject, "COMMUNITY_PROFILE", true);
    }

    private void accept(String subject, String purpose, boolean granted) {
        assertThat(request(HttpMethod.PUT, subject, "/me/privacy/" + purpose,
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private MvcTestResult mark(String subject, String latitude, String longitude) {
        return request(HttpMethod.PUT, subject, OWN + "/home",
                "{\"latitude\":" + latitude + ",\"longitude\":" + longitude + "}");
    }

    private MvcTestResult assign(String id, String code, int version) {
        return request(HttpMethod.PUT, SECRETARY, VISITS + "/" + id + "/visitor",
                "{\"code\":\"" + code + "\",\"version\":" + version + "}");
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
