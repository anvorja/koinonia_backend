package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class ScopeIntegrationTest extends IntegrationTest {
    private static final String SCOPES = "/api/v1/admin/scopes";
    private static final String LEADER = "0193f000-0000-7000-9000-000000000005";
    private static final String PASTOR = "0193f000-0000-7000-9000-000000000010";
    private static final String SECRETARY = "0193f000-0000-7000-9000-000000000011";
    private static final String ADMIN = "0193f000-0000-7000-9000-000000000012";
    private static final String MEMBER_ACCOUNT = "0193f000-0000-7000-a000-000000000001";
    private static final String NORTH = "0193f000-0000-7000-c000-000000000001";
    private static final String CENTRE = "0193f000-0000-7000-c000-000000000004";
    private static final String MEMBER = "0193f000-0000-7000-9000-000000000001";

    @BeforeEach
    void onlyTheRolesOfTheSample() {
        jdbc.sql("DELETE FROM access.role_assignment WHERE granted_by IS NOT NULL").update();
        jdbc.sql("UPDATE access.role_assignment SET ended_at = NULL, ended_by = NULL").update();
        jdbc.sql("DELETE FROM access.scope WHERE created_by IS NOT NULL").update();
    }

    @Test
    void changingTheIdDoesNotOpenTheGroupOfSomeoneElse() {
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(LEADER))).bodyJson().isLenientlyEqualTo("""
                {"responsibilities":[{"role":"GROUP_LEADER","scopeId":"%s","scopeName":"Grupo Norte"}]}"""
                .formatted(NORTH));
        assertThat(view(LEADER, NORTH)).hasStatusOk().bodyJson().extractingPath("$.leaders[*].displayName")
                .asArray().containsExactly("Paola");
        for (final String other : new String[] {CENTRE, UUID.randomUUID().toString()}) {
            assertThat(view(LEADER, other)).hasStatus(HttpStatus.NOT_FOUND).bodyText().doesNotContain("Centro");
        }
        assertThat(view(MEMBER, NORTH)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(view(PASTOR, CENTRE)).hasStatusOk();
        assertThat(mvc.get().uri("/api/v1/scopes/" + NORTH)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void onlyWhoChoosesLeadersManagesGroups() {
        for (final String who : new String[] {LEADER, ADMIN, MEMBER}) {
            assertThat(mvc.get().uri(SCOPES).with(bearer(who))).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(create(who, "GROUP", "Grupo Este")).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(rename(who, NORTH, "Otro")).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(close(who, NORTH)).hasStatus(HttpStatus.FORBIDDEN);
        }
    }

    @Test
    void aNameIsUniqueAmongTheOpenOnesOfItsKind() throws Exception {
        final String id = created("GROUP", "Grupo Oeste");
        assertThat(create(PASTOR, "GROUP", "grupo oeste")).hasStatus(HttpStatus.CONFLICT);
        assertThat(create(PASTOR, "MINISTRY", "Grupo Oeste")).hasStatus(HttpStatus.CREATED);
        assertThat(rename(PASTOR, id, "Grupo Norte")).hasStatus(HttpStatus.CONFLICT);
        assertThat(rename(PASTOR, id, "Grupo Occidente")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(create(PASTOR, "GROUP", "a")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(create(PASTOR, "TEAM", "Grupo")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(close(PASTOR, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(create(PASTOR, "GROUP", "Grupo Occidente")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void theRoleWorksOnlyInItsGroupAndEndsWhenItCloses() throws Exception {
        final String id = created("GROUP", "Grupo Este");
        assertThat(lead(MEMBER_ACCOUNT, "MINISTRY_LEADER", id)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(lead(MEMBER_ACCOUNT, "GROUP_LEADER", id)).hasStatus(HttpStatus.CREATED).bodyJson()
                .extractingPath("$.scopeName").isEqualTo("Grupo Este");
        assertThat(view(MEMBER, id)).hasStatusOk();
        assertThat(view(MEMBER, NORTH)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(close(SECRETARY, id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(view(MEMBER, id)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(MEMBER))).bodyJson()
                .isLenientlyEqualTo("{\"roles\":[],\"responsibilities\":[]}");
        assertThat(jdbc.sql("SELECT count(*) FROM access.role_assignment WHERE scope_id = :id AND ended_by = "
                + "'0193f000-0000-7000-a000-000000000011'").param("id", UUID.fromString(id))
                .query(Integer.class).single()).isOne();
    }

    @Test
    void aGroupThatClosesWhileItGetsALeaderKeepsNone() throws Exception {
        for (int round = 0; round < 5; round++) {
            final String id = created("GROUP", "Ronda " + round);
            final Callable<Integer> give = () -> lead(MEMBER_ACCOUNT, "GROUP_LEADER", id).getResponse().getStatus();
            final Callable<Integer> end = () -> close(PASTOR, id).getResponse().getStatus();
            try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
                assertThat(threads.invokeAll(List.of(give, end)).stream().map(Future::resultNow))
                        .contains(204).containsAnyOf(201, 422);
            }
            assertThat(jdbc.sql("SELECT count(*) FROM access.role_assignment WHERE scope_id = :id "
                    + "AND ended_at IS NULL").param("id", UUID.fromString(id)).query(Integer.class).single())
                    .isZero();
        }
    }

    private String created(String kind, String name) throws Exception {
        final MvcTestResult result = create(SECRETARY, kind, name);
        assertThat(result).hasStatus(HttpStatus.CREATED);
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private MvcTestResult view(String who, String id) {
        return mvc.get().uri("/api/v1/scopes/" + id).with(bearer(who)).exchange();
    }

    private MvcTestResult create(String who, String kind, String name) {
        return send(MockMvcRequestBuilders.post(SCOPES), who,
                "{\"kind\":\"" + kind + "\",\"name\":\"" + name + "\"}");
    }

    private MvcTestResult rename(String who, String id, String name) {
        return send(MockMvcRequestBuilders.patch(SCOPES + "/" + id), who, "{\"name\":\"" + name + "\"}");
    }

    private MvcTestResult close(String who, String id) {
        return mvc.delete().uri(SCOPES + "/" + id).with(bearer(who)).exchange();
    }

    private MvcTestResult lead(String account, String role, String scope) {
        return send(MockMvcRequestBuilders.post("/api/v1/admin/accounts/" + account + "/roles"), PASTOR,
                "{\"role\":\"" + role + "\",\"scopeId\":\"" + scope + "\"}");
    }

    private MvcTestResult send(MockHttpServletRequestBuilder request, String who, String json) {
        return mvc.perform(request.with(bearer(who)).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
