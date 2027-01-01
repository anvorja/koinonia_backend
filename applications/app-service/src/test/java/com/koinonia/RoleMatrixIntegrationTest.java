package com.koinonia;

import static com.koinonia.access.model.Role.CHURCH_ADMIN;
import static com.koinonia.access.model.Role.PASTOR;
import static com.koinonia.access.model.Role.SECRETARY;
import static com.koinonia.access.model.Role.SUPER_ADMIN;
import static com.koinonia.access.model.Role.TECHNICAL_ADMIN;
import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.access.model.Role;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Every role against every operation of the office. The requests are well formed but point to things that do not exist,
 * so who has the permission gets "not found" or "invalid", never "forbidden", and nothing is changed.
 */
class RoleMatrixIntegrationTest extends IntegrationTest {
    private static final Set<Role> OFFICE = EnumSet.of(SUPER_ADMIN, PASTOR, SECRETARY);
    private static final Set<Role> TECHNICAL = EnumSet.of(SUPER_ADMIN);
    private static final Set<Role> CLOSERS = EnumSet.of(SUPER_ADMIN, CHURCH_ADMIN);
    private static final Set<Role> CHURCH_EDITORS = EnumSet.of(SUPER_ADMIN, CHURCH_ADMIN, SECRETARY);
    private static final Set<Role> SUSPENDERS = EnumSet.of(SUPER_ADMIN, PASTOR, CHURCH_ADMIN);
    private static final Set<Role> PASTORS = EnumSet.of(SUPER_ADMIN, PASTOR);
    private static final Set<Role> MANAGERS = EnumSet.of(SUPER_ADMIN, PASTOR, SECRETARY, CHURCH_ADMIN,
            TECHNICAL_ADMIN);
    private static final Set<Role> ORGANIZERS = EnumSet.of(SUPER_ADMIN, PASTOR, SECRETARY, CHURCH_ADMIN);
    private static final Set<Role> WRITERS = EnumSet.of(SUPER_ADMIN, PASTOR, SECRETARY, Role.WELCOME_TEAM);
    private static final Set<Role> PROTECTORS = EnumSet.of(SUPER_ADMIN, PASTOR, Role.CARE_TEAM);
    private static final Set<Role> CARERS = EnumSet.of(PASTOR, Role.CARE_TEAM);
    private static final Set<Role> NEEDS_OFFICE = EnumSet.of(PASTOR, SECRETARY);
    private static final Set<Role> MINISTRIES = EnumSet.of(SUPER_ADMIN, PASTOR, Role.MINISTRY_LEADER);
    private static final String EVENT = "{\"title\":\" \",\"weeks\":1,\"publish\":false,\"version\":1}";
    private static final String TEXT = "{\"title\":\" \",\"version\":0}";
    private static final String VERSION = "{\"version\":1}";
    private static final String ADMIN = "/api/v1/admin";
    private static final String RECORD = "{\"legalName\":\" \",\"version\":0}";

    /** An operation of the office that is not here fails the test: someone has to decide who may use it. */
    private static final Map<String, Rule> OPERATIONS = Map.ofEntries(
            rule("GET /accounts", MANAGERS, ""),
            rule("POST /accounts/{accountId}/roles", MANAGERS, "{\"role\":\"WELCOME_TEAM\"}"),
            rule("DELETE /accounts/{accountId}/roles/{assignmentId}", MANAGERS, ""),
            rule("PUT /accounts/{accountId}/verification", OFFICE, "{\"verified\":true}"),
            rule("PUT /accounts/{accountId}/suspension", SUSPENDERS, "{\"reason\":\"Prueba\"}"),
            rule("DELETE /accounts/{accountId}/suspension", SUSPENDERS, ""),
            rule("PUT /accounts/{accountId}/closure", CLOSERS, "{\"reason\":\"Prueba\",\"code\":\"x\"}"),
            rule("DELETE /accounts/{accountId}/closure", CLOSERS, ""),
            rule("POST /accounts/{accountId}/authenticator-removal", CLOSERS, "{\"code\":\"x\"}"),
            rule("GET /accounts/{accountId}/record", OFFICE, ""),
            rule("PUT /accounts/{accountId}/record", OFFICE, RECORD),
            rule("GET /invitations", OFFICE, ""),
            rule("POST /invitations", OFFICE, "{\"invitee\":\"Matriz\"}"),
            rule("DELETE /invitations/{invitationId}", OFFICE, ""),
            rule("GET /scopes", ORGANIZERS, ""),
            rule("POST /scopes", ORGANIZERS, "{\"kind\":\"GROUP\",\"name\":\"a\"}"),
            rule("PATCH /scopes/{id}", ORGANIZERS, "{\"name\":\"Matriz\"}"),
            rule("DELETE /scopes/{id}", ORGANIZERS, ""),
            rule("POST /import-jobs", OFFICE, ""),
            rule("GET /import-jobs", OFFICE, ""),
            rule("GET /import-jobs/{id}", OFFICE, ""),
            rule("POST /import-jobs/{id}/confirm", OFFICE, "{\"review\":\"x\",\"approvedRows\":[]}"),
            rule("DELETE /import-jobs/{id}", OFFICE, ""),
            rule("GET /declarations", OFFICE, ""),
            rule("GET /declarations/{accountId}", OFFICE, ""),
            rule("POST /declarations/{accountId}/join", OFFICE,
                    "{\"recordId\":\"0193f000-0000-7000-f000-000000000000\",\"note\":\"x\",\"version\":1}"),
            rule("POST /declarations/{accountId}/record", OFFICE, RECORD),
            rule("POST /declarations/{accountId}/rejection", OFFICE, "{\"reason\":\"x\",\"version\":1}"),
            rule("GET /indicators", OFFICE, ""),
            rule("GET /service-summary", OFFICE, ""),
            rule("GET /record-exports", OFFICE, ""),
            rule("POST /record-exports", OFFICE, "{\"reason\":\"x\",\"memberships\":[],\"fields\":[]}"),
            rule("GET /records", OFFICE, ""),
            rule("POST /records", OFFICE, RECORD),
            rule("GET /records/{recordId}", OFFICE, ""),
            rule("PUT /records/{recordId}", OFFICE, RECORD),
            rule("GET /records/{recordId}/access", OFFICE, ""),
            rule("POST /record-accesses", OFFICE, "{\"recordIds\":[\"0193f000-0000-7000-f000-000000000000\"]}"),
            rule("GET /events", OFFICE, ""),
            rule("POST /events", OFFICE, EVENT),
            rule("PUT /events/{id}", OFFICE, EVENT),
            rule("POST /events/{id}/publication", OFFICE, VERSION),
            rule("POST /events/{id}/cancellation", OFFICE, VERSION),
            rule("DELETE /events/{id}", OFFICE, ""),
            rule("GET /events/{id}/sign-ups", OFFICE, ""),
            rule("PUT /events/{id}/sign-ups/{accountId}", OFFICE, "{\"came\":true}"),
            rule("GET /church", CHURCH_EDITORS, ""),
            rule("PUT /church/texts/{topic}", CHURCH_EDITORS, "{\"text\":\"\",\"version\":99}"),
            rule("PUT /church/office-hours", CHURCH_EDITORS, "{\"hours\":[{}]}"),
            rule("POST /church/closures", CHURCH_EDITORS, "{}"),
            rule("PUT /church/closures/{id}", CHURCH_EDITORS, "{}"),
            rule("DELETE /church/closures/{id}", CHURCH_EDITORS, ""),
            rule("GET /welcome", WRITERS, ""),
            rule("POST /welcome", WRITERS, TEXT),
            rule("PUT /welcome/{slug}/draft", WRITERS, TEXT),
            rule("DELETE /welcome/{slug}/draft", WRITERS, ""),
            rule("POST /welcome/{slug}/publication", PASTORS, VERSION),
            rule("DELETE /welcome/{slug}/publication", PASTORS, ""),
            rule("PUT /welcome/order", PASTORS, "{\"slugs\":[]}"),
            rule("GET /reports", PROTECTORS, ""),
            rule("GET /reports/{id}", PROTECTORS, ""),
            rule("POST /reports/{id}/assignment", PROTECTORS, VERSION),
            rule("PUT /reports/{id}/account", PROTECTORS, VERSION),
            rule("POST /reports/{id}/notes", PROTECTORS, "{\"text\":\"Prueba\"}"),
            rule("PUT /reports/{id}/hidden-profile", PROTECTORS, "{\"text\":\"Prueba\"}"),
            rule("DELETE /reports/{id}/hidden-profile", PROTECTORS, ""),
            rule("POST /reports/{id}/closure", PROTECTORS, VERSION),
            rule("POST /reports/{id}/reopening", PROTECTORS, "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("GET /talent-reviews", OFFICE, ""),
            rule("POST /talent-reviews/{id}", OFFICE,
                    "{\"accepted\":false,\"note\":\"Prueba\",\"version\":1}"),
            rule("GET /minors", OFFICE, ""),
            rule("GET /minors/{id}", OFFICE, ""),
            rule("POST /minors/{id}/confirmation", OFFICE, "{\"note\":\"Prueba\",\"version\":1}"),
            rule("POST /minors/{id}/rejection", OFFICE, "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("POST /minors/{id}/end", OFFICE, "{\"reason\":\"Prueba\"}"),
            rule("GET /visits", OFFICE, ""),
            rule("POST /visits", OFFICE, "{\"recordId\":\"0193f000-0000-7000-f000-000000000000\"}"),
            rule("GET /visits/{id}/address", OFFICE, ""),
            rule("PUT /visits/{id}/visitor", OFFICE, "{\"code\":\"x\",\"version\":1}"),
            rule("POST /visits/{id}/end", OFFICE, VERSION),
            rule("GET /nearby", TECHNICAL, ""),
            rule("GET /prayers", PASTORS, ""),
            rule("GET /prayers/published", PASTORS, ""),
            rule("POST /prayers/{id}/publication", PASTORS, VERSION),
            rule("POST /prayers/{id}/return", PASTORS, "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("POST /prayers/{id}/reception", PASTORS, VERSION),
            rule("GET /groups", PASTORS, ""),
            rule("POST /groups/{id}/approval", PASTORS, VERSION),
            rule("POST /groups/{id}/return", PASTORS, "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("POST /groups/{id}/rejection", PASTORS, "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("GET /home-offers", PASTORS, ""),
            rule("POST /home-offers/{id}/approval", EnumSet.of(PASTOR), VERSION),
            rule("POST /home-offers/{id}/return", EnumSet.of(PASTOR), "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("POST /group-plans", PASTORS,
                    "{\"goal\":\"SPREAD\",\"day\":\"FRIDAY\",\"time\":\"19:00\",\"rhythm\":\"EVERY_WEEK\"}"),
            rule("POST /group-plans/homes/{offerId}", EnumSet.of(PASTOR), "{\"name\":\"Prueba\"}"),
            rule("POST /group-plans/groups/{id}/notice", EnumSet.of(PASTOR), ""),
            rule("GET /backups", TECHNICAL, ""),
            rule("GET /backups/history", TECHNICAL, ""),
            rule("GET /backups/request", TECHNICAL, ""),
            rule("POST /backups/request", TECHNICAL, ""),
            rule("DELETE /backups/request", TECHNICAL, ""),
            rule("POST /backups/request/question", TECHNICAL, ""),
            rule("POST /backups/request/{id}/approval", TECHNICAL, "{}"),
            rule("POST /backups/devices/question", TECHNICAL, ""),
            rule("POST /backups/devices", TECHNICAL, "{\"name\":\" \"}"),
            rule("DELETE /backups/devices/{id}", TECHNICAL, ""),
            rule("POST /backups/permit/question", TECHNICAL, ""),
            rule("POST /backups/permit", TECHNICAL, "{}"),
            rule("DELETE /backups/permit", TECHNICAL, ""),
            rule("POST /backups/copies", TECHNICAL, "{}"),
            rule("GET /expired", TECHNICAL, ""),
            rule("POST /expired/{kind}/erasure", TECHNICAL, "{\"amount\":1,\"accepted\":true}"),
            rule("GET /group-plans/settings", TECHNICAL, ""),
            rule("PUT /group-plans/settings", TECHNICAL, "{\"reach\":1,\"nearReach\":1,\"least\":1,\"ideal\":1,"
                    + "\"most\":1,\"rest\":1,\"version\":0}"),
            rule("GET /home-calls", PASTORS, ""),
            rule("POST /home-calls", EnumSet.of(PASTOR), "{\"area\":\"x\"}"),
            rule("DELETE /home-calls/{id}", EnumSet.of(PASTOR), ""),
            rule("GET /groups/official", PASTORS, ""),
            rule("POST /groups/{id}/pause", PASTORS, "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("POST /groups/{id}/resumption", PASTORS, VERSION),
            rule("PUT /groups/{id}/leader", PASTORS, "{\"code\":\"x\"}"),
            rule("GET /territorial-summary", EnumSet.of(SUPER_ADMIN, PASTOR, Role.TERRITORIAL_COORDINATOR), ""),
            rule("GET /community-by-comuna", EnumSet.of(SUPER_ADMIN, Role.CHURCH_ADMIN), ""),
            rule("GET /sectors", PASTORS, ""),
            rule("PUT /sectors/{id}/areas", PASTORS, "{\"areas\":[]}"),
            rule("GET /clearances", PASTORS, ""),
            rule("POST /clearances", PASTORS, "{\"code\":\"x\"}"),
            rule("DELETE /clearances/{accountId}/{risk}", PASTORS, ""),
            rule("GET /newcomers", WRITERS, ""),
            rule("POST /newcomers", WRITERS, "{\"name\":\" \"}"),
            rule("PUT /newcomers/{id}/companion", WRITERS, VERSION),
            rule("POST /newcomers/{id}/release", WRITERS, VERSION),
            rule("POST /newcomers/{id}/contact", WRITERS, VERSION),
            rule("POST /newcomers/{id}/end", WRITERS, VERSION),
            rule("GET /care", CARERS, ""),
            rule("POST /care", OFFICE, "{\"allowed\":false}"),
            rule("PUT /care/{id}/responsible", CARERS, VERSION),
            rule("GET /care/{id}/phone", CARERS, ""),
            rule("POST /care/{id}/visits", CARERS, VERSION),
            rule("POST /care/{id}/visits/{visitId}/acceptance", CARERS, ""),
            rule("POST /care/{id}/visits/{visitId}/cancellation", CARERS, ""),
            rule("POST /care/{id}/talk", CARERS, VERSION),
            rule("POST /care/{id}/end", CARERS, VERSION),
            rule("GET /care-incidents", CARERS, ""),
            rule("POST /care-incidents/{id}/review", CARERS, "{\"outcome\":\"x\"}"),
            rule("GET /assistant", TECHNICAL, ""),
            rule("PUT /assistant", TECHNICAL, "{\"open\":false,\"version\":99}"),
            rule("PUT /assistant/key", TECHNICAL, "{\"key\":\"x\"}"),
            rule("POST /assistant/key/removal", TECHNICAL, "{}"),
            rule("GET /assistant/balance", TECHNICAL, ""),
            rule("GET /assistant/trials", TECHNICAL, ""),
            rule("GET /assistant/trials/{id}", TECHNICAL, ""),
            rule("POST /assistant/trials/closure", TECHNICAL, ""),
            rule("PUT /assistant/trials/turns/{id}", TECHNICAL, "{\"review\":\"GOOD\"}"),
            rule("DELETE /assistant/trials/{id}", TECHNICAL, ""),
            rule("POST /assistant/totals/restart", TECHNICAL, ""),
            rule("GET /assistant/requests", NEEDS_OFFICE, ""),
            rule("POST /assistant/requests/{id}/answer", NEEDS_OFFICE, "{\"answer\":\"x\",\"version\":1}"),
            rule("GET /market", NEEDS_OFFICE, ""),
            rule("POST /market/ads/{id}/removal", TECHNICAL, "{\"reason\":\"No corresponde\"}"),
            rule("POST /learning/workshops/{id}/removal", TECHNICAL, "{\"reason\":\"No corresponde\"}"),
            rule("POST /learning/mentors/{accountId}/removal", TECHNICAL, "{\"reason\":\"No corresponde\"}"),
            rule("POST /market/ads/{id}/decision", NEEDS_OFFICE, "{\"publish\":true,\"version\":1}"),
            rule("GET /learning", NEEDS_OFFICE, ""),
            rule("GET /learning/workshops/{id}/guests", NEEDS_OFFICE, ""),
            rule("POST /learning/workshops/{id}/decision", NEEDS_OFFICE, "{\"publish\":true,\"version\":1}"),
            rule("POST /learning/mentors/{accountId}/decision", NEEDS_OFFICE, "{\"publish\":true,\"version\":1}"),
            rule("POST /learning/mentorings/{id}/stop", NEEDS_OFFICE, ""),
            rule("GET /sharing", NEEDS_OFFICE, ""),
            rule("GET /sharing/waiting", NEEDS_OFFICE, ""),
            rule("PUT /wanted", NEEDS_OFFICE, "{}"),
            rule("POST /kits", NEEDS_OFFICE, "{\"lines\":[]}"),
            rule("PUT /kits/{id}", NEEDS_OFFICE, "{\"lines\":[]}"),
            rule("DELETE /kits/{id}", NEEDS_OFFICE, ""),
            rule("POST /kits/{id}/request", NEEDS_OFFICE, ""),
            rule("POST /needs/{id}/supplies", NEEDS_OFFICE, "{\"lines\":[],\"version\":1}"),
            rule("POST /gifts/{id}/publication", NEEDS_OFFICE, VERSION),
            rule("POST /gifts/{id}/return", NEEDS_OFFICE, VERSION),
            rule("POST /gifts/{id}/arrival", NEEDS_OFFICE, VERSION),
            rule("POST /things/{id}/publication", NEEDS_OFFICE, VERSION),
            rule("POST /things/{id}/return", NEEDS_OFFICE, VERSION),
            rule("POST /needs/{id}/gift", NEEDS_OFFICE, "{\"giftId\":\"" + UUID.randomUUID() + "\",\"version\":1}"),
            rule("POST /needs/{id}/release", NEEDS_OFFICE, VERSION),
            rule("POST /needs/{id}/handover", NEEDS_OFFICE, VERSION),
            rule("POST /needs/{id}/rejection", NEEDS_OFFICE, VERSION),
            rule("POST /loan-problems/{id}/review", EnumSet.of(PASTOR), "{\"outcome\":\"x\"}"),
            rule("GET /super-admin-audience", EnumSet.of(SUPER_ADMIN), ""),
            rule("PUT /super-admin-audience", EnumSet.of(SUPER_ADMIN), "{\"roles\":[\"CHURCH_ADMIN\"],\"people\":[]}"),
            rule("GET /services", MINISTRIES, ""),
            rule("POST /services", MINISTRIES, "{\"title\":\" \"}"),
            rule("PUT /services/{id}", MINISTRIES, "{\"title\":\" \",\"version\":1}"),
            rule("POST /services/{id}/closure", MINISTRIES, VERSION),
            rule("POST /services/{id}/cancellation", MINISTRIES, "{\"reason\":\"Prueba\",\"version\":1}"),
            rule("GET /services/{id}/people", MINISTRIES, ""),
            rule("POST /services/{id}/people/{accountId}/answer", MINISTRIES, "{\"accepted\":false}"),
            rule("DELETE /services/{id}/people/{accountId}", MINISTRIES, ""),
            rule("GET /data-requests", OFFICE, ""),
            rule("POST /data-requests/{id}/answer", OFFICE, "{\"accepted\":false,\"answer\":\"x\"}"));

    /** What anyone may read without an account. */
    private static final Set<String> PUBLIC = Set.of("GET /api/v1/events", "GET /api/v1/welcome/contents",
            "GET /api/v1/welcome/church", "GET /api/v1/privacy/policy", "GET /api/v1/supplies/wanted",
            "GET /bff/session");

    /** Someone who holds each role, and a member and a person without verification, who hold none. */
    private static final Map<String, Set<Role>> PEOPLE = Map.ofEntries(
            person(1), person(3), person(5, Role.GROUP_LEADER), person(6, Role.TERRITORIAL_COORDINATOR),
            person(7, Role.MINISTRY_LEADER), person(8, Role.WELCOME_TEAM), person(9, Role.CARE_TEAM),
            person(10, PASTOR), person(11, SECRETARY), person(12, TECHNICAL_ADMIN), person(13, SUPER_ADMIN),
            person(14, CHURCH_ADMIN));

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;

    @BeforeEach
    void onlyTheRolesOfTheSample() {
        jdbc.sql("DELETE FROM access.role_assignment WHERE granted_by IS NOT NULL").update();
        jdbc.sql("UPDATE access.role_assignment SET ended_at = NULL, ended_by = NULL").update();
    }

    @AfterEach
    void nothingIsLeft() {
        jdbc.sql("DELETE FROM access.invitation WHERE invitee = 'Matriz'").update();
        jdbc.sql("DELETE FROM access.attempt").update();
    }

    @Test
    void everyOperationOfTheOfficeHasARule() {
        assertThat(operations().stream().filter(each -> each.contains(ADMIN)).map(each -> each.replace(ADMIN, "")))
                .containsExactlyInAnyOrderElementsOf(OPERATIONS.keySet());
    }

    @Test
    void everyRoleReachesOnlyItsOperations() {
        assertThat(PEOPLE.values().stream().flatMap(Collection::stream)).containsExactlyInAnyOrder(Role.values());
        final Map<String, String> wrong = new TreeMap<>();
        PEOPLE.forEach((subject, held) -> OPERATIONS.forEach((operation, rule) -> {
            final boolean allowed = held.stream().anyMatch(rule.allowed()::contains);
            check(wrong, operation, held + " " + subject, status(operation, rule.body(), subject), allowed);
            // With only the password the roles with power over people wait.
            check(wrong, operation, held + " without second factor",
                    status(operation, rule.body(), PASSWORD_ONLY + subject), held.stream()
                            .anyMatch(role -> !role.needsSecondFactor() && rule.allowed().contains(role)));
        }));
        assertThat(wrong).isEmpty();
    }

    @Test
    void aSuspendedPastorReachesNothing() {
        jdbc.sql("UPDATE access.account SET status = 'SUSPENDED' WHERE identity_subject = :id")
                .param("id", subject(10)).update();
        try {
            final Map<String, String> wrong = new TreeMap<>();
            OPERATIONS.forEach((operation, rule) ->
                    check(wrong, operation, "suspended", status(operation, rule.body(), subject(10)), false));
            assertThat(wrong).isEmpty();
        } finally {
            jdbc.sql("UPDATE access.account SET status = 'ACTIVE' WHERE identity_subject = :id")
                    .param("id", subject(10)).update();
        }
    }

    /** A new operation of the community is closed to who runs the platform, without anyone having to remember it. */
    @Test
    void aTechnicalAccountTakesNoPartInTheCommunity() {
        final List<String> open = operations().stream()
                .filter(each -> each.contains(" /api/v1/") && !each.contains(ADMIN) && !each.startsWith("DELETE"))
                .filter(each -> status(each, "{}", subject(13)) != 403)
                .map(each -> each.replace("/api/v1", "")).toList();
        assertThat(open).containsExactlyInAnyOrder("GET /areas", "GET /events", "GET /me",
                "GET /me/assistant", "POST /me/assistant/questions", "GET /me/data", "GET /me/hymnal", "GET /me/manual",
                "GET /me/notice-choices", "GET /me/notices", "GET /me/privacy",
                "GET /privacy/policy", "GET /safety/blocks", "GET /safety/reports", "GET /scopes/{id}",
                "GET /supplies/wanted", "GET /welcome/contents",
                // They look at what the community sees, and do nothing there. A person who does not exist is a 404.
                "GET /community/talents", "GET /community/people/{accountId}",
                "GET /community/people/{accountId}/talents", "GET /community/groups", "GET /community/services",
                "GET /community/learning", "GET /community/market", "GET /community/trips",
                "GET /community/sharing", "GET /community/emergencies",
                "GET /welcome/church", "PATCH /me/profile", "POST /me/data-requests",
                "PUT /me/device", "POST /me/device/removal", "POST /safety/reports",
                "POST /me/sessions/closure", "PUT /me/notice-choices/{topic}",
                "PUT /me/notices/read", "PUT /me/privacy/{purpose}", "PUT /safety/blocks/{accountId}");
        assertThat(status("GET /api/v1/community/market", "", subject(10))).isEqualTo(200);
    }

    @Test
    void whoRunsThePlatformLooksAtWhatTheCommunitySeesButOnlyWithTheSecondFactor() {
        for (final String section : List.of("talents", "groups", "services", "learning", "market", "trips", "sharing",
                "emergencies")) {
            final String operation = "GET /api/v1/community/" + section;
            assertThat(status(operation, "", subject(13))).as(section).isEqualTo(200);
            assertThat(status(operation, "", PASSWORD_ONLY + subject(13))).as(section).isEqualTo(403);
        }
    }

    @Test
    void withoutAnAccountOnlyThePublicPagesAnswer() {
        final List<String> open = new ArrayList<>();
        for (final String operation : operations()) {
            final int status = status(operation, "{}", null);
            if (status != 401 && status != 403) {
                open.add(operation);
            }
        }
        assertThat(open).containsExactlyInAnyOrderElementsOf(PUBLIC);
    }

    private static void check(Map<String, String> wrong, String operation, String who, int status, boolean allowed) {
        final boolean right = allowed ? status != 401 && status != 403 && status < 500 : status == 403;
        if (!right) {
            wrong.put(operation + " as " + who, "answered " + status);
        }
    }

    /** Written by us, without those of the framework. */
    private Set<String> operations() {
        return routes.getHandlerMethods().entrySet().stream()
                .filter(each -> each.getValue().getBeanType().getName().startsWith("com.koinonia"))
                .flatMap(each -> each.getKey().getMethodsCondition().getMethods().stream()
                        .flatMap(method -> each.getKey().getPatternValues().stream().map(path -> method + " " + path)))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private int status(String operation, String body, String token) {
        final String[] parts = operation.split(" ");
        final String path = (parts[1].startsWith("/api") || parts[1].startsWith("/bff") ? "" : ADMIN)
                + parts[1].replace("/church/texts/{topic}", "/church/texts/LIVE")
                .replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
        final boolean file = "POST".equals(parts[0]) && path.endsWith("/import-jobs");
        final AbstractMockHttpServletRequestBuilder<?> request = file
                ? MockMvcRequestBuilders.multipart(path).file(new MockMultipartFile("file", new byte[] {1}))
                : MockMvcRequestBuilders.request(HttpMethod.valueOf(parts[0]), path)
                        .contentType(MediaType.APPLICATION_JSON).content(body).param("version", "1");
        if (token != null) {
            request.with(bearer(token));
        }
        return mvc.perform(request).getResponse().getStatus();
    }

    private static Map.Entry<String, Rule> rule(String operation, Set<Role> allowed, String body) {
        return Map.entry(operation, new Rule(allowed, body));
    }

    private static Map.Entry<String, Set<Role>> person(int number, Role... held) {
        return Map.entry(subject(number), Set.of(held));
    }

    private static String subject(int number) {
        return "0193f000-0000-7000-9000-%012d".formatted(number);
    }

    private record Rule(Set<Role> allowed, String body) {
    }
}
