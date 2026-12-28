package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.events.usecase.EraseSignUpsUseCase;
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

class SignUpIntegrationTest extends IntegrationTest {
    private static final String SUBJECT = "0193f000-0000-7000-9000-0000000000%s";
    private static final String MEMBER = SUBJECT.formatted("01");
    private static final String MEMBER_ACCOUNT = MEMBER.replace("-9000-", "-a000-");
    private static final String VISITOR = SUBJECT.formatted("03");
    private static final String SECRETARY = SUBJECT.formatted("11");
    private static final String ADMIN = "/admin/events";
    private static final LocalDate DAY = LocalDate.now().plusDays(3);

    @Autowired
    private EraseSignUpsUseCase erase;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("DELETE FROM events.church_event WHERE id IN (SELECT event_id FROM events.event_change)").update();
        jdbc.sql("TRUNCATE events.event_change, events.sign_up, notices.notice, privacy.consent_event, "
                + "people.personal_data, access.attempt").update();
    }

    @Test
    void theLastPlaceIsGivenOnlyOnceHoweverManyAskAtTheSameTime() throws Exception {
        final String id = publish("PUBLIC", "true", "3");
        final List<String> askers = List.of("01", "04", "05", "06", "07", "08", "09", "10").stream()
                .map(SUBJECT::formatted).toList();
        askers.forEach(this::ready);
        final List<Integer> answers = new ArrayList<>();
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            final List<Future<Integer>> asked = askers.stream()
                    .map(each -> threads.submit(() -> signUp(each, id).getResponse().getStatus())).toList();
            for (final Future<Integer> each : asked) {
                answers.add(each.get());
            }
        }
        assertThat(answers).containsOnly(204, 409);
        assertThat(answers.stream().filter(each -> each == 204)).hasSize(3);
        assertThat(count("events.sign_up")).isEqualTo(3);
        assertThat(agenda(id, "spots")).containsExactly(0);
    }

    @Test
    void someoneSignsUpOnceSeesItAndLeaves() throws Exception {
        final String id = publish("PUBLIC", "true", "3");
        assertThat(mvc.get().uri("/api/v1/events/sign-ups")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(send(HttpMethod.GET, MEMBER, "/events/sign-ups", "")).bodyJson().extractingPath("$.need")
                .isEqualTo("CONSENT");
        assertThat(signUp(MEMBER, id)).hasStatus(HttpStatus.CONFLICT);
        ready(MEMBER);
        ready(VISITOR);
        assertThat(signUp(MEMBER, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(signUp(MEMBER, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(signUp(VISITOR, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(agenda(id, "spots")).containsExactly(1);
        assertThat(send(HttpMethod.GET, MEMBER, "/events/sign-ups", "")).bodyText().contains(id, "\"need\":null");
        assertThat(body(mvc.get().uri("/api/v1/events").exchange())).doesNotContain("Marcela", MEMBER_ACCOUNT);

        assertThat(send(HttpMethod.DELETE, VISITOR, "/events/" + id + "/sign-up", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(agenda(id, "spots")).containsExactly(2);
        // Withdrawing the consent gives the place back.
        consent(MEMBER, false);
        assertThat(count("events.sign_up")).isZero();

        final String internal = publish("COMMUNITY", "true", "null");
        assertThat(signUp(VISITOR, internal)).hasStatus(HttpStatus.NOT_FOUND);
        final String plain = publish("PUBLIC", "false", "null");
        assertThat(signUp(VISITOR, plain)).hasStatus(HttpStatus.CONFLICT);
        assertThat(agenda(plain, "open")).containsExactly(false);
    }

    @Test
    void theOfficeReceivesPeopleWithTheListAndItIsErasedLater() throws Exception {
        final String id = publish("PUBLIC", "true", "null");
        ready(MEMBER);
        assertThat(signUp(MEMBER, id)).hasStatus(HttpStatus.NO_CONTENT);
        final String guests = ADMIN + "/" + id + "/sign-ups";
        assertThat(send(HttpMethod.GET, SECRETARY, guests, "")).bodyText().contains("Marcela", "\"came\":null");
        assertThat(send(HttpMethod.GET, MEMBER, guests, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, SECRETARY, guests + "/" + MEMBER_ACCOUNT, "{\"came\":true}"))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, SECRETARY, ADMIN + "/" + id + "/cancellation", "{\"version\":2}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("notices.notice WHERE kind = 'EVENT_CHANGED'")).isOne();
        assertThat(send(HttpMethod.POST, SECRETARY, ADMIN + "/" + id + "/publication", "{\"version\":3}"))
                .hasStatus(HttpStatus.NO_CONTENT);

        // The event is over, and the office still finds it to write down who came.
        ended(id, 1);
        assertThat(send(HttpMethod.PUT, SECRETARY, guests + "/" + MEMBER_ACCOUNT, "{\"came\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.GET, SECRETARY, guests, "")).bodyText().contains("\"came\":true");
        assertThat(send(HttpMethod.GET, SECRETARY, ADMIN, "")).bodyText().contains(id, "\"signedUp\":1");
        assertThat(erase.deleteOld()).isZero();
        ended(id, 31);
        assertThat(erase.deleteOld()).isOne();
        assertThat(send(HttpMethod.GET, SECRETARY, ADMIN, "")).bodyText().doesNotContain(id);
    }

    private void ended(String id, int daysAgo) {
        jdbc.sql("UPDATE events.church_event SET ends_at = now() - make_interval(days => :days), "
                        + "starts_at = now() - make_interval(days => :days, hours => 2) WHERE id = :id::uuid")
                .param("days", daysAgo).param("id", id).update();
    }

    private String publish(String audience, String signUp, String capacity) {
        final MvcTestResult made = send(HttpMethod.POST, SECRETARY, ADMIN, """
                {"title":"Retiro","description":null,"place":"Sede","startsAt":"%sT19:00","endsAt":"%sT21:00",
                 "audience":"%s","signUp":%s,"capacity":%s,"weeks":1,"publish":true}"""
                .formatted(DAY, DAY, audience, signUp, capacity));
        assertThat(made).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(body(made), "$[0].id");
    }

    private List<Object> agenda(String id, String field) {
        return JsonPath.read(body(mvc.get().uri("/api/v1/events").exchange()), "$[?(@.id == '" + id + "')]." + field);
    }

    private MvcTestResult signUp(String who, String id) {
        return send(HttpMethod.PUT, who, "/events/" + id + "/sign-up", "");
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
