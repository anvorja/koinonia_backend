package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** AT-19: only the responsible ones read who asked for help, and nobody else alerts the community. */
class EmergencyIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String PERSON = ID.formatted("9000", "01");
    private static final String FRIEND = ID.formatted("9000", "04");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String CARER = ID.formatted("9000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String SUPER_ADMIN = ID.formatted("9000", "13");
    private static final String LEAD = "/emergencies";
    private static final String TASKS = "/me/emergency-tasks";
    private static final String PLACE = "Calle Inventada 12 # 3-45";
    private static final String OPEN = "{\"title\":\"Creciente\",\"zone\":\"Alfonso López\","
            + "\"message\":\"Suban al segundo piso. Peligro: 123\"}";

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE emergency.emergency, emergency.bulletin, emergency.responsible, emergency.answer, "
                + "emergency.offer, emergency.mission, emergency.emergency_event, volunteers.clearance, "
                + "notices.notice, privacy.consent_event, people.personal_data").update();
    }

    @Test
    void onlyWhoGoesReadsThePlaceAndOnlyWhenAllAccepted() {
        ready();
        for (final String other : List.of(PERSON, SECRETARY, CARER, SUPER_ADMIN, LEADER)) {
            assertThat(send(HttpMethod.POST, other, LEAD, OPEN)).hasStatus(HttpStatus.FORBIDDEN);
        }
        final String id = JsonPath.read(body(send(HttpMethod.POST, PASTOR, LEAD, OPEN)), "$.id");
        assertThat(count("notices.notice WHERE kind = 'EMERGENCY'")).isEqualTo(count("access.account WHERE "
                + "status = 'ACTIVE' AND verification = 'VERIFIED'") - 1);
        final String own = "/me/emergencies/" + id;
        assertThat(send(HttpMethod.PUT, PERSON, own + "/answer", "{\"well\":false,\"needs\":[\"FOOD\"],"
                + "\"people\":3,\"place\":\"" + PLACE + "\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.PUT, FRIEND, own + "/offer", "{\"aids\":[\"CAR\",\"HANDS\"]}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, FRIEND, "/community/emergencies", ""))).contains("segundo piso")
                .doesNotContain(PLACE);
        assertThat(body(send(HttpMethod.GET, PASTOR, LEAD + "/" + id, ""))).contains(PLACE, "Marcela", "HANDS");
        for (final String other : List.of(FRIEND, SECRETARY, CARER, SUPER_ADMIN)) {
            assertThat(send(HttpMethod.GET, other, LEAD + "/" + id, "")).hasStatus(HttpStatus.FORBIDDEN);
        }

        final String helpers = "{\"accountId\":\"" + ID.formatted("a000", "01") + "\",\"safe\":true,\"helpers\":[\""
                + ID.formatted("a000", "04") + "\",\"" + ID.formatted("a000", "05") + "\"]}";
        final List<Integer> answers = IntStream.range(0, 5).parallel().mapToObj(each ->
                send(HttpMethod.POST, PASTOR, LEAD + "/" + id + "/tasks", helpers).getResponse().getStatus()).toList();
        assertThat(answers).containsOnlyOnce(204).containsOnly(204, 409);
        final String task = JsonPath.read(body(send(HttpMethod.GET, FRIEND, TASKS, "")), "$[0].id");
        final String place = TASKS + "/" + task + "/place";
        assertThat(send(HttpMethod.POST, FRIEND, TASKS + "/" + task + "/answer", "{\"going\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, FRIEND, TASKS, ""))).doesNotContain("Marcela", "FOOD", PLACE);
        assertThat(send(HttpMethod.GET, FRIEND, place, "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send(HttpMethod.POST, LEADER, TASKS + "/" + task + "/answer", "{\"going\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, FRIEND, place, ""))).contains(PLACE);
        assertThat(send(HttpMethod.GET, CARER, place, "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send(HttpMethod.POST, LEADER, TASKS + "/" + task + "/end", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, FRIEND, place, "")).hasStatus(HttpStatus.NOT_FOUND);

        assertThat(send(HttpMethod.POST, PASTOR, LEAD + "/" + id + "/close", "{\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, PASTOR, LEAD, ""))).contains("\"helped\":1", "\"people\":3");
        assertThat(send(HttpMethod.PUT, PERSON, "/me/privacy/PERSONAL_DATA", "{\"granted\":false,\"policyVersion\":"
                + currentPolicy() + "}")).satisfies(result ->
                assertThat(result.getResponse().getStatus()).isBetween(200, 204));
        assertThat(count("emergency.answer")).isZero();
        assertThat(count("emergency.mission")).isZero();
    }

    @Test
    void whoAPastorTrustsLeadsOnlyTheirs() {
        ready();
        clear("04", "EMERGENCY");
        final String id = JsonPath.read(body(send(HttpMethod.POST, PASTOR, LEAD, OPEN)), "$.id");
        assertThat(send(HttpMethod.GET, FRIEND, LEAD + "/" + id, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, PASTOR, LEAD + "/" + id + "/team/" + ID.formatted("a000", "04"), ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, FRIEND, LEAD + "/" + id, "")).hasStatus(HttpStatus.OK);
        assertThat(send(HttpMethod.PUT, FRIEND, LEAD + "/" + id + "/closed-zones",
                "{\"closedZones\":\"El jarillón\",\"version\":1}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.POST, FRIEND, LEAD + "/" + id + "/bulletins", "{\"text\":\"Nivel del río alto\","
                + "\"official\":true,\"source\":\"Bomberos\",\"link\":\"https://ejemplo.test/a\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, PERSON, "/community/emergencies", ""))).contains("jarillón", "Bomberos");
        assertThat(send(HttpMethod.DELETE, PASTOR, LEAD + "/" + id + "/team/" + ID.formatted("a000", "04"), ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, FRIEND, LEAD + "/" + id, "")).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void aMissingParameterIsAMistakeOfWhoAsks() {
        assertThat(send(HttpMethod.GET, PERSON, "/community/nearby", "")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    private void ready() {
        for (final String each : List.of("01", "04", "05")) {
            jdbc.sql("INSERT INTO people.personal_data (account_id, birth_date, updated_at) "
                    + "VALUES (:id::uuid, '1990-01-01', now())").param("id", ID.formatted("a000", each)).update();
            jdbc.sql("INSERT INTO privacy.consent_event (account_id, purpose, audience, granted, policy_version, "
                            + "origin, actor_id, decided_at) VALUES (:id::uuid, 'PERSONAL_DATA', 'CHURCH_OFFICE', "
                            + "true, :version, 'WEB', :id::uuid, now())")
                    .param("id", ID.formatted("a000", each)).param("version", currentPolicy()).update();
        }
        clear("04", "RESCUE");
        clear("05", "RESCUE");
    }

    private void clear(String person, String risk) {
        jdbc.sql("INSERT INTO volunteers.clearance (account_id, risk, basis, valid_until, given_by, given_at) "
                        + "VALUES (:id::uuid, :risk, 'Prueba', current_date + 30, :pastor::uuid, now())")
                .param("id", ID.formatted("a000", person)).param("risk", risk)
                .param("pastor", ID.formatted("a000", "10")).update();
    }

    private int count(String what) {
        return jdbc.sql("SELECT count(*) FROM " + what).query(Integer.class).single();
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String body) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
