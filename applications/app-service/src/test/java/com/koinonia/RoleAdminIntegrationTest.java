package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class RoleAdminIntegrationTest extends IntegrationTest {
    private static final String ACCOUNTS = "/api/v1/admin/accounts";
    private static final String MEMBER = sample(1);
    private static final String PASTOR = sample(10);
    private static final String SECRETARY = sample(11);
    private static final String ADMIN = sample(12);
    private static final String SUPER_ADMIN = sample(13);

    @BeforeEach
    void onlyTheRolesOfTheSample() {
        jdbc.sql("DELETE FROM access.role_assignment WHERE granted_by IS NOT NULL").update();
        jdbc.sql("UPDATE access.role_assignment SET ended_at = NULL, ended_by = NULL").update();
    }

    @Test
    void everyoneSeesTheirOwnRolesAndWhatTheyMayGive() {
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(MEMBER))).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("{\"roles\":[],\"grantableRoles\":[],\"code\":\"00000001\"}");
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(ADMIN))).bodyJson().isLenientlyEqualTo(
                "{\"roles\":[\"TECHNICAL_ADMIN\"],\"grantableRoles\":[\"TECHNICAL_ADMIN\"],\"communityAccess\":false}");
    }

    @Test
    void aRoleWorksFromTheNextRequestAndStopsWhenItIsRemoved() {
        assertThat(search(MEMBER, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(PASTOR, 1, "{\"role\":\"SECRETARY\"}")).hasStatus(HttpStatus.CREATED);
        assertThat(search(MEMBER, "")).hasStatusOk();

        final UUID given = currentRole(1);
        assertThat(revoke(PASTOR, 1, given)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(search(MEMBER, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(revoke(PASTOR, 1, given)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(jdbc.sql("""
                SELECT count(*) FROM access.role_assignment
                WHERE id = :id AND granted_by = :pastor AND ended_by = :pastor AND ended_at IS NOT NULL
                """).param("id", given).param("pastor", account(10)).query(Integer.class).single()).isOne();
    }

    @Test
    void nobodyRaisesTheirPrivileges() {
        assertThat(grant(MEMBER, 1, "{\"role\":\"PASTOR\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(SECRETARY, 1, "{\"role\":\"PASTOR\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(ADMIN, 1, "{\"role\":\"PASTOR\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(PASTOR, 10, "{\"role\":\"CARE_TEAM\"}")).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.code").isEqualTo("OWN_ROLES");
        assertThat(mvc.get().uri(ACCOUNTS)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void theSuperAdministratorSaysWhoKnowsTheirAccount() {
        final String audience = "/api/v1/admin/super-admin-audience";
        assertThat(search(PASTOR, "nicolas")).hasStatusOk().bodyText().isEqualTo("[]");
        assertThat(mvc.put().uri(audience).with(bearer(SUPER_ADMIN)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"roles\":[],\"people\":[\"" + account(10) + "\"]}")).hasStatusOk();
        try {
            assertThat(search(PASTOR, "nicolas")).bodyJson().extractingPath("$[0].superAdmin").isEqualTo(true);
            assertThat(search(SECRETARY, "nicolas")).bodyText().isEqualTo("[]");
        } finally {
            assertThat(mvc.put().uri(audience).with(bearer(SUPER_ADMIN)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"roles\":[\"CHURCH_ADMIN\"],\"people\":[]}")).hasStatusOk();
        }
    }

    @Test
    void onlyThoseWhoVerifyPeopleSeeTheirRelationWithTheChurch() {
        assertThat(search(PASTOR, "marcela")).bodyJson().extractingPath("$[0].relation").isEqualTo("MEMBER");
        assertThat(search(ADMIN, "marcela")).bodyJson().extractingPath("$[0].relation").isNull();
    }

    @Test
    void theChurchAdministratorReplacesThePastorAndNobodyElseNamesOne() {
        final String admin = "0193f000-0000-7000-9000-000000000014";
        assertThat(grant(admin, 1, "{\"role\":\"PASTOR\"}")).hasStatus(HttpStatus.CREATED);
        assertThat(revoke(admin, 10, currentRole(10))).hasStatus(HttpStatus.NO_CONTENT);
        for (final String role : new String[] {"SUPER_ADMIN", "TECHNICAL_ADMIN", "CHURCH_ADMIN"}) {
            assertThat(grant(admin, 4, "{\"role\":\"" + role + "\"}")).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(grant(admin, 14, "{\"role\":\"PASTOR\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(MEMBER, 4, "{\"role\":\"CHURCH_ADMIN\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(SUPER_ADMIN, 4, "{\"role\":\"CHURCH_ADMIN\"}")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void theSuperAdminNamesTheFirstPastorAndNobodyControlsThem() {
        assertThat(grant(SUPER_ADMIN, 1, "{\"role\":\"PASTOR\"}")).hasStatus(HttpStatus.CREATED);
        assertThat(grant(SUPER_ADMIN, 2, "{\"role\":\"TECHNICAL_ADMIN\"}")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(grant(SUPER_ADMIN, 1, "{\"role\":\"SUPER_ADMIN\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(PASTOR, 13, "{\"role\":\"SECRETARY\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(ADMIN, 13, "{\"role\":\"TECHNICAL_ADMIN\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(search("0193f000-0000-7000-9000-000000000014", "nicolas")).bodyJson()
                .extractingPath("$[0].superAdmin").isEqualTo(true);
        assertThat(mvc.get().uri("/api/v1/events").with(bearer(SUPER_ADMIN))).bodyText()
                .contains("Noche de oración");
        assertThat(mvc.get().uri("/api/v1/me/nearby").with(bearer(SUPER_ADMIN))).hasStatus(HttpStatus.FORBIDDEN)
                .bodyText().contains("usa tu cuenta personal");
        assertThat(mvc.get().uri("/api/v1/me").with(bearer(SUPER_ADMIN))).bodyJson()
                .extractingPath("$.communityAccess").isEqualTo(false);
    }

    @Test
    void theWebNeedsCsrfToChangeRoles() {
        assertThat(mvc.post().uri(ACCOUNTS + "/" + account(1) + "/roles")
                .with(oidcLogin().idToken(token -> token.subject(PASTOR)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"SECRETARY\"}"))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void peopleAreFoundByNameWithoutAccentsOrByCode() {
        assertThat(search(PASTOR, "HERNAN")).bodyJson().extractingPath("$[*].displayName").asArray()
                .containsExactly("Hernán");
        assertThat(search(PASTOR, "00000001")).bodyJson().extractingPath("$[*].displayName").asArray()
                .containsExactly("Marcela");
        assertThat(search(PASTOR, "%%")).bodyJson().extractingPath("$").asArray().isEmpty();
        assertThat(search(PASTOR, "")).bodyJson().extractingPath("$[?(@.self == true)].displayName").asArray()
                .containsExactly("Esteban");
        assertThat(search(PASTOR, "")).bodyText().doesNotContain("Marcela").doesNotContain("subject");
    }

    @Test
    void theLastDayIsIncludedAndCannotBeInThePast() {
        final LocalDate day = LocalDate.now().plusMonths(1);
        assertThat(grant(PASTOR, 1, "{\"role\":\"CARE_TEAM\",\"lastDay\":\"" + day + "\"}"))
                .hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.lastDay").isEqualTo(day.toString());
        assertThat(jdbc.sql("SELECT (expires_at AT TIME ZONE 'America/Bogota')::text FROM access.role_assignment "
                + "WHERE id = :id").param("id", currentRole(1)).query(String.class).single())
                .isEqualTo(day.plusDays(1) + " 00:00:00");
        assertThat(grant(PASTOR, 2, "{\"role\":\"CARE_TEAM\",\"lastDay\":\"2020-01-01\"}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(grant(PASTOR, 4, "{\"role\":\"CARE_TEAM\",\"lastDay\":\"2020-01-01\"}"))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @Test
    void anExpiredRoleStopsWorkingAndCanBeGivenAgain() {
        assertThat(grant(PASTOR, 1, "{\"role\":\"SECRETARY\"}")).hasStatus(HttpStatus.CREATED);
        jdbc.sql("UPDATE access.role_assignment SET granted_at = now() - interval '2 day', "
                + "expires_at = now() - interval '1 day' WHERE account_id = :id").param("id", account(1)).update();
        assertThat(search(MEMBER, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(grant(PASTOR, 1, "{\"role\":\"SECRETARY\"}")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void invalidRequestsAreRejectedWithoutAnInternalError() {
        assertThat(grant(PASTOR, 1, "{\"role\":\"BISHOP\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(grant(PASTOR, 1, "{}")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.details.role").isEqualTo("Elige un rol.");
        assertThat(mvc.delete().uri(ACCOUNTS + "/x/roles/y").with(bearer(PASTOR))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theSameRoleGivenTwiceAtOnceIsStoredOnce() throws Exception {
        final Callable<Integer> give = () -> status(grant(PASTOR, 1, "{\"role\":\"WELCOME_TEAM\"}"));
        assertThat(atOnce(give, give, give, give)).containsExactlyInAnyOrder(201, 409, 409, 409);
    }

    @Test
    void twoPastorsRemovingEachOtherLeaveOne() throws Exception {
        assertThat(grant(PASTOR, 1, "{\"role\":\"PASTOR\"}")).hasStatus(HttpStatus.CREATED);
        final UUID first = currentRole(10);
        final UUID second = currentRole(1);
        assertThat(atOnce(() -> status(revoke(MEMBER, 10, first)), () -> status(revoke(PASTOR, 1, second))))
                .containsExactlyInAnyOrder(204, 403);
    }

    @SafeVarargs
    private static List<Integer> atOnce(Callable<Integer>... actions) throws Exception {
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            return threads.invokeAll(List.of(actions)).stream().map(java.util.concurrent.Future::resultNow).toList();
        }
    }

    private MvcTestResult search(String who, String text) {
        return mvc.get().uri(ACCOUNTS).param("query", text).with(bearer(who)).exchange();
    }

    private MvcTestResult grant(String who, int target, String body) {
        return mvc.post().uri(ACCOUNTS + "/" + account(target) + "/roles").with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult revoke(String who, int target, UUID assignment) {
        final RequestPostProcessor caller = bearer(who);
        return mvc.delete().uri(ACCOUNTS + "/" + account(target) + "/roles/" + assignment).with(caller).exchange();
    }

    private UUID currentRole(int target) {
        return jdbc.sql("SELECT id FROM access.role_assignment WHERE account_id = :id AND ended_at IS NULL")
                .param("id", account(target)).query(UUID.class).single();
    }

    private static int status(MvcTestResult result) {
        return result.getResponse().getStatus();
    }

    private static UUID account(int number) {
        return UUID.fromString("0193f000-0000-7000-a000-%012d".formatted(number));
    }

    private static String sample(int number) {
        return "0193f000-0000-7000-9000-%012d".formatted(number);
    }
}
