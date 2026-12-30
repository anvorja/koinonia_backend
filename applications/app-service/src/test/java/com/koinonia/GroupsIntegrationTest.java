package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.groups.usecase.EraseGroupsUseCase;
import java.io.UnsupportedEncodingException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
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

class GroupsIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String MEMBER = ID.formatted("9000", "01");
    private static final String MEMBER_ACCOUNT = ID.formatted("a000", "01");
    private static final String VISITOR = ID.formatted("9000", "03");
    /** Leads another group, which says nothing about this one. */
    private static final String LEADER = ID.formatted("9000", "05");
    private static final String WELCOMER = ID.formatted("9000", "08");
    private static final String WELCOMER_ACCOUNT = ID.formatted("a000", "08");
    private static final String CARER = ID.formatted("9000", "09");
    private static final String CARER_ACCOUNT = ID.formatted("a000", "09");
    private static final String PASTOR = ID.formatted("9000", "10");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String SUPER = ID.formatted("9000", "13");
    private static final String BOARD = "/community/groups";
    private static final String QUEUE = "/admin/groups";
    private static final String PLACE = "Calle falsa 123";

    @Autowired
    private EraseGroupsUseCase erase;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE planner.home_call, nearby.home, groups.interest, groups.home_offer, "
                + "groups.home_offer_event, "
                + "groups.church_group, "
                + "groups.membership, groups.group_event, groups.meeting, "
                + "groups.attendance, prayer.prayer, prayer.prayer_event, prayer.saved, safety.block, notices.notice, "
                + "privacy.consent_event, people.personal_data").update();
        jdbc.sql("DELETE FROM access.role_assignment WHERE granted_by IS NOT NULL").update();
        jdbc.sql("DELETE FROM access.scope WHERE created_by IS NOT NULL").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    /** AT-07 of the SRS. */
    @Test
    void oneIsProposedApprovedAndJoinedAndOnlyThoseInsideKnowWhereItMeets() throws Exception {
        assertThat(post(MEMBER, "/groups/proposals", proposal("Grupo Prueba", "", PLACE)))
                .hasStatus(HttpStatus.CONFLICT);
        for (final String each : new String[] {MEMBER, LEADER, WELCOMER, CARER}) {
            ready(each);
        }
        final String id = propose(MEMBER, "Grupo Prueba", "", PLACE);
        assertThat(get(LEADER, BOARD)).hasStatusOk().bodyText().doesNotContain("Prueba");
        assertThat(get(VISITOR, BOARD)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1" + BOARD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get(SECRETARY, QUEUE)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(post(LEADER, QUEUE + "/" + id + "/approval", version(1))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(PASTOR, QUEUE)).bodyText().contains("Grupo Prueba", "Marcela", PLACE, "\"time\":\"19:30\"");
        assertThat(post(PASTOR, QUEUE + "/" + id + "/approval", version(1))).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(get(LEADER, BOARD)).bodyText().contains("Grupo Prueba", "Marcela", "\"spots\":2")
                .doesNotContain("falsa", MEMBER_ACCOUNT);
        for (final String each : new String[] {LEADER, WELCOMER, CARER}) {
            assertThat(post(each, BOARD + "/" + id + "/membership", "{\"message\":\"Hola\"}"))
                    .hasStatus(HttpStatus.NO_CONTENT);
            assertThat(get(each, "/me/groups")).bodyText().contains("ASKED", "\"place\":null")
                    .doesNotContain("falsa");
        }
        // The leader of another group is nobody here.
        assertThat(get(LEADER, "/groups/" + id + "/members")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(PASTOR, "/groups/" + id + "/members")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(MEMBER, "/groups/" + id + "/members")).bodyText().contains("Camilo", "Gloria", "Hola");
        assertThat(answer(id, WELCOMER_ACCOUNT, true)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(answer(id, CARER_ACCOUNT, true)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(answer(id, ID.formatted("a000", "05"), true)).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(WELCOMER, "/me/groups")).bodyText().contains(PLACE, "\"status\":\"IN\"");
        assertThat(get(LEADER, "/me/groups")).bodyText().doesNotContain("falsa");

        assertThat(request(HttpMethod.DELETE, WELCOMER, BOARD + "/" + id + "/membership", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(WELCOMER, "/me/groups")).bodyText().isEqualTo("[]");
        assertThat(request(HttpMethod.DELETE, MEMBER, "/groups/" + id + "/members/" + CARER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(CARER, "/me/groups")).bodyText().doesNotContain("falsa");
        assertThat(jdbc.sql("SELECT string_agg(n::text, ' ') FROM notices.notice n").query(String.class).single())
                .doesNotContain("falsa", "Prueba");
        assertThat(count("groups.group_event")).isEqualTo(4);
    }

    @Test
    void theHostAgreesAndTakesTheAddressBack() throws Exception {
        ready(MEMBER);
        ready(CARER);
        final String code = CARER_ACCOUNT.substring(CARER_ACCOUNT.length() - 8).toUpperCase();
        final String id = propose(MEMBER, "Grupo Prueba", code, "");
        assertThat(post(PASTOR, QUEUE + "/" + id + "/approval", version(1))).hasStatus(HttpStatus.CONFLICT);
        assertThat(request(HttpMethod.PUT, MEMBER, "/groups/" + id + "/hosting", "{\"place\":\"Calle falsa 1\"}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(request(HttpMethod.PUT, CARER, "/groups/" + id + "/hosting", "{\"place\":\"" + PLACE + "\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, "/me/groups")).bodyText().contains("Gloria", "\"place\":null");
        assertThat(post(PASTOR, QUEUE + "/" + id + "/approval", version(2))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, "/me/groups")).bodyText().contains(PLACE);

        // Withdrawing the consent takes the address with it, and the group goes on.
        consent(CARER, false);
        assertThat(count("groups.church_group WHERE place IS NULL AND host_id IS NULL")).isOne();
        assertThat(request(HttpMethod.PUT, MEMBER, "/groups/" + id + "/home",
                "{\"place\":\"" + PLACE + "\",\"version\":4}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(request(HttpMethod.PUT, MEMBER, "/groups/" + id,
                proposal("Otro", "", "").replace("\"version\":0", "\"version\":5"))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, BOARD)).bodyText().contains("Grupo Prueba").doesNotContain("Otro");

        assertThat(erase.deleteOld()).isZero();
        assertThat(request(HttpMethod.DELETE, SECRETARY, "/admin/scopes/" + id, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, "/me/groups")).bodyText().isEqualTo("[]");
        assertThat(erase.deleteOld()).isOne();
        assertThat(count("groups.church_group")).isZero();
    }

    @Test
    void whatIsReturnedOrRejectedSaysWhyAndABlockHidesTheGroup() throws Exception {
        ready(MEMBER);
        ready(CARER);
        final String returned = propose(MEMBER, "Grupo Prueba", "", PLACE);
        assertThat(post(PASTOR, QUEUE + "/" + returned + "/return", "{\"reason\":\"Cambia la hora\",\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, "/me/groups")).bodyText().contains("RETURNED", "Cambia la hora");
        assertThat(request(HttpMethod.DELETE, MEMBER, "/groups/" + returned, "")).hasStatus(HttpStatus.NO_CONTENT);
        final String rejected = propose(MEMBER, "Grupo Prueba", "", PLACE);
        assertThat(post(PASTOR, QUEUE + "/" + rejected + "/rejection", "{\"reason\":\"Ya hay uno\",\"version\":1}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        final String taken = propose(MEMBER, "grupo norte", "", PLACE);
        assertThat(post(PASTOR, QUEUE + "/" + taken + "/approval", version(1))).hasStatus(HttpStatus.CONFLICT)
                .bodyText().contains("SCOPE_NAME_TAKEN");
        final String official = propose(MEMBER, "Grupo Prueba", "", PLACE);
        assertThat(post(PASTOR, QUEUE + "/" + official + "/approval", version(1))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(CARER, BOARD)).bodyText().contains("Grupo Prueba");
        assertThat(request(HttpMethod.PUT, CARER, "/safety/blocks/" + MEMBER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(CARER, BOARD)).bodyText().doesNotContain("Grupo Prueba");
        assertThat(post(CARER, BOARD + "/" + official + "/membership", "{}")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void theLeaderPlansAndOnlyTheirPeopleReadIt() throws Exception {
        final String id = groupWithTwo();
        final LocalDate next = LocalDate.now(ZoneId.of("America/Bogota"))
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.THURSDAY));
        final String meeting = "/groups/" + id + "/meetings/" + next;
        assertThat(get(LEADER, "/groups/" + id + "/meetings")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(WELCOMER, "/groups/" + id + "/meetings")).bodyText().contains("\"day\":\"" + next + "\"",
                "\"time\":\"19:30\"", "\"replies\":null", "\"member\":true");
        assertThat(request(HttpMethod.PUT, WELCOMER, meeting + "/attendance", "{\"going\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, "/groups/" + id + "/meetings")).bodyText().contains("{\"going\":[\"Camilo");
        assertThat(get(CARER, "/groups/" + id + "/meetings")).bodyText().doesNotContain("Camilo");
        assertThat(request(HttpMethod.PUT, WELCOMER, meeting, "{\"cancelled\":true}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(request(HttpMethod.PUT, MEMBER, meeting,
                "{\"time\":\"18:00\",\"topic\":\"Salmo 23\",\"cancelled\":false}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(CARER, "/groups/" + id + "/meetings")).bodyText().contains("18:00", "Salmo 23");
        assertThat(request(HttpMethod.DELETE, WELCOMER, meeting + "/attendance", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("groups.attendance")).isZero();
        for (final String each : new String[] {WELCOMER, CARER}) {
            assertThat(request(HttpMethod.PUT, each, meeting + "/attendance", "{\"going\":false}"))
                    .hasStatus(HttpStatus.NO_CONTENT);
        }
        // Leaving, or being taken out, takes the answers away.
        assertThat(request(HttpMethod.DELETE, WELCOMER, BOARD + "/" + id + "/membership", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(request(HttpMethod.DELETE, MEMBER, "/groups/" + id + "/members/" + CARER_ACCOUNT, ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("groups.attendance")).isZero();
        assertThat(request(HttpMethod.PUT, MEMBER, meeting, "{\"cancelled\":true}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(request(HttpMethod.PUT, MEMBER, "/groups/" + id + "/meetings/nunca", "{\"cancelled\":true}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        jdbc.sql("UPDATE groups.meeting SET day = day - 30").update();
        assertThat(erase.deleteOld()).isOne();
    }

    @Test
    void theChurchPausesAGroupAndChangesWhoLeadsIt() throws Exception {
        final String id = groupWithTwo();
        final String official = QUEUE + "/" + id;
        assertThat(get(PASTOR, QUEUE + "/official")).bodyText().contains("Grupo Prueba", "\"people\":2", "Marcela")
                .doesNotContain("falsa", "Camilo");
        assertThat(post(PASTOR, official + "/pause", "{\"reason\":\"Falta alguien\",\"version\":2}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(WELCOMER, BOARD)).bodyText().doesNotContain("Grupo Prueba");
        assertThat(get(WELCOMER, "/me/groups")).bodyText().contains("\"paused\":true", "\"pausedWhy\":null")
                .doesNotContain("falsa", "Falta alguien");
        assertThat(get(MEMBER, "/me/groups")).bodyText().contains("Falta alguien");
        assertThat(post(PASTOR, official + "/resumption", version(3))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(WELCOMER, "/me/groups")).bodyText().contains(PLACE);

        final String code = CARER_ACCOUNT.substring(CARER_ACCOUNT.length() - 8).toUpperCase();
        assertThat(request(HttpMethod.PUT, PASTOR, official + "/leader", "{\"code\":\"" + code + "\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, "/groups/" + id + "/members")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(CARER, "/groups/" + id + "/members")).bodyText().contains("Camilo").doesNotContain("Gloria");
        assertThat(get(LEADER, BOARD)).bodyText().contains("Gloria").doesNotContain("Marcela");
        assertThat(count("groups.group_event WHERE kind IN ('PAUSED', 'RESUMED', 'LEADER_CHANGED')")).isEqualTo(3);
    }

    @Test
    void aPrayerForTheGroupStaysInTheGroup() throws Exception {
        final String id = groupWithTwo();
        final String prayer = "{\"audience\":\"GROUP\",\"groupId\":\"" + id
                + "\",\"anonymous\":false,\"text\":\"Por mi secreto\"}";
        assertThat(post(LEADER, "/me/prayers", prayer)).hasStatus(HttpStatus.CONFLICT);
        assertThat(get(LEADER, "/me/prayer-groups")).bodyText().doesNotContain(id);
        assertThat(get(WELCOMER, "/me/prayer-groups")).bodyText().contains(id, "Grupo Prueba");
        final MvcTestResult written = post(WELCOMER, "/me/prayers", prayer);
        assertThat(written).hasStatus(HttpStatus.CREATED);
        final String board = "/community/prayers";
        assertThat(get(CARER, board)).bodyText().contains("secreto", "\"group\":\"Grupo Prueba\"");
        assertThat(get(MEMBER, board)).bodyText().contains("secreto");
        assertThat(get(LEADER, board)).bodyText().doesNotContain("secreto");
        assertThat(get(PASTOR, board)).bodyText().doesNotContain("secreto");
        assertThat(get(PASTOR, "/admin/prayers")).bodyText().doesNotContain("secreto");
        final String prayerId = JsonPath.read(written.getResponse().getContentAsString(), "$.id");
        assertThat(post(CARER, board + "/" + prayerId + "/flag", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(PASTOR, "/admin/prayers")).bodyText().contains("secreto");
        assertThat(request(HttpMethod.DELETE, WELCOMER, BOARD + "/" + id + "/membership", ""))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(CARER, board)).bodyText().doesNotContain("secreto");
    }

    /** Led by the member in their own home, with the welcomer and the carer in it. */
    private String groupWithTwo() throws Exception {
        for (final String each : new String[] {MEMBER, LEADER, WELCOMER, CARER}) {
            ready(each);
        }
        final String id = propose(MEMBER, "Grupo Prueba", "", PLACE);
        assertThat(post(PASTOR, QUEUE + "/" + id + "/approval", version(1))).hasStatus(HttpStatus.NO_CONTENT);
        for (final String each : new String[] {WELCOMER, CARER}) {
            assertThat(post(each, BOARD + "/" + id + "/membership", "{}")).hasStatus(HttpStatus.NO_CONTENT);
        }
        assertThat(answer(id, WELCOMER_ACCOUNT, true)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(answer(id, CARER_ACCOUNT, true)).hasStatus(HttpStatus.NO_CONTENT);
        return id;
    }

    @Test
    void aHomeIsOfferedWithoutItsAddressAndForgottenWithTheConsent() throws Exception {
        final String offer = "/me/home-offer";
        final String desk = "/admin/home-offers";
        assertThat(get(VISITOR, offer)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(request(HttpMethod.PUT, MEMBER, offer, home("null", true))).hasStatus(HttpStatus.CONFLICT);
        ready(MEMBER);
        assertThat(request(HttpMethod.PUT, MEMBER, "/me/data",
                "{\"birthDate\":\"1990-05-14\",\"neighborhood\":\"san antonio\"}")).hasStatusOk();
        assertThat(get(MEMBER, offer)).bodyText().contains("\"offer\":null", "San Antonio");
        assertThat(request(HttpMethod.PUT, MEMBER, offer, home("null", false))).hasStatus(422);
        assertThat(request(HttpMethod.PUT, MEMBER, offer, home("null", true))).hasStatusOk().bodyText()
                .contains("[\"TUESDAY\",\"FRIDAY\"]", "\"from\":\"18:00\"", "WAITING");
        assertThat(get(SECRETARY, desk)).hasStatus(HttpStatus.FORBIDDEN);
        final MvcTestResult board = get(PASTOR, desk);
        assertThat(board).bodyText().contains("Marcela", "San Antonio", "\"decides\":true")
                .doesNotContain(MEMBER_ACCOUNT, "latitude");
        final String id = JsonPath.read(board.getResponse().getContentAsString(), "$.offers[0].id");
        assertThat(post(PASTOR, desk + "/" + id + "/approval", version(1))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(MEMBER, offer + "/pause", version(2))).bodyText().contains("\"paused\":true", "APPROVED");
        assertThat(post(MEMBER, offer + "/resumption", version(3))).bodyText().contains("\"paused\":false");
        assertThat(post(PASTOR, desk + "/" + id + "/return", "{\"reason\":\"Hablemos primero\",\"version\":4}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(MEMBER, offer)).bodyText().contains("RETURNED", "Hablemos primero");
        assertThat(count("groups.home_offer_event")).isEqualTo(5);

        assertThat(request(HttpMethod.DELETE, MEMBER, offer, "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("groups.home_offer_event")).isZero();
        assertThat(request(HttpMethod.PUT, MEMBER, offer, home("null", true))).hasStatusOk();
        consent(MEMBER, false);
        assertThat(count("groups.home_offer")).isZero();
    }

    /** AT-13 of the SRS, one step further: from who waits to a group, always asking the home first. */
    @Test
    void aGroupIsPlannedWithoutNamingWhoWaits() throws Exception {
        final String plans = "/admin/group-plans";
        final String slot = "\"day\":\"FRIDAY\",\"time\":\"19:00\",\"rhythm\":\"TWICE_A_MONTH\"";
        ready(CARER);
        assertThat(request(HttpMethod.PUT, CARER, "/me/home-offer", home("null", true))).hasStatusOk();
        ready(MEMBER);
        jdbc.sql("UPDATE groups.home_offer SET status = 'APPROVED'").update();
        jdbc.sql("""
                INSERT INTO nearby.home (account_id, latitude, longitude, shown_latitude, shown_longitude, moved_at)
                SELECT id, 3.4475, -76.5405, 3.4475, -76.5405, now() FROM access.account
                WHERE verification = 'VERIFIED' AND status = 'ACTIVE'""").update();
        jdbc.sql("""
                INSERT INTO groups.interest (account_id, asked_at) SELECT id, now() FROM access.account
                WHERE verification = 'VERIFIED' AND status = 'ACTIVE' AND id <> :host""")
                .param("host", UUID.fromString(CARER_ACCOUNT)).update();

        final MvcTestResult planned = post(PASTOR, plans, "{\"goal\":\"NEW_GROUP\"," + slot + "}");
        assertThat(planned).hasStatusOk().bodyText().contains("Gloria", "San Antonio", "Pueden llegar")
                .doesNotContain(CARER_ACCOUNT, "Marcela", "latitude", "3.44");
        final String offer = JsonPath.read(planned.getResponse().getContentAsString(),
                "$.options[0].homes[0].offerId");
        assertThat(post(PASTOR, plans, "{\"goal\":\"SPREAD\"," + slot + "}")).hasStatusOk();
        assertThat(post(PASTOR, plans, "{\"goal\":\"GAPS\",\"day\":\"MONDAY\",\"time\":\"19:00\","
                + "\"rhythm\":\"EVERY_WEEK\"}")).bodyText().contains("\"area\":\"San Antonio\"");
        final String leader = MEMBER_ACCOUNT.substring(MEMBER_ACCOUNT.length() - 8).toUpperCase();
        assertThat(post(PASTOR, plans + "/homes/" + offer, "{\"name\":\"Grupo San Antonio\",\"leaderCode\":\""
                + leader + "\"," + slot + "}")).hasStatus(HttpStatus.NO_CONTENT);
        final MvcTestResult asked = get(CARER, "/me/groups");
        assertThat(asked).bodyText().contains("Grupo San Antonio", "\"hostAgreed\":false", "TWICE_A_MONTH");
        final String id = JsonPath.read(asked.getResponse().getContentAsString(), "$[0].id");
        assertThat(request(HttpMethod.PUT, CARER, "/groups/" + id + "/hosting", "{\"place\":\"" + PLACE + "\"}"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("notices.notice WHERE kind = 'GROUP_NEAR'")).isZero();
        assertThat(post(PASTOR, QUEUE + "/" + id + "/approval", version(2))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count("notices.notice WHERE kind = 'GROUP_NEAR'")).isGreaterThan(4);
        assertThat(post(PASTOR, plans + "/groups/" + id + "/notice", "")).bodyText().contains("\"people\":0");

        assertThat(post(PASTOR, "/admin/home-calls", "{\"area\":\"san antonio\"}")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post(PASTOR, "/admin/home-calls", "{\"area\":\"San Antonio\"}")).hasStatus(HttpStatus.NO_CONTENT);
        // Once for each neighbourhood, and never to who already offers a home.
        assertThat(jdbc.sql("SELECT account_id FROM notices.notice WHERE kind = 'HOME_CALL'").query(UUID.class)
                .list()).contains(UUID.fromString(MEMBER_ACCOUNT)).doesNotHaveDuplicates()
                .doesNotContain(UUID.fromString(CARER_ACCOUNT));
        assertThat(get(MEMBER, "/community/home-calls")).bodyText().isEqualTo("[\"San Antonio\"]");
        assertThat(get(CARER, "/community/home-calls")).bodyText().isEqualTo("[]");
        assertThat(get(VISITOR, "/community/home-calls")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(PASTOR, plans + "/settings")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(SUPER, plans + "/settings")).bodyText().contains("\"reach\":3000");
        assertThat(request(HttpMethod.PUT, SUPER, plans + "/settings", "{\"reach\":3000,\"nearReach\":1000,"
                + "\"least\":5,\"ideal\":8,\"most\":12,\"rest\":1,\"version\":1}")).hasStatus(HttpStatus.NO_CONTENT);
        jdbc.sql("UPDATE planner.settings SET version = 1, changed_by = NULL").update();
    }

    private static String home(String version, boolean agree) {
        return """
                {"availability":"ALWAYS","capacity":12,"days":["FRIDAY","TUESDAY"],"from":"18:00","until":"21:00",
                "frequency":"TWICE_A_MONTH","restWeek":true,"children":true,"parking":false,"access":"NO_STAIRS",
                "othersAgree":%s,"version":%s}""".formatted(agree, version);
    }

    private void ready(String subject) {
        consent(subject, true);
        assertThat(request(HttpMethod.PUT, subject, "/me/data", "{\"birthDate\":\"1990-05-14\"}"))
                .hasStatusOk();
    }

    private void consent(String subject, boolean granted) {
        assertThat(request(HttpMethod.PUT, subject, "/me/privacy/PERSONAL_DATA",
                "{\"granted\":" + granted + ",\"policyVersion\":" + currentPolicy() + "}")).hasStatusOk();
    }

    private String propose(String subject, String name, String code, String place)
            throws UnsupportedEncodingException {
        final MvcTestResult proposed = post(subject, "/groups/proposals", proposal(name, code, place));
        assertThat(proposed).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(proposed.getResponse().getContentAsString(), "$.id");
    }

    private static String proposal(String name, String code, String place) {
        return """
                {"name":"%s","about":"Leemos la Biblia y oramos","zone":"Centro","day":"THURSDAY","time":"19:30",
                "capacity":2,"hostCode":"%s","place":"%s","version":0}""".formatted(name, code, place);
    }

    private static String version(int version) {
        return "{\"version\":" + version + "}";
    }

    private int count(String from) {
        return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
    }

    private MvcTestResult answer(String id, String accountId, boolean accepted) {
        return post(MEMBER, "/groups/" + id + "/members/" + accountId + "/answer", "{\"accepted\":" + accepted + "}");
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
