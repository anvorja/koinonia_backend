package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.volunteers.usecase.EraseServiceUseCase;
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

class VolunteersIntegrationTest extends IntegrationTest {
    private static final String SUBJECT = "0193f000-0000-7000-9000-0000000000%s";
    private static final String MEMBER = SUBJECT.formatted("01");
    private static final String MEMBER_ACCOUNT = MEMBER.replace("-9000-", "-a000-");
    private static final String VISITOR = SUBJECT.formatted("03");
    private static final String LEADER = SUBJECT.formatted("07");
    private static final String PASTOR = SUBJECT.formatted("10");
    private static final String MINISTRY = "0193f000-0000-7000-c000-000000000003";
    private static final String BOARD = "/community/services";
    private static final String ADMIN = "/admin/services";
    private static final String LINK = "https://chat.whatsapp.com/ABCDEF123456";
    private static final String YES = "{\"accepted\":true}";

    @Autowired
    private EraseServiceUseCase erase;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE volunteers.opportunity, volunteers.candidacy, volunteers.clearance, "
                + "volunteers.volunteer_event, notices.notice, privacy.consent_event, people.personal_data, "
                + "access.attempt").update();
    }

    @Test
    void theLastPlaceIsGivenOnlyOnceHoweverManyAnswersArriveAtTheSameTime() throws Exception {
        final String id = publish("NONE", 2);
        final List<String> people = List.of("01", "04", "05", "06", "08", "09").stream().map(SUBJECT::formatted)
                .toList();
        people.forEach(each -> {
            ready(each);
            assertThat(offer(each, id)).hasStatus(HttpStatus.NO_CONTENT);
        });
        final List<Integer> answers = new ArrayList<>();
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            final List<Future<Integer>> given = people.stream().map(each -> threads.submit(() ->
                    answer(id, each.replace("-9000-", "-a000-"), YES).getResponse().getStatus())).toList();
            for (final Future<Integer> each : given) {
                answers.add(each.get());
            }
        }
        assertThat(answers).containsOnly(204, 409);
        assertThat(count("volunteers.candidacy WHERE status = 'ASSIGNED'")).isEqualTo(2);
    }

    @Test
    void aDelicateTaskNeedsAClearanceAndLosingItEndsTheTask() {
        final String id = publish("MINORS", 3);
        ready(MEMBER);
        assertThat(send(HttpMethod.GET, VISITOR, BOARD, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(offer(MEMBER, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, MEMBER, BOARD, ""))).contains("\"status\":\"ASKED\"")
                .doesNotContain("chat.whatsapp.com");
        assertThat(answer(id, MEMBER_ACCOUNT, YES)).hasStatus(HttpStatus.CONFLICT).bodyText().contains("NOT_CLEARED");
        assertThat(count("notices.notice WHERE kind = 'CLEARANCE_WAITING'")).isPositive();

        final String code = MEMBER_ACCOUNT.substring(28);
        assertThat(send(HttpMethod.GET, PASTOR, "/admin/clearances", "")).bodyText().contains(code, "Alabanza");
        final String clearance = "{\"code\":\"%s\",\"risk\":\"MINORS\",\"basis\":\"Entrevista hecha\",\"until\":\"%s\"}"
                .formatted(code, LocalDate.now().plusMonths(6));
        assertThat(send(HttpMethod.POST, LEADER, "/admin/clearances", clearance)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.POST, PASTOR, "/admin/clearances", clearance)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.POST, PASTOR, "/admin/clearances", clearance)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(answer(id, MEMBER_ACCOUNT, YES)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, MEMBER, BOARD, ""))).contains(LINK, "\"cleared\":true");
        assertThat(body(send(HttpMethod.GET, LEADER, ADMIN + "/" + id + "/people", "")))
                .contains("Marcela", "\"cleared\":true").doesNotContain("Entrevista");

        assertThat(send(HttpMethod.DELETE, PASTOR, "/admin/clearances/" + MEMBER_ACCOUNT + "/MINORS", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, MEMBER, BOARD, ""))).doesNotContain(LINK);
        assertThat(count("volunteers.volunteer_event WHERE kind IN ('CLEARED', 'DISMISSED', 'CLEARANCE_REVOKED')"))
                .isEqualTo(4);
        // Withdrawing the consent forgets the rest.
        consent(MEMBER, false);
        assertThat(count("volunteers.candidacy")).isZero();
    }

    @Test
    void aServiceIsChangedEndedAndForgotten() {
        final String id = publish("NONE", 3);
        ready(MEMBER);
        assertThat(offer(MEMBER, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.DELETE, MEMBER, BOARD + "/" + id + "/candidacy", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("volunteers.candidacy")).isZero();
        assertThat(offer(MEMBER, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(answer(id, MEMBER_ACCOUNT, YES)).hasStatus(HttpStatus.NO_CONTENT);
        final String changed = service("MONEY", 5);
        assertThat(send(HttpMethod.PUT, LEADER, ADMIN + "/" + id, changed)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.PUT, LEADER, ADMIN + "/" + id, changed)).hasStatus(HttpStatus.CONFLICT);
        assertThat(body(send(HttpMethod.GET, LEADER, ADMIN, ""))).contains("\"risk\":\"NONE\"", "\"capacity\":5",
                "\"assigned\":1");
        assertThat(send(HttpMethod.DELETE, LEADER, ADMIN + "/" + id + "/people/" + MEMBER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.POST, LEADER, ADMIN + "/" + id + "/cancellation",
                "{\"reason\":\"Se aplazó\",\"version\":2}")).hasStatus(HttpStatus.NO_CONTENT);
        final String other = publish("NONE", 1);
        assertThat(send(HttpMethod.POST, PASTOR, ADMIN + "/" + other + "/closure", "{\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(erase.deleteOld()).isZero();
        jdbc.sql("UPDATE volunteers.opportunity SET changed_at = now() - interval '91 days'").update();
        assertThat(erase.deleteOld()).isEqualTo(2);
        assertThat(count("volunteers.volunteer_event")).isEqualTo(7);
    }

    private String publish(String risk, int capacity) {
        final MvcTestResult made = send(HttpMethod.POST, LEADER, ADMIN, service(risk, capacity));
        assertThat(made).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(body(made), "$.id");
    }

    private static String service(String risk, int capacity) {
        return """
                {"ministryId":"%s","risk":"%s","title":"Coro infantil","tasks":"Acompañar los ensayos",
                 "needs":null,"schedule":"Sábados a las 3 p. m.","place":"Sede","capacity":%d,"until":"%s",
                 "chat":"%s","version":1}"""
                .formatted(MINISTRY, risk, capacity, LocalDate.now().plusDays(20), LINK);
    }

    private MvcTestResult offer(String who, String id) {
        return send(HttpMethod.POST, who, BOARD + "/" + id + "/candidacy", "{\"message\":\"Hola\"}");
    }

    private MvcTestResult answer(String id, String account, String json) {
        return send(HttpMethod.POST, LEADER, ADMIN + "/" + id + "/people/" + account + "/answer", json);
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
