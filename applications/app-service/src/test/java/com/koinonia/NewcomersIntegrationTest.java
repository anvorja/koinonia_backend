package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.newcomers.usecase.AccompanyUseCase;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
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

class NewcomersIntegrationTest extends IntegrationTest {
    private static final String SUBJECT = "0193f000-0000-7000-9000-0000000000%s";
    private static final String VISITOR = SUBJECT.formatted("03");
    private static final String WELCOME_TEAM = SUBJECT.formatted("08");
    private static final String PASTOR = SUBJECT.formatted("10");
    private static final String SECRETARY = SUBJECT.formatted("11");
    private static final String OWN = "/me/company";
    private static final String ADMIN = "/admin/newcomers";
    private static final String PHONE = "+573001234567";
    private static final String ASK = "{\"channel\":\"WHATSAPP\",\"phone\":\"300 123 4567\","
            + "\"interests\":[\"KNOW\",\"TAKE_PART\"],\"message\":\"Vengo con mi hija\",\"adult\":true}";

    @Autowired
    private AccompanyUseCase accompany;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE newcomers.welcome, newcomers.welcome_event, notices.notice, privacy.consent_event, "
                + "people.personal_data, access.attempt").update();
    }

    @Test
    void someoneNewIsAccompaniedWithoutAVerifiedAccount() {
        assertThat(send(HttpMethod.PUT, VISITOR, OWN, ASK)).hasStatus(HttpStatus.CONFLICT).bodyText()
                .contains("CONSENT_NEEDED");
        consent(true);
        assertThat(send(HttpMethod.PUT, VISITOR, OWN, ASK)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.PUT, VISITOR, OWN, ASK)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("newcomers.welcome")).isEqualTo(1);
        assertThat(count("notices.notice WHERE kind = 'WELCOME_WAITING'")).isGreaterThanOrEqualTo(3);

        // Who only looks does not read the phone nor the message.
        final String waiting = body(send(HttpMethod.GET, WELCOME_TEAM, ADMIN, ""));
        assertThat(waiting).contains("\"waiting\":true", "\"KNOW\",\"TAKE_PART\"").doesNotContain(PHONE, "mi hija");
        final String id = JsonPath.read(waiting, "$.cases[0].id");
        assertThat(act(WELCOME_TEAM, HttpMethod.PUT, id, "companion", 2)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(act(SECRETARY, HttpMethod.PUT, id, "companion", 2)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(body(send(HttpMethod.GET, WELCOME_TEAM, ADMIN, ""))).contains(PHONE, "mi hija");
        assertThat(body(send(HttpMethod.GET, SECRETARY, ADMIN, ""))).contains("\"cases\":[]");
        assertThat(body(send(HttpMethod.GET, PASTOR, ADMIN, ""))).contains("Camilo").doesNotContain(PHONE);

        assertThat(send(HttpMethod.POST, WELCOME_TEAM, ADMIN + "/" + id + "/contact",
                "{\"nextStep\":\"El domingo a las 9:45\",\"version\":3}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(body(send(HttpMethod.GET, VISITOR, OWN, ""))).contains("Camilo", "9:45", PHONE);
        // Withdrawing the consent forgets everything but who did what.
        consent(false);
        assertThat(count("newcomers.welcome")).isZero();
        assertThat(count("newcomers.welcome_event")).isEqualTo(5);
        assertThat(body(send(HttpMethod.GET, VISITOR, OWN, ""))).contains("\"company\":null");
    }

    @Test
    void aVisitorIsWrittenOnceAndNobodyIsForgotten() {
        final String visitor = "{\"name\":\"Eva Inventada\",\"channel\":\"CALL\",\"phone\":\"3001234567\","
                + "\"allowed\":%s}";
        assertThat(send(HttpMethod.POST, SECRETARY, ADMIN, visitor.formatted("false")))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        final List<Integer> answers = IntStream.range(0, 6).parallel().mapToObj(each ->
                send(HttpMethod.POST, SECRETARY, ADMIN, visitor.formatted("true")).getResponse().getStatus()).toList();
        assertThat(answers).containsOnlyOnce(204).containsOnly(204, 409);

        assertThat(accompany.review()).isZero();
        jdbc.sql("UPDATE newcomers.welcome SET changed_at = now() - interval '3 days'").update();
        assertThat(accompany.review()).isEqualTo(1);
        assertThat(accompany.review()).isZero();
        final String id = JsonPath.read(body(send(HttpMethod.GET, SECRETARY, ADMIN, "")), "$.cases[0].id");
        assertThat(act(SECRETARY, HttpMethod.PUT, id, "companion", 1)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(act(SECRETARY, HttpMethod.POST, id, "release", 2)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(act(PASTOR, HttpMethod.POST, id, "end", 3)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("newcomers.welcome")).isZero();
        assertThat(send(HttpMethod.DELETE, VISITOR, OWN, "")).hasStatus(HttpStatus.NOT_FOUND);
    }

    private MvcTestResult act(String who, HttpMethod method, String id, String action, int version) {
        return send(method, who, ADMIN + "/" + id + "/" + action, "{\"version\":" + version + "}");
    }

    private void consent(boolean granted) {
        assertThat(send(HttpMethod.PUT, VISITOR, "/me/privacy/PERSONAL_DATA",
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
