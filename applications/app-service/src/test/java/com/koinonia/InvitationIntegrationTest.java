package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class InvitationIntegrationTest extends IntegrationTest {
    private static final String INVITATIONS = "/api/v1/admin/invitations";
    private static final String MEMBER = "0193f000-0000-7000-9000-000000000001";
    private static final String PASTOR = "0193f000-0000-7000-9000-000000000010";
    private static final String SECRETARY = "0193f000-0000-7000-9000-000000000011";
    private static final String ADMIN = "0193f000-0000-7000-9000-000000000012";
    private static final String PASTOR_ACCOUNT = "0193f000-0000-7000-a000-000000000010";

    @BeforeEach
    void theRolesOfTheSample() {
        jdbc.sql("UPDATE access.role_assignment SET ended_at = NULL, ended_by = NULL WHERE granted_by IS NULL")
                .update();
    }

    @Test
    void anInvitationOpensTheCommunityAndWorksOnce() throws Exception {
        final String code = invite("Rosa Lara");
        assertThat(accept("guest-1", code)).hasStatusOk().bodyJson()
                .isLenientlyEqualTo("{\"verification\":\"VERIFIED\",\"communityAccess\":true}");
        assertThat(mvc.get().uri("/api/v1/events").with(bearer("guest-1"))).bodyText().contains("Noche de oración");
        assertThat(accept("guest-2", code)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT).bodyJson()
                .extractingPath("$.code").isEqualTo("INVITATION_NOT_VALID");
        assertThat(list(SECRETARY)).bodyJson().extractingPath("$[0].status").isEqualTo("USED");
        assertThat(jdbc.sql("""
                SELECT count(*) FROM access.verification_change c JOIN access.account a ON a.id = c.account_id
                WHERE a.identity_subject = 'guest-1' AND c.previous = 'NOT_STARTED' AND c.invitation_id IS NOT NULL
                """).query(Integer.class).single()).isOne();
    }

    @Test
    void theCodeIsNeitherStoredNorShownAgain() throws Exception {
        final String code = invite("Luis Parra");
        assertThat(list(SECRETARY)).bodyText().contains("Luis Parra").doesNotContain(code);
        assertThat(jdbc.sql("SELECT string_agg(i::text, ' ') FROM access.invitation i").query(String.class).single())
                .doesNotContain(code).doesNotContain(code.replace("-", ""));
    }

    @Test
    void aCancelledInvitationStopsWorking() throws Exception {
        final String code = invite("Sara Niño");
        final String id = JsonPath.read(body(list(SECRETARY)), "$[0].id");
        assertThat(mvc.delete().uri(INVITATIONS + "/" + id).with(bearer(PASTOR))).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.delete().uri(INVITATIONS + "/" + id).with(bearer(PASTOR))).hasStatus(HttpStatus.CONFLICT);
        assertThat(accept("guest-3", code)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @Test
    void severalPeopleWithTheSameCodeAtOnceVerifyOnlyOne() throws Exception {
        final String code = invite("Una persona");
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            final var answers = threads.invokeAll(IntStream.range(0, 6).mapToObj(number ->
                    (Callable<Integer>) () -> accept("rival-" + number, code).getResponse().getStatus()).toList());
            assertThat(answers.stream().map(java.util.concurrent.Future::resultNow))
                    .containsExactlyInAnyOrder(200, 422, 422, 422, 422, 422);
        }
        assertThat(jdbc.sql("SELECT count(*) FROM access.account WHERE identity_subject LIKE 'rival-%' "
                + "AND verification = 'VERIFIED'").query(Integer.class).single()).isOne();
    }

    @Test
    void onlyAuthorizedPeopleInvite() {
        for (final String who : new String[] {MEMBER, ADMIN}) {
            assertThat(list(who)).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(create(who, "{\"invitee\":\"Rosa\"}")).hasStatus(HttpStatus.FORBIDDEN);
        }
        assertThat(mvc.get().uri(INVITATIONS)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(create(SECRETARY, "{\"invitee\":\" \"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(accept(MEMBER, "")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aWithdrawnVerificationClosesTheCommunityAtOnce() throws Exception {
        assertThat(accept("guest-4", invite("Iván Ruiz"))).hasStatusOk();
        final UUID account = jdbc.sql("SELECT id FROM access.account WHERE identity_subject = 'guest-4'")
                .query(UUID.class).single();
        assertThat(verify(SECRETARY, account.toString(), false)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/api/v1/events").with(bearer("guest-4"))).bodyText()
                .doesNotContain("Noche de oración");
        assertThat(accept("guest-4", invite("Iván Ruiz"))).hasStatus(HttpStatus.CONFLICT);
        assertThat(verify(SECRETARY, PASTOR_ACCOUNT, false)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(verify(ADMIN, account.toString(), true)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void simultaneousGuessesAreAllCountedAndTheAccountWaits() throws Exception {
        final String unknown = "ABCD-1234-EFGH-5678";
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            final var answers = threads.invokeAll(IntStream.range(0, 14).mapToObj(number ->
                    (Callable<Integer>) () -> accept("guesser", unknown).getResponse().getStatus()).toList());
            assertThat(answers.stream().map(java.util.concurrent.Future::resultNow).filter(status -> status == 429))
                    .hasSize(4);
        }
        final MvcTestResult blocked = accept("guesser", unknown);
        assertThat(blocked).hasStatus(HttpStatus.TOO_MANY_REQUESTS).headers().containsHeader(HttpHeaders.RETRY_AFTER);
        assertThat(blocked).bodyJson().extractingPath("$.code").isEqualTo("TOO_MANY_ATTEMPTS");
        jdbc.sql("UPDATE access.attempt SET started_at = started_at - interval '15 minutes'").update();
        assertThat(accept("guesser", invite("Rosa Lara"))).hasStatusOk();
    }

    private String invite(String name) throws Exception {
        final MvcTestResult created = create(SECRETARY, "{\"invitee\":\"" + name + "\"}");
        assertThat(created).hasStatus(HttpStatus.CREATED).headers()
                .hasValue(HttpHeaders.CACHE_CONTROL, "no-store");
        return JsonPath.read(body(created), "$.code");
    }

    private static String body(MvcTestResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    private MvcTestResult list(String who) {
        return mvc.get().uri(INVITATIONS).with(bearer(who)).exchange();
    }

    private MvcTestResult create(String who, String json) {
        return mvc.post().uri(INVITATIONS).with(bearer(who)).contentType(MediaType.APPLICATION_JSON).content(json)
                .exchange();
    }

    private MvcTestResult accept(String who, String code) {
        return mvc.post().uri("/api/v1/me/invitation").with(bearer(who)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\"}").exchange();
    }

    private MvcTestResult verify(String who, String account, boolean verified) {
        return mvc.put().uri("/api/v1/admin/accounts/" + account + "/verification").with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content("{\"verified\":" + verified + "}").exchange();
    }
}
