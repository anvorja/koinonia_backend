package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.trips.usecase.KeepTripsUseCase;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class TripsIntegrationTest extends IntegrationTest {
    private static final String SUBJECT = "0193f000-0000-7000-9000-0000000000%s";
    private static final String MEMBER = SUBJECT.formatted("01");
    private static final String VISITOR = SUBJECT.formatted("03");
    private static final String DRIVER = SUBJECT.formatted("04");
    private static final String PASTOR = SUBJECT.formatted("10");
    private static final String SECRETARY = SUBJECT.formatted("11");
    private static final String BOARD = "/community/trips";
    private static final String LINK = "https://chat.whatsapp.com/ABCDEF123456";
    private static final String YES = "{\"accepted\":true}";
    private static final LocalDate DAY = LocalDate.now().plusDays(3);

    @Autowired
    private KeepTripsUseCase keep;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("DELETE FROM events.church_event WHERE id IN (SELECT event_id FROM events.event_change)").update();
        jdbc.sql("TRUNCATE trips.trip, trips.seat, trips.trip_event, volunteers.clearance, events.event_change, "
                + "volunteers.volunteer_event, notices.notice, privacy.consent_event, people.personal_data, "
                + "access.attempt").update();
    }

    @Test
    void theLastPlaceIsGivenOnlyOnceHoweverManyAnswersArriveAtTheSameTime() throws Exception {
        final String id = publish(event(), 3);
        final List<String> people = List.of("01", "05", "06", "07", "08", "09").stream().map(SUBJECT::formatted)
                .toList();
        people.forEach(each -> {
            ready(each);
            assertThat(ask(each, id, 1)).hasStatus(HttpStatus.NO_CONTENT);
        });
        final List<Integer> answers = new ArrayList<>();
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            final List<Future<Integer>> given = people.stream().map(each -> threads.submit(() ->
                    answer(id, each).getResponse().getStatus())).toList();
            for (final Future<Integer> each : given) {
                answers.add(each.get());
            }
        }
        assertThat(answers).containsOnly(204, 409);
        assertThat(count("trips.seat WHERE status = 'CONFIRMED'")).isEqualTo(3);
    }

    @Test
    void onlyAClearedDriverPublishesAndLosingTheClearanceCancelsTheTrip() {
        final String event = event();
        ready(DRIVER);
        assertThat(send(HttpMethod.GET, VISITOR, BOARD, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.POST, DRIVER, BOARD, trip(event, 3))).hasStatus(HttpStatus.FORBIDDEN);
        final String id = publish(event, 3);
        assertThat(send(HttpMethod.DELETE, PASTOR, "/admin/clearances/" + account(DRIVER) + "/DRIVING", ""))
                .hasStatus2xxSuccessful();
        ready(MEMBER);
        assertThat(ask(MEMBER, id, 1)).hasStatus(HttpStatus.CONFLICT);
        assertThat(keep.review()).isOne();
        assertThat(count("trips.trip WHERE status = 'CANCELLED' AND meeting IS NULL AND phone IS NULL")).isOne();
    }

    @Test
    void whereTheyMeetIsOnlyForWhoIsConfirmedAndIsForgottenAtTheEnd() {
        final String id = publish(event(), 3);
        ready(MEMBER);
        assertThat(board(MEMBER)).doesNotContain("Unicentro", "Renault", "+573", LINK).contains("Meléndez");
        assertThat(ask(MEMBER, id, 2)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(ask(MEMBER, id, 1)).hasStatus(HttpStatus.CONFLICT);
        final String waiting = body(send(HttpMethod.GET, DRIVER, BOARD + "/" + id + "/people", ""));
        assertThat(waiting).contains("Voy con mi hija").doesNotContain("+573119998877");
        assertThat(send(HttpMethod.GET, MEMBER, BOARD + "/" + id + "/people", "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(answer(id, MEMBER)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(board(MEMBER)).contains("Unicentro", "Renault", "+573001234567", LINK);
        assertThat(body(send(HttpMethod.GET, DRIVER, BOARD + "/" + id + "/people", ""))).contains("+573119998877");
        assertThat(send(HttpMethod.PUT, DRIVER, BOARD + "/" + id, trip(null, 1)))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(send(HttpMethod.PUT, DRIVER, BOARD + "/" + id, trip(null, 2))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.POST, DRIVER, BOARD + "/" + id + "/closure", "{\"version\":2}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(board(MEMBER)).contains("CLOSED").doesNotContain("Unicentro", "Renault", "+573", LINK);
        assertThat(count("trips.seat WHERE phone IS NOT NULL OR message IS NOT NULL")).isZero();
        jdbc.sql("UPDATE trips.trip SET changed_at = now() - interval '31 days'").update();
        assertThat(keep.review()).isOne();
        assertThat(count("trips.seat")).isZero();
        assertThat(count("trips.trip_event")).isEqualTo(4);
    }

    @Test
    void takingTheConsentAwayFreesThePlaceAndCancelsTheTrips() {
        final String id = publish(event(), 3);
        ready(MEMBER);
        ask(MEMBER, id, 1);
        answer(id, MEMBER);
        assertThat(send(HttpMethod.DELETE, DRIVER, BOARD + "/" + id + "/people/" + account(MEMBER), ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        consent(MEMBER, false);
        assertThat(count("trips.seat")).isZero();
        ready(SECRETARY);
        ask(SECRETARY, id, 1);
        consent(DRIVER, false);
        assertThat(count("trips.trip WHERE status = 'CANCELLED' AND driver_id IS NULL")).isOne();
        assertThat(board(SECRETARY)).contains("CANCELLED");
        assertThat(send(HttpMethod.DELETE, SECRETARY, BOARD + "/" + id + "/seat", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("trips.seat")).isZero();
    }

    @Test
    void aCancelledEventCancelsItsTrips() {
        final String event = event();
        final String id = publish(event, 3);
        jdbc.sql("UPDATE events.church_event SET status = 'CANCELLED' WHERE id = :id::uuid").param("id", event)
                .update();
        assertThat(keep.review()).isOne();
        assertThat(board(DRIVER)).contains(id, "CANCELLED", "El encuentro se canceló");
        assertThat(send(HttpMethod.POST, DRIVER, BOARD + "/" + id + "/cancellation",
                "{\"reason\":\"Se dañó\",\"version\":2}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, DRIVER, BOARD, trip(event, 2))).hasStatus(HttpStatus.NOT_FOUND);
    }

    private String event() {
        final MvcTestResult made = send(HttpMethod.POST, SECRETARY, "/admin/events", """
                {"title":"Retiro","description":null,"place":"Sede","startsAt":"%sT19:00","endsAt":"%sT21:00",
                 "audience":"PUBLIC","signUp":false,"capacity":null,"weeks":1,"publish":true}"""
                .formatted(DAY, DAY));
        assertThat(made).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(body(made), "$[0].id");
    }

    private String publish(String event, int seats) {
        ready(DRIVER);
        jdbc.sql("""
                INSERT INTO volunteers.clearance (account_id, risk, basis, valid_until, given_by, given_at)
                VALUES (:account::uuid, 'DRIVING', 'Documentos al día', :until, :by::uuid, now())
                """).param("account", account(DRIVER)).param("until", DAY).param("by", account(PASTOR)).update();
        final MvcTestResult made = send(HttpMethod.POST, DRIVER, BOARD, trip(event, seats));
        assertThat(made).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(body(made), "$.id");
    }

    private static String trip(String event, int seats) {
        return """
                {"eventId":%s,"sector":"Meléndez","leavesAt":"%sT18:00","seats":%d,"note":null,
                 "meeting":"Portería de Unicentro","car":"Renault gris","phone":"3001234567","chat":"%s","version":1}"""
                .formatted(event == null ? null : '"' + event + '"', DAY, seats, LINK);
    }

    private MvcTestResult ask(String who, String id, int places) {
        return send(HttpMethod.POST, who, BOARD + "/" + id + "/seat",
                "{\"places\":" + places + ",\"phone\":\"3119998877\",\"message\":\"Voy con mi hija\"}");
    }

    private MvcTestResult answer(String id, String who) {
        return send(HttpMethod.POST, DRIVER, BOARD + "/" + id + "/people/" + account(who) + "/answer", YES);
    }

    private String board(String who) {
        return body(send(HttpMethod.GET, who, BOARD, ""));
    }

    private static String account(String subject) {
        return subject.replace("-9000-", "-a000-");
    }

    private void ready(String who) {
        consent(who, true);
        assertThat(send(HttpMethod.PUT, who, "/me/data", "{\"birthDate\":\"1990-05-14\"}")).hasStatusOk();
    }

    private void consent(String who, boolean granted) {
        assertThat(send(HttpMethod.PUT, who, "/me/privacy/PERSONAL_DATA",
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
