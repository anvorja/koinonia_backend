package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.prayer.model.gateways.PrayerListRepository;
import com.koinonia.prayer.usecase.ErasePrayersUseCase;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class PrayerIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String MEMBER_ACCOUNT = ID.formatted("a000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String LEADER_ACCOUNT = ID.formatted("a000", "05");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String BOSS = ID.formatted("9000", "13");
    private static final String OWN = "/me/prayers";
    private static final String BOARD = "/community/prayers";
    private static final String QUEUE = "/admin/prayers";

    @Autowired
    private PrayerListRepository lists;
    @Autowired
    private ErasePrayersUseCase erase;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE prayer.prayer, prayer.prayer_event, prayer.saved, prayer.reminder, safety.block, "
                + "notices.notice, privacy.consent_event, people.personal_data").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @Test
    void aPrivateOrPastoralOneNeverReachesTheCommunity() throws Exception {
        assertThat(post(MEMBER, OWN, body("ONLY_ME", false, "Secreto uno"))).hasStatus(HttpStatus.CONFLICT);
        accept(MEMBER, true);
        write(MEMBER, "ONLY_ME", false, "Secreto uno");
        final String pastoral = write(MEMBER, "PASTORS", false, "Secreto dos");
        assertThat(get(LEADER, BOARD)).hasStatusOk().bodyText().doesNotContain("Secreto");
        assertThat(get(BOSS, QUEUE)).hasStatusOk().bodyText().doesNotContain("Secreto");
        assertThat(get(SECRETARY, QUEUE)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(PASTOR, QUEUE)).bodyText().contains("Secreto dos", "Marcela").doesNotContain("Secreto uno");
        assertThat(post(BOSS, QUEUE + "/" + pastoral + "/reception", version(1))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post(PASTOR, QUEUE + "/" + pastoral + "/publication", version(1))).hasStatus(HttpStatus.CONFLICT);
        assertThat(post(PASTOR, QUEUE + "/" + pastoral + "/reception", version(1)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, OWN)).bodyText().contains("RECEIVED", "Secreto uno");
        assertThat(get(LEADER, OWN)).bodyText().isEqualTo("[]");
        assertThat(get(VISITOR, BOARD)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1" + BOARD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(jdbc.sql("SELECT string_agg(body, ' ') FROM notices.notice n, "
                + "LATERAL (SELECT n::text AS body) t").query(String.class).single()).doesNotContain("Secreto");
    }

    @Test
    void anAnonymousOneIsReviewedPublishedSavedAndWithdrawn() throws Exception {
        accept(MEMBER, true);
        final String id = write(MEMBER, "COMMUNITY", true, "Por mi trabajo");
        assertThat(get(LEADER, BOARD)).bodyText().doesNotContain("trabajo");
        assertThat(get(PASTOR, QUEUE)).bodyText().contains("trabajo", "\"author\":null")
                .doesNotContain("Marcela", MEMBER_ACCOUNT);
        assertThat(post(PASTOR, QUEUE + "/" + id + "/publication", version(1))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, BOARD)).bodyText().contains("trabajo", "\"author\":null", "\"saved\":false")
                .doesNotContain("Marcela", MEMBER_ACCOUNT, "count");
        assertThat(request(HttpMethod.PUT, LEADER, BOARD + "/" + id + "/saved", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, BOARD)).bodyText().contains("\"saved\":true");
        assertThat(get(MEMBER, BOARD)).bodyText().contains("\"saved\":false", "\"own\":true");
        assertThat(post(LEADER, BOARD + "/" + id + "/flag", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(PASTOR, QUEUE)).bodyText().contains("\"flagged\":true");

        assertThat(request(HttpMethod.PUT, LEADER, "/me/prayer-reminder", "{\"wanted\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        final LocalDate next = LocalDate.now().plusWeeks(1);
        assertThat(lists.takeForWeek(next, Instant.now())).containsExactly(UUID.fromString(LEADER_ACCOUNT));
        assertThat(lists.takeForWeek(next, Instant.now())).isEmpty();

        assertThat(request(HttpMethod.PUT, LEADER, "/safety/blocks/" + MEMBER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, BOARD)).bodyText().doesNotContain("trabajo");
        assertThat(request(HttpMethod.DELETE, LEADER, OWN + "/" + id, "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(request(HttpMethod.DELETE, MEMBER, OWN + "/" + id, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("prayer.prayer")).isZero();
        assertThat(count("prayer.saved")).isZero();
        assertThat(count("prayer.prayer_event")).isEqualTo(2);
    }

    @Test
    void aReturnedOneSaysWhyAndEditingAsksForAnotherReview() throws Exception {
        accept(MEMBER, true);
        final String id = write(MEMBER, "COMMUNITY", false, "Por mi vecina Rosa");
        assertThat(post(PASTOR, QUEUE + "/" + id + "/return", "{\"reason\":\"Quita el nombre\",\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, OWN)).bodyText().contains("RETURNED", "Quita el nombre");
        final String edited = "{\"audience\":\"COMMUNITY\",\"anonymous\":false,\"text\":\"Por una vecina\","
                + "\"version\":%d}";
        assertThat(request(HttpMethod.PUT, MEMBER, OWN + "/" + id, edited.formatted(1)))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(request(HttpMethod.PUT, MEMBER, OWN + "/" + id, edited.formatted(2)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(PASTOR, QUEUE + "/" + id + "/publication", version(3))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, BOARD)).bodyText().contains("Por una vecina", "Marcela").doesNotContain("Rosa");
        // Who runs the platform reads what is public and may take it away, but never asks for one.
        assertThat(get(BOSS, QUEUE + "/published")).bodyText().contains("Por una vecina");
        assertThat(get(SECRETARY, QUEUE + "/published")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(BOSS, OWN, body("COMMUNITY", false, "Por mi trabajo"))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(BOSS, BOARD)).hasStatus(HttpStatus.FORBIDDEN);
        final String other = write(MEMBER, "COMMUNITY", false, "Algo que no debió salir");
        assertThat(post(PASTOR, QUEUE + "/" + other + "/publication", version(1))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(BOSS, QUEUE + "/" + other + "/return", "{\"reason\":\"Es privado\",\"version\":2}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, BOARD)).bodyText().doesNotContain("no debió salir");
        assertThat(request(HttpMethod.DELETE, MEMBER, OWN + "/" + other, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(MEMBER, OWN + "/" + id + "/renewal", version(4))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(MEMBER, OWN + "/" + id + "/end", version(5))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(LEADER, BOARD)).bodyText().doesNotContain("vecina");
        assertThat(erase.deleteOld()).isZero();
        jdbc.sql("UPDATE prayer.prayer SET changed_at = now() - interval '91 days'").update();
        assertThat(erase.deleteOld()).isOne();
        write(MEMBER, "ONLY_ME", false, "Por mi casa");
        accept(MEMBER, false);
        assertThat(count("prayer.prayer")).isZero();
    }

    private int count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single();
    }

    private void accept(String subject, boolean granted) {
        assertThat(request(HttpMethod.PUT, subject, "/me/privacy/PERSONAL_DATA",
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private String write(String subject, String audience, boolean anonymous, String text)
            throws UnsupportedEncodingException {
        final MvcTestResult written = post(subject, OWN, body(audience, anonymous, text));
        assertThat(written).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(written.getResponse().getContentAsString(), "$.id");
    }

    private static String body(String audience, boolean anonymous, String text) {
        return "{\"audience\":\"%s\",\"anonymous\":%s,\"text\":\"%s\"}".formatted(audience, anonymous, text);
    }

    private static String version(int version) {
        return "{\"version\":" + version + "}";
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
