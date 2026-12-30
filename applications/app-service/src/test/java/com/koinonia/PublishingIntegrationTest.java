package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class PublishingIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-9000-0000000000%s";
    private static final String MEMBER = ID.formatted("01");
    private static final String WELCOME_TEAM = ID.formatted("08");
    private static final String PASTOR = ID.formatted("10");
    private static final String SECRETARY = ID.formatted("11");
    private static final String EVENTS = "/admin/events";
    private static final String WELCOME = "/admin/welcome";
    private static final LocalDate DAY = LocalDate.now().plusDays(3);

    @AfterEach
    void onlyTheSample() {
        jdbc.sql("DELETE FROM events.church_event WHERE id IN (SELECT event_id FROM events.event_change)").update();
        jdbc.sql("DELETE FROM events.event_change").update();
        jdbc.sql("DELETE FROM welcome.draft").update();
        jdbc.sql("DELETE FROM welcome.church_change").update();
        jdbc.sql("DELETE FROM welcome.office_hour").update();
        jdbc.sql("DELETE FROM welcome.office_closure").update();
        jdbc.sql("DELETE FROM welcome.church_text WHERE topic = 'LIVE'").update();
        jdbc.sql("DELETE FROM welcome.content WHERE slug LIKE 'prueba%'").update();
        jdbc.sql("DELETE FROM welcome.content_change").update();
        jdbc.sql("UPDATE welcome.content SET status = 'APPROVED' WHERE slug <> 'borrador'").update();
    }

    @Test
    void theOfficeSaysWhenItAttendsAndAnyoneReadsItAtOnce() throws Exception {
        final String church = "/admin/church";
        final String anyone = "/api/v1/welcome/church";
        assertThat(mvc.get().uri(anyone)).bodyText().contains("desde 1948", "Jóvenes Identidad Impacto",
                "La libertad religiosa", "\"hours\":[]");
        assertThat(send(HttpMethod.PUT, SECRETARY, church + "/office-hours", """
                {"hours":[{"day":"MONDAY","opens":"08:00","closes":"12:00"},
                          {"day":"TUESDAY","opens":"08:00","closes":"12:00"}]}""")).hasStatus(HttpStatus.NO_CONTENT);
        final LocalDate far = LocalDate.now().plusDays(40);
        final String id = read(send(HttpMethod.POST, SECRETARY, church + "/closures",
                "{\"from\":\"" + far + "\",\"to\":\"" + far + "\",\"reason\":\"Vacaciones\"}"), "$.id");
        assertThat(mvc.get().uri(anyone)).bodyJson().extractingPath("$.office.hours[0].days")
                .isEqualTo("Lunes y martes");
        assertThat(mvc.get().uri(anyone)).bodyText().contains("La secretaría no atiende el", "Vacaciones");
        assertThat(send(HttpMethod.PUT, SECRETARY, church + "/closures/" + id,
                "{\"from\":\"" + far + "\",\"to\":\"" + far.plusDays(1) + "\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri(anyone)).bodyText().contains("no atiende del").doesNotContain("Vacaciones");
        assertThat(send(HttpMethod.DELETE, SECRETARY, church + "/closures/" + id, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        final String live = "{\"text\":\"Por YouTube\",\"version\":0}";
        assertThat(send(HttpMethod.PUT, SECRETARY, church + "/texts/LIVE", live)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.PUT, SECRETARY, church + "/texts/LIVE", live)).hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.GET, SECRETARY, church, "")).bodyText().contains("Por YouTube", "08:00");
        assertThat(jdbc.sql("SELECT count(*) FROM welcome.church_change").query(Integer.class).single()).isEqualTo(5);
    }

    @Test
    void aDraftIsOnlySeenByTheOfficeUntilItIsPublished() throws Exception {
        final MvcTestResult made = send(HttpMethod.POST, SECRETARY, EVENTS, event("Vigilia", "COMMUNITY", 1, false));
        assertThat(made).hasStatus(HttpStatus.CREATED);
        final String id = read(made, "$[0].id");
        assertThat(titles(MEMBER, "")).doesNotContain("Vigilia");
        assertThat(send(HttpMethod.GET, SECRETARY, EVENTS, "")).bodyJson().extractingPath("$[?(@.id == '" + id
                + "')].status").asArray().containsExactly("DRAFT");

        assertThat(send(HttpMethod.POST, SECRETARY, EVENTS + "/" + id + "/publication", "{\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(titles(MEMBER, "")).contains("Vigilia");
        assertThat(titles(null, "")).doesNotContain("Vigilia");
        assertThat(send(HttpMethod.POST, PASTOR, EVENTS + "/" + id + "/publication", "{\"version\":1}"))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(jdbc.sql("SELECT count(*) FROM events.event_change WHERE event_id = :id::uuid AND changed_by = "
                + "'0193f000-0000-7000-a000-000000000011'").param("id", id).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void aCancelledEventIsAnnouncedOnlyToWhoKnowsHowToShowIt() throws Exception {
        final String id = read(send(HttpMethod.POST, SECRETARY, EVENTS, event("Vigilia", "PUBLIC", 1, true)),
                "$[0].id");
        assertThat(send(HttpMethod.DELETE, SECRETARY, EVENTS + "/" + id + "?version=2", ""))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, SECRETARY, EVENTS + "/" + id + "/cancellation", "{\"version\":2}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(titles(null, "")).doesNotContain("Vigilia");
        assertThat(mvc.get().uri("/api/v1/events?cancelled=true")).bodyJson()
                .extractingPath("$[?(@.cancelled == true)].title").asArray().containsExactly("Vigilia");
    }

    @Test
    void aWeeklyEventIsWrittenOnceAndChangedOneByOne() throws Exception {
        final MvcTestResult made = send(HttpMethod.POST, SECRETARY, EVENTS, event("Célula", "PUBLIC", 3, true));
        assertThat(JsonPath.<List<String>>read(made.getResponse().getContentAsString(), "$[*].startsAt"))
                .containsExactly(DAY + "T19:00:00", DAY.plusWeeks(1) + "T19:00:00", DAY.plusWeeks(2) + "T19:00:00");
        final String second = read(made, "$[1].id");
        assertThat(send(HttpMethod.PUT, SECRETARY, EVENTS + "/" + second,
                event("Célula especial", "PUBLIC", 1, true).replace("\"weeks\"", "\"version\":2,\"weeks\"")))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(titles(null, "")).contains("Célula", "Célula especial");
        assertThat(send(HttpMethod.POST, SECRETARY, EVENTS, event("Célula", "PUBLIC", 13, true)))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        final String draft = read(send(HttpMethod.POST, SECRETARY, EVENTS, event("Error", "PUBLIC", 1, false)),
                "$[0].id");
        assertThat(send(HttpMethod.DELETE, SECRETARY, EVENTS + "/" + draft + "?version=9", ""))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.DELETE, SECRETARY, EVENTS + "/" + draft + "?version=1", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void theWelcomeTeamWritesAndThePastorApprovesWhatTheyRead() throws Exception {
        final String slug = read(send(HttpMethod.POST, WELCOME_TEAM, WELCOME, text("Prueba: ¿dónde?", 0)), "$.slug");
        assertThat(slug).isEqualTo("prueba-donde");
        assertThat(read(send(HttpMethod.POST, WELCOME_TEAM, WELCOME, text("Prueba dónde", 0)), "$.slug"))
                .isEqualTo("prueba-donde-2");
        assertThat(publicSlugs()).doesNotContain(slug);
        final String publication = WELCOME + "/" + slug + "/publication";
        assertThat(send(HttpMethod.POST, WELCOME_TEAM, publication, "{\"version\":1}"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, WELCOME_TEAM, WELCOME + "/" + slug + "/draft", text("Prueba 2", 1)))
                .hasStatus(HttpStatus.NO_CONTENT);
        // The pastor had read the first one.
        assertThat(send(HttpMethod.POST, PASTOR, publication, "{\"version\":1}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, PASTOR, publication, "{\"version\":2}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(publicSlugs()).endsWith(slug);

        assertThat(send(HttpMethod.PUT, SECRETARY, WELCOME + "/" + slug + "/draft", text("Prueba 3", 0)))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/welcome/contents")).bodyText().contains("Prueba 2")
                .doesNotContain("Prueba 3");
        assertThat(send(HttpMethod.GET, WELCOME_TEAM, WELCOME, "")).bodyJson()
                .extractingPath("$[?(@.slug == '" + slug + "')].draft.writtenBy").asArray().containsExactly("Ximena");
        assertThat(send(HttpMethod.DELETE, SECRETARY, WELCOME + "/" + slug + "/draft?version=1", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send(HttpMethod.PUT, SECRETARY, WELCOME + "/otro/draft", text("Prueba 3", 0)))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void whatIsTakenOutComesBackAsADraftAndTheOrderIsChosen() {
        final List<String> before = publicSlugs();
        assertThat(send(HttpMethod.PUT, PASTOR, WELCOME + "/order", order(before.reversed())))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(publicSlugs()).isEqualTo(before.reversed());
        assertThat(send(HttpMethod.PUT, PASTOR, WELCOME + "/order", order(List.of("horarios"))))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.PUT, PASTOR, WELCOME + "/order", order(before))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(send(HttpMethod.DELETE, PASTOR, WELCOME + "/horarios/publication", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(publicSlugs()).doesNotContain("horarios");
        assertThat(send(HttpMethod.DELETE, PASTOR, WELCOME + "/horarios/publication", ""))
                .hasStatus(HttpStatus.CONFLICT);
        assertThat(send(HttpMethod.POST, PASTOR, WELCOME + "/horarios/publication", "{\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(publicSlugs()).isEqualTo(before);
        assertThat(jdbc.sql("SELECT status FROM welcome.content_change ORDER BY id").query(String.class).list())
                .containsExactly("DRAFT", "APPROVED");
    }

    private List<String> publicSlugs() {
        return JsonPath.read(body(mvc.get().uri("/api/v1/welcome/contents").exchange()), "$[*].slug");
    }

    private List<String> titles(String who, String query) {
        final var request = mvc.get().uri("/api/v1/events" + query);
        return JsonPath.read(body((who == null ? request : request.with(bearer(who))).exchange()), "$[*].title");
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String json) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String event(String title, String audience, int weeks, boolean publish) {
        return """
                {"title":"%s","description":null,"place":"Sede","startsAt":"%sT19:00","endsAt":"%sT21:00",
                 "audience":"%s","weeks":%d,"publish":%s}""".formatted(title, DAY, DAY, audience, weeks, publish);
    }

    private static String text(String title, int version) {
        return "{\"title\":\"%s\",\"summary\":\"Resumen\",\"body\":\"Texto\",\"version\":%d}".formatted(title, version);
    }

    private static String order(List<String> slugs) {
        return "{\"slugs\":[\"" + String.join("\",\"", slugs) + "\"]}";
    }

    private static String read(MvcTestResult result, String path) {
        return JsonPath.read(body(result), path);
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
