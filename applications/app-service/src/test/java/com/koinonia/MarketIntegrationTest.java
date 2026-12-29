package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.market.usecase.ForgetMarketUseCase;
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

/** AT-18, businesses and jobs: reviewed by the office, and with applications that only who published the job reads. */
class MarketIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String PERSON = ID.formatted("9000", "01");
    private static final String FRIEND = ID.formatted("9000", "04");
    private static final String OWNER = ID.formatted("9000", "05");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String ALL = "/community/market";
    private static final String OFFICE = "/admin/market";
    private static final String JOB = "{\"kind\":\"JOB\",\"title\":\"Auxiliar de bodega\",\"about\":\"Recibir y "
            + "ordenar\",\"neighborhood\":\"Centro\",\"employer\":\"Ferretería Luz\",\"schedule\":\"Lunes a viernes\","
            + "\"contract\":\"FIXED_TERM\",\"pay\":\"Salario mínimo\"}";
    private static final String BUSINESS = "{\"kind\":\"BUSINESS\",\"title\":\"Tortas de Ana\",\"about\":\"Tortas por "
            + "encargo\",\"neighborhood\":\"San Fernando\",\"paid\":true,\"contact\":\"En el patio, los domingos\"";
    private static final String PUBLISH = "{\"publish\":true,\"version\":1}";
    private static final String APPLICATION = "{\"message\":\"Tengo dos años de experiencia\",\"sharesPhone\":true}";

    @Autowired
    private ForgetMarketUseCase forget;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE market.ad, market.application, market.ad_event, notices.notice, privacy.consent_event, "
                + "people.personal_data").update();
    }

    @Test
    void theApplicationIsReadOnlyByWhoPublishedTheJob() {
        assertThat(send(HttpMethod.POST, OWNER, "/me/ads", JOB)).hasStatus(HttpStatus.CONFLICT);
        ready();
        done(HttpMethod.POST, OWNER, "/me/ads", JOB);
        assertThat(body(send(HttpMethod.GET, PERSON, ALL, ""))).doesNotContain("Auxiliar");
        final String id = publishFirst();
        final String path = "/community/jobs/" + id + "/applications";
        final List<Integer> answers = Stream.of(PERSON, PERSON, PERSON, PERSON).parallel()
                .map(each -> send(HttpMethod.POST, each, path, APPLICATION).getResponse().getStatus()).toList();
        assertThat(answers).containsOnly(204, 409).filteredOn(each -> each == 204).hasSize(1);

        final String received = body(send(HttpMethod.GET, OWNER, "/me/ads/" + id + "/applications", ""));
        assertThat(received).contains("Marcela", "3000000001", "experiencia");
        for (final String other : List.of(FRIEND, SECRETARY)) {
            assertThat(send(HttpMethod.GET, other, "/me/ads/" + id + "/applications", ""))
                    .satisfies(each -> assertThat(each.getResponse().getStatus()).isIn(404, 409));
        }
        assertThat(body(send(HttpMethod.GET, SECRETARY, OFFICE, ""))).contains("\"applications\":1")
                .doesNotContain("Marcela", "experiencia");
        assertThat(send(HttpMethod.GET, FRIEND, OFFICE, "")).hasStatus(HttpStatus.FORBIDDEN);

        final String application = JsonPath.read(received, "$[0].id");
        done(HttpMethod.POST, OWNER, "/me/received-applications/" + application + "/answer",
                "{\"chosen\":false,\"reply\":\"Ya escogimos a otra persona\"}");
        assertThat(body(send(HttpMethod.GET, OWNER, "/me/ads/" + id + "/applications", "")))
                .doesNotContain("3000000001");
        assertThat(body(send(HttpMethod.GET, PERSON, ALL, ""))).contains("Ya escogimos a otra persona");
        done(HttpMethod.POST, OWNER, "/me/ads/" + id + "/close", "{\"version\":2}");
        assertThat(body(send(HttpMethod.GET, FRIEND, ALL, ""))).doesNotContain("Auxiliar");
        jdbc.sql("UPDATE market.ad SET closed_at = now() - interval '31 days'").update();
        assertThat(forget.forgetOld()).isOne();
        assertThat(count("market.application") + count("market.ad_event")).isZero();
    }

    @Test
    void aBusinessThatNobodyConfirmsStopsBeingShown() {
        ready();
        done(HttpMethod.POST, OWNER, "/me/ads", BUSINESS + "}");
        final String id = publishFirst();
        assertThat(body(send(HttpMethod.GET, PERSON, ALL, ""))).contains("Tortas de Ana", "En el patio");
        assertThat(forget.remind()).isZero();
        jdbc.sql("UPDATE market.ad SET last_day = current_date - 2").update();
        assertThat(forget.remind()).isOne();
        assertThat(forget.remind()).isZero();
        assertThat(body(send(HttpMethod.GET, PERSON, ALL, ""))).doesNotContain("Tortas de Ana");
        done(HttpMethod.POST, OWNER, "/me/ads/" + id + "/confirm", "{\"version\":2}");
        assertThat(body(send(HttpMethod.GET, PERSON, ALL, ""))).contains("Tortas de Ana");
        assertThat(count("market.ad WHERE warned")).isZero();
        done(HttpMethod.PUT, OWNER, "/me/ads/" + id, BUSINESS + ",\"version\":3}");
        assertThat(count("market.ad WHERE status = 'WAITING' AND last_day IS NULL")).isOne();
        assertThat(send(HttpMethod.PUT, PERSON, "/me/privacy/PERSONAL_DATA", "{\"granted\":false,\"policyVersion\":"
                + currentPolicy() + "}")).hasStatus2xxSuccessful();
        assertThat(send(HttpMethod.PUT, OWNER, "/me/privacy/PERSONAL_DATA", "{\"granted\":false,\"policyVersion\":"
                + currentPolicy() + "}")).hasStatus2xxSuccessful();
        assertThat(count("market.ad")).isZero();
    }

    private String publishFirst() {
        final String id = JsonPath.read(body(send(HttpMethod.GET, SECRETARY, OFFICE, "")), "$[0].ad.id");
        done(HttpMethod.POST, SECRETARY, OFFICE + "/ads/" + id + "/decision", PUBLISH);
        return id;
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
