package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.groups.usecase.EraseGroupsUseCase;
import java.io.UnsupportedEncodingException;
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
    private static final String BOARD = "/community/groups";
    private static final String QUEUE = "/admin/groups";
    private static final String PLACE = "Calle falsa 123";

    @Autowired
    private EraseGroupsUseCase erase;

    @BeforeEach
    @AfterEach
    void onlyTheSample() {
        jdbc.sql("TRUNCATE groups.church_group, groups.membership, groups.group_event, safety.block, notices.notice, "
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
