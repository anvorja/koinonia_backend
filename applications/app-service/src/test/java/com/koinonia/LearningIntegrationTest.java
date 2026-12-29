package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.learning.usecase.ForgetLearningUseCase;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** AT-18, workshops and mentoring: reviewed, with places that are never given twice, and minors through an adult. */
class LearningIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String PERSON = ID.formatted("9000", "01");
    private static final String FRIEND = ID.formatted("9000", "04");
    private static final String HOST = ID.formatted("9000", "05");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String ALL = "/community/learning";
    private static final String OFFICE = "/admin/learning";
    private static final String MINOR = ID.formatted("c000", "77");
    private static final String WORKSHOP = "{\"title\":\"Pan casero\",\"about\":\"Una mañana para aprender\","
            + "\"place\":\"Salón 2\",\"startsAt\":\"2099-01-10T09:00\",\"endsAt\":\"2099-01-10T12:00\","
            + "\"capacity\":1,\"minors\":true}";
    private static final String PUBLISH = "{\"publish\":true,\"version\":1}";
    private static final String TERMS = "\"topic\":\"Aprender Excel\",\"weeks\":4,\"sharesPhone\":true";

    @Autowired
    private ForgetLearningUseCase forget;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE learning.workshop, learning.seat, learning.mentor, learning.mentoring, "
                + "learning.learning_event, learning.total, volunteers.clearance, notices.notice, "
                + "privacy.consent_event, people.personal_data").update();
        jdbc.sql("DELETE FROM family.minor WHERE id = :id::uuid").param("id", MINOR).update();
        jdbc.sql("DELETE FROM people.official_record WHERE id = :id::uuid").param("id", MINOR).update();
    }

    @Test
    void theLastPlaceIsGivenOnceAndTheNextOneComesIn() {
        ready();
        assertThat(send(HttpMethod.POST, HOST, "/me/workshops", WORKSHOP)).hasStatus(HttpStatus.CONFLICT);
        clear();
        done(HttpMethod.POST, HOST, "/me/workshops", WORKSHOP);
        assertThat(body(send(HttpMethod.GET, PERSON, ALL, ""))).doesNotContain("Pan casero");
        final String id = JsonPath.read(body(send(HttpMethod.GET, SECRETARY, OFFICE, "")), "$.workshops[0].id");
        done(HttpMethod.POST, SECRETARY, OFFICE + "/workshops/" + id + "/decision", PUBLISH);

        final String seats = "/me/workshops/" + id + "/seats";
        final List<Integer> answers = Stream.of(PERSON, FRIEND, PERSON, FRIEND, PERSON).parallel().map(each ->
                send(HttpMethod.POST, each, seats, "{}").getResponse().getStatus()).toList();
        assertThat(answers).containsOnly(204, 409).filteredOn(each -> each == 204).hasSize(2);
        done(HttpMethod.POST, PERSON, seats, "{\"minorId\":\"" + MINOR + "\"}");
        assertThat(send(HttpMethod.POST, FRIEND, seats, "{\"minorId\":\"" + MINOR + "\"}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(body(send(HttpMethod.GET, HOST, "/me/workshops/" + id + "/guests", ""))).contains("Sofía")
                .doesNotContain("Inventada");
        assertThat(send(HttpMethod.GET, FRIEND, "/me/workshops/" + id + "/guests", ""))
                .hasStatus(HttpStatus.NOT_FOUND);

        final List<String> order = jdbc.sql("SELECT id::text FROM learning.seat ORDER BY position")
                .query(String.class).list();
        final String first = jdbc.sql("SELECT account_id::text FROM learning.seat WHERE id = :id::uuid")
                .param("id", order.getFirst()).query(String.class).single();
        done(HttpMethod.DELETE, first.endsWith("01") ? PERSON : FRIEND, seats + "/" + order.getFirst(), "");
        assertThat(count("notices.notice WHERE kind = 'WORKSHOP_CHANGED'")).isOne();
        done(HttpMethod.POST, HOST, "/me/workshops/" + id + "/cancel", "{\"reason\":\"Estoy de viaje\",\"version\":2}");
        assertThat(body(send(HttpMethod.GET, PERSON, ALL, ""))).contains("Estoy de viaje");
    }

    @Test
    void theMentorOfAMinorOnlyMeetsTheAdultAndNothingStaysWithoutConsent() {
        ready();
        clear();
        done(HttpMethod.PUT, HOST, "/me/mentor", "{\"areas\":[\"STUDY\",\"WORK\"],\"about\":\"Ayudo con tareas\","
                + "\"places\":1,\"minors\":true}");
        final String host = ID.formatted("a000", "05");
        done(HttpMethod.POST, SECRETARY, OFFICE + "/mentors/" + host + "/decision", PUBLISH);
        done(HttpMethod.POST, PERSON, "/community/mentors/" + host + "/requests",
                "{\"minorId\":\"" + MINOR + "\"," + TERMS + "}");
        final String id = JsonPath.read(body(send(HttpMethod.GET, HOST, ALL, "")), "$.mentorings[0].id");
        done(HttpMethod.POST, HOST, "/me/mentorings/" + id + "/answer", "{" + TERMS + ",\"version\":1}");
        assertThat(body(send(HttpMethod.GET, HOST, ALL, ""))).contains("Marcela", "Sofía", "3000000001");
        assertThat(body(send(HttpMethod.GET, SECRETARY, OFFICE, ""))).contains("Aprender Excel")
                .doesNotContain("Sofía", "3000000001");
        assertThat(send(HttpMethod.GET, FRIEND, OFFICE, "")).hasStatus(HttpStatus.FORBIDDEN);

        jdbc.sql("DELETE FROM volunteers.clearance").update();
        assertThat(body(send(HttpMethod.GET, HOST, ALL, ""))).contains("\"paused\":true")
                .doesNotContain("3000000001");
        assertThat(send(HttpMethod.PUT, PERSON, "/me/privacy/PERSONAL_DATA", "{\"granted\":false,\"policyVersion\":"
                + currentPolicy() + "}")).satisfies(result ->
                assertThat(result.getResponse().getStatus()).isBetween(200, 204));
        assertThat(count("learning.mentoring")).isZero();
        assertThat(count("learning.learning_event WHERE subject_id = '" + id + "'")).isZero();
        done(HttpMethod.DELETE, HOST, "/me/mentor", "");
        assertThat(count("learning.mentor")).isZero();
    }

    @Test
    void afterSixMonthsOnlyQuantitiesStay() {
        final String host = ID.formatted("a000", "05");
        final String person = ID.formatted("a000", "01");
        for (int each = 0; each < 2; each++) {
            jdbc.sql("""
                    WITH w AS (INSERT INTO learning.workshop VALUES (gen_random_uuid(), :host::uuid, 'Pan casero',
                        'Una mañana para aprender', 'Salón 2', '2020-01-10 09:00', '2020-01-10 12:00', 1, false,
                        'PUBLISHED', null, now(), 1) RETURNING id)
                    INSERT INTO learning.seat (id, workshop_id, account_id, signed_at)
                    SELECT gen_random_uuid(), w.id, a::uuid, now() FROM w, unnest(ARRAY[:person, :other]) a""")
                    .param("host", host).param("person", person).param("other", ID.formatted("a000", "04")).update();
            jdbc.sql("INSERT INTO learning.mentoring VALUES (gen_random_uuid(), :host::uuid, :person::uuid, null, "
                            + "'Aprender Excel', 4, 'ENDED', false, false, '2020-01-01', '2020-01-29', "
                            + "'2020-01-29', 3)")
                    .param("host", host).param("person", person).update();
            assertThat(forget.forgetOld()).isEqualTo(2);
        }
        assertThat(jdbc.sql("SELECT kind || ' ' || month || ' ' || amount || ' ' || people FROM learning.total "
                + "ORDER BY kind").query(String.class).list())
                .containsExactly("MENTORING 2020-01-01 2 2", "WORKSHOP 2020-01-01 2 2");
        assertThat(count("learning.workshop") + count("learning.seat") + count("learning.mentoring")).isZero();
    }

    private void ready() {
        for (final String each : List.of("01", "04", "05")) {
            jdbc.sql("INSERT INTO people.personal_data (account_id, birth_date, phone, updated_at) "
                            + "VALUES (:id::uuid, '1990-01-01', :phone, now())")
                    .param("id", ID.formatted("a000", each)).param("phone", "+5730000000" + each).update();
            jdbc.sql("INSERT INTO privacy.consent_event (account_id, purpose, audience, granted, policy_version, "
                            + "origin, actor_id, decided_at) VALUES (:id::uuid, 'PERSONAL_DATA', 'CHURCH_OFFICE', "
                            + "true, :version, 'WEB', :id::uuid, now())")
                    .param("id", ID.formatted("a000", each)).param("version", currentPolicy()).update();
        }
        jdbc.sql("INSERT INTO people.official_record (id, legal_name, birth_date, membership, baptism, version, "
                + "updated_at) VALUES (:id::uuid, 'Sofía Inventada', current_date - 3650, 'NEWCOMER', "
                + "'UNVERIFIED', 1, now())").param("id", MINOR).update();
        jdbc.sql("INSERT INTO family.minor (id, representative_id, kind, status, record_id, policy_version, version, "
                        + "created_at) VALUES (:id::uuid, :adult::uuid, 'PARENT', 'CONFIRMED', :id::uuid, 1, 2, now())")
                .param("id", MINOR).param("adult", ID.formatted("a000", "01")).update();
    }

    private void clear() {
        jdbc.sql("INSERT INTO volunteers.clearance (account_id, risk, basis, valid_until, given_by, given_at) "
                        + "VALUES (:id::uuid, 'MINORS', 'Prueba', current_date + 30, :pastor::uuid, now())")
                .param("id", ID.formatted("a000", "05")).param("pastor", ID.formatted("a000", "10")).update();
    }

    private int count(String what) {
        return jdbc.sql("SELECT count(*) FROM " + what).query(Integer.class).single();
    }

    private void done(HttpMethod method, String who, String path, String body) {
        assertThat(send(method, who, path, body)).hasStatus(HttpStatus.NO_CONTENT);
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
