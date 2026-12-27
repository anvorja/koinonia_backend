package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.nearby.model.Closeness;
import com.koinonia.nearby.model.Place;
import java.io.UnsupportedEncodingException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Acceptance tests of the first stage that cross several modules, with the number they have in the requirements.
 * AT-14 is in {@link WebSessionIntegrationTest} and {@link ApiIntegrationTest}. All the homes are made up.
 */
@ExtendWith(OutputCaptureExtension.class)
class AcceptanceIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String LEADER_ACCOUNT = ID.formatted("a000", "05");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String TECHNICAL = ID.formatted("9000", "12");
    private static final String OWN_GROUP = "/scopes/" + ID.formatted("c000", "01");
    private static final String OTHER_GROUP = "/scopes/" + ID.formatted("c000", "04");
    private static final String NEAR = "/community/nearby?within=";
    private static final Place HOME = new Place(3.37840, -76.53040);

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE nearby.home, visits.visit, visits.visit_event, privacy.consent_event, "
                + "people.personal_data").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    /** AT-02 */
    @Test
    void aVisitorSeesTheAgendaAndAsksToBeWelcomedButHasNoDirectory() throws Exception {
        assertThat(get(VISITOR, "/events")).hasStatusOk().bodyText().contains("Culto")
                .doesNotContain("Noche de oración");
        assertThat(get(VISITOR, "/welcome/contents")).hasStatusOk().bodyText().contains("tu-primera-visita");
        ready(VISITOR);
        assertThat(request(HttpMethod.POST, VISITOR, "/me/visit", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(VISITOR, "/me/visit")).hasStatusOk().bodyText().contains("REQUESTED");
        assertThat(get(SECRETARY, "/admin/visits")).hasStatusOk().bodyText().contains("Daniela");

        ready(LEADER);
        for (final String directory : List.of("/community/people/" + LEADER_ACCOUNT, "/community/talents",
                "/community/people/" + LEADER_ACCOUNT + "/talents", NEAR + "FIVE_KM", "/community/prayers",
                "/admin/records")) {
            final MvcTestResult answer = get(VISITOR, directory);
            assertThat(answer.getResponse().getStatus()).as(directory).isIn(403, 404, 409);
            assertThat(answer).bodyText().doesNotContain("Paola", "Laureles");
        }
    }

    /** AT-04 */
    @Test
    void leavingTheMapWorksFromTheNextRequestOfAnOpenSession() throws Exception {
        neighbour(MEMBER, "3.37120", "-76.53040");
        ready(LEADER);
        mark(LEADER, HOME);
        assertThat(get(MEMBER, NEAR + "ONE_KM")).bodyText().doesNotContain("Paola");
        accept(LEADER, "COMMUNITY_NEARBY", true);
        assertThat(get(MEMBER, NEAR + "ONE_KM")).hasStatusOk().bodyText().contains("Paola");

        accept(LEADER, "COMMUNITY_NEARBY", false);
        assertThat(get(MEMBER, NEAR + "ONE_KM")).hasStatusOk().bodyText().contains("\"found\":[]");
        // Who is not seen does not see: asking the API directly is refused too.
        assertThat(get(LEADER, NEAR + "ONE_KM")).hasStatus(HttpStatus.CONFLICT).bodyText()
                .doesNotContain("Marcela");
        assertThat(jdbc.sql("SELECT count(*) FROM privacy.consent_event e JOIN access.account a "
                        + "ON a.id = e.account_id WHERE a.identity_subject = :leader AND purpose = 'COMMUNITY_NEARBY'")
                .param("leader", LEADER).query(Integer.class).single()).isEqualTo(2);
    }

    /** AT-05: whoever repeats the search from many places only finds the same moved point again. */
    @Test
    void searchingFromManyPlacesNeverLeadsToTheHome(CapturedOutput log) throws Exception {
        neighbour(LEADER, "3.37840", "-76.53040");
        ready(MEMBER);
        accept(MEMBER, "COMMUNITY_NEARBY", true);
        final Set<Place> points = new HashSet<>();
        for (final Place from : List.of(new Place(3.3739, -76.5304), new Place(3.3784, -76.5259),
                new Place(3.3829, -76.5304), new Place(3.3784, -76.5394), new Place(3.3650, -76.5304))) {
            mark(MEMBER, from);
            for (final Closeness within : Closeness.values()) {
                final String answer = text(get(MEMBER, NEAR + within));
                assertThat(answer).doesNotContain("Calle", "Laureles", "300123");
                final List<Map<String, Double>> found = JsonPath.read(answer, "$.found[*].point");
                found.forEach(each -> points.add(new Place(each.get("latitude"), each.get("longitude"))));
                final Place shown = points.stream().findFirst().orElse(null);
                // What is said about the distance comes from the moved point too, so it adds nothing.
                assertThat(shown == null || found.isEmpty() == from.distanceTo(shown) > within.meters())
                        .as("%s from %s", within, from).isTrue();
            }
        }
        assertThat(points).hasSize(1).allSatisfy(shown ->
                assertThat(shown.distanceTo(HOME)).isBetween(29.0, 51.0));
        assertThat(request(HttpMethod.PUT, MEMBER, "/me/nearby/home", "{\"latitude\":3.4,\"longitude\":-76.5}"))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
        int allowed = 5 * Closeness.values().length;
        while (get(MEMBER, NEAR + "ONE_KM").getResponse().getStatus() == 200) {
            allowed++;
        }
        assertThat(allowed).isEqualTo(120);
        assertThat(get(MEMBER, NEAR + "ONE_KM")).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(log).contains("Limit exceeded").doesNotContain("3.3784");
    }

    /** AT-06 */
    @Test
    void changingAnIdOrExportingOutsideTheScopeIsRefusedAndLeavesATrace(CapturedOutput log) {
        assertThat(get(LEADER, OWN_GROUP)).hasStatusOk();
        assertThat(get(LEADER, OTHER_GROUP)).hasStatus(HttpStatus.NOT_FOUND).bodyText().doesNotContain("Centro");
        final String record = "/admin/records/" + jdbc.sql("SELECT id FROM people.official_record LIMIT 1")
                .query(String.class).single();
        final String export = "{\"reason\":\"Invitar al retiro\",\"memberships\":[\"MEMBER\"],"
                + "\"fields\":[\"EMAIL\"]}";
        for (final String who : List.of(VISITOR, MEMBER, LEADER, TECHNICAL)) {
            assertThat(get(who, record)).hasStatus(HttpStatus.FORBIDDEN).bodyText().doesNotContain("legalName");
            assertThat(request(HttpMethod.POST, who, "/admin/record-exports", export))
                    .hasStatus(HttpStatus.FORBIDDEN).bodyText().doesNotContain("legalName");
        }
        assertThat(log).contains(OTHER_GROUP, "/admin/record-exports", "(403)").doesNotContain("Invitar al retiro");
    }

    private void neighbour(String subject, String latitude, String longitude) {
        ready(subject);
        mark(subject, new Place(Double.parseDouble(latitude), Double.parseDouble(longitude)));
        accept(subject, "COMMUNITY_NEARBY", true);
    }

    private void ready(String subject) {
        accept(subject, "PERSONAL_DATA", true);
        assertThat(request(HttpMethod.PUT, subject, "/me/data", "{\"phone\":\"3001234567\",\"neighborhood\":"
                + "\"Laureles\",\"birthDate\":\"1990-05-14\",\"address\":\"Calle Inventada 1\"}")).hasStatusOk();
        accept(subject, "COMMUNITY_PROFILE", true);
    }

    private void accept(String subject, String purpose, boolean granted) {
        assertThat(request(HttpMethod.PUT, subject, "/me/privacy/" + purpose,
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private void mark(String subject, Place home) {
        assertThat(request(HttpMethod.PUT, subject, "/me/nearby/home", "{\"latitude\":" + home.latitude()
                + ",\"longitude\":" + home.longitude() + "}")).hasStatusOk();
    }

    private static String text(MvcTestResult result) throws UnsupportedEncodingException {
        return result.getResponse().getContentAsString();
    }

    private MvcTestResult get(String subject, String path) {
        return request(HttpMethod.GET, subject, path, "");
    }

    private MvcTestResult request(HttpMethod method, String subject, String path, String body) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(subject))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
