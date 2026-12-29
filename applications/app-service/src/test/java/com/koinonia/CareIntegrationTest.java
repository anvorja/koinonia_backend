package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.care.usecase.CoordinateCareUseCase;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** AT-11: only who was assigned, and accepted by the person, learns where someone vulnerable lives. */
class CareIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String PERSON = ID.formatted("9000", "01");
    private static final String FRIEND = ID.formatted("9000", "04");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String CARER = ID.formatted("9000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String SUPER_ADMIN = ID.formatted("9000", "13");
    private static final String FRIEND_ACCOUNT = ID.formatted("a000", "04");
    private static final String LEADER_ACCOUNT = ID.formatted("a000", "05");
    private static final String PERSON_RECORD = ID.formatted("d000", "01");
    private static final String ADMIN = "/admin/care";
    private static final String OWN = "/me/care";
    private static final String GOING = "/me/care-visits";
    private static final String STREET = "Calle Inventada 12 # 3-45";

    @Autowired
    private CoordinateCareUseCase coordinate;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE care.care_case, care.visit, care.incident, care.care_event, volunteers.clearance, "
                + "volunteers.volunteer_event, notices.notice, privacy.consent_event, people.personal_data, "
                + "access.attempt").update();
    }

    @Test
    void onlyWhoThePersonAcceptedReadsTheAddress() {
        ready();
        assertThat(send(HttpMethod.PUT, PERSON, OWN, "{\"help\":[\"COMPANY\",\"ERRANDS\"]}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        final String id = JsonPath.read(body(send(HttpMethod.GET, CARER, ADMIN, "")), "$.cases[0].id");
        assertThat(send(HttpMethod.GET, SUPER_ADMIN, ADMIN, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.GET, SECRETARY, ADMIN, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, CARER, ADMIN + "/" + id + "/responsible", "{\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(propose(id, 2, FRIEND_ACCOUNT)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        final List<Integer> answers = IntStream.range(0, 5).parallel().mapToObj(each ->
                propose(id, 2, FRIEND_ACCOUNT, LEADER_ACCOUNT).getResponse().getStatus()).toList();
        assertThat(answers).containsOnlyOnce(204).containsOnly(204, 409);

        assertThat(body(send(HttpMethod.GET, FRIEND, GOING, ""))).isEqualTo("[]");
        final String visit = JsonPath.read(body(send(HttpMethod.GET, PERSON, OWN, "")), "$.care.visit.id");
        final String address = GOING + "/" + visit + "/address";
        assertThat(send(HttpMethod.GET, FRIEND, address, "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send(HttpMethod.POST, PERSON, OWN + "/visits/" + visit + "/answer", "{\"accepted\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, FRIEND, GOING, ""))).contains("Marcela", "ERRANDS", "Gloria")
                .doesNotContain(STREET);
        assertThat(body(send(HttpMethod.GET, FRIEND, address, ""))).contains(STREET);
        for (final String other : List.of(CARER, PASTOR, SECRETARY, PERSON)) {
            assertThat(send(HttpMethod.GET, other, address, "")).hasStatus(HttpStatus.NOT_FOUND);
        }
        assertThat(send(HttpMethod.GET, SUPER_ADMIN, address, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(count("care.care_event WHERE kind = 'ADDRESS_READ'")).isEqualTo(1);
        assertThat(body(send(HttpMethod.GET, CARER, ADMIN, ""))).doesNotContain(STREET);

        assertThat(send(HttpMethod.POST, LEADER, GOING + "/" + visit + "/end", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, FRIEND, address, "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(propose(id, 3, FRIEND_ACCOUNT)).hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, CARER, ADMIN + "/" + id + "/talk", "{\"version\":3}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(propose(id, 4, FRIEND_ACCOUNT)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(coordinate.review()).isZero();

        // Withdrawing the consent forgets everything but who did what, and what went wrong.
        assertThat(send(HttpMethod.POST, PERSON, "/me/care-incidents", "{\"caseId\":\"" + id + "\",\"aboutId\":\""
                + FRIEND_ACCOUNT + "\",\"text\":\"Pidió dinero en la visita\"}")).hasStatus(HttpStatus.NO_CONTENT);
        consent(false);
        assertThat(count("care.care_case") + count("care.visit")).isZero();
        final String incidents = body(send(HttpMethod.GET, PASTOR, "/admin/care-incidents", ""));
        assertThat(incidents).contains("Pidió dinero", "Andrés");
        assertThat(send(HttpMethod.POST, PASTOR, "/admin/care-incidents/" + JsonPath.read(incidents, "$[0].id")
                + "/review", "{\"outcome\":\"Hablamos con las dos personas\"}")).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void theOfficeWritesOneDownAndItIsDeletedInTime() {
        ready();
        final String body = "{\"recordId\":\"" + PERSON_RECORD + "\",\"help\":[\"PRAYER\"],\"allowed\":%s}";
        assertThat(send(HttpMethod.POST, SECRETARY, ADMIN, body.formatted("false")))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(send(HttpMethod.POST, SECRETARY, ADMIN, body.formatted("true"))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.POST, SECRETARY, ADMIN, body.formatted("true"))).hasStatus(HttpStatus.CONFLICT);
        final String id = JsonPath.read(body(send(HttpMethod.GET, PASTOR, ADMIN, "")), "$.cases[0].id");
        assertThat(send(HttpMethod.PUT, PASTOR, ADMIN + "/" + id + "/responsible", "{\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, PASTOR, ADMIN + "/" + id + "/phone", "")).hasStatusOk();
        assertThat(send(HttpMethod.POST, PASTOR, ADMIN + "/" + id + "/end", "{\"version\":2}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(coordinate.review()).isZero();
        jdbc.sql("UPDATE care.care_case SET closed_at = now() - interval '91 days'").update();
        assertThat(coordinate.review()).isEqualTo(1);
        assertThat(count("care.care_case")).isZero();
    }

    /** The person lets the church keep their address, and a pastor cleared two people. */
    private void ready() {
        consent(true);
        assertThat(send(HttpMethod.PUT, PERSON, "/me/data", "{\"phone\":\"3001234567\",\"birthDate\":\"1990-05-14\","
                + "\"address\":\"" + STREET + "\"}")).hasStatusOk();
        for (final String account : List.of(FRIEND_ACCOUNT, LEADER_ACCOUNT)) {
            jdbc.sql("INSERT INTO volunteers.clearance (account_id, risk, basis, valid_until, given_by, given_at) "
                            + "VALUES (CAST(:account AS uuid), 'VULNERABLE', 'Entrevista hecha', :until, "
                            + "CAST(:pastor AS uuid), now())").param("account", account)
                    .param("until", today().plusDays(90)).param("pastor", ID.formatted("a000", "10")).update();
        }
    }

    private MvcTestResult propose(String id, int version, String... companions) {
        return send(HttpMethod.POST, CARER, ADMIN + "/" + id + "/visits", "{\"day\":\"" + today()
                + "\",\"at\":\"15:00\",\"companions\":[\"" + String.join("\",\"", companions) + "\"],\"version\":"
                + version + "}");
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("America/Bogota"));
    }

    private void consent(boolean granted) {
        assertThat(send(HttpMethod.PUT, PERSON, "/me/privacy/PERSONAL_DATA",
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private int count(String from) {
        return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String json) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
