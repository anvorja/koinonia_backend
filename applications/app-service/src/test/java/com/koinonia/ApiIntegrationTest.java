package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Client;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class ApiIntegrationTest extends IntegrationTest {
    private static final String MEMBER = "0193f000-0000-7000-9000-000000000001";

    @Test
    void anonymousVisitorsSeeOnlyPublicPublishedEvents() {
        assertThat(mvc.get().uri("/api/v1/events")).hasStatusOk().bodyText()
                .contains("Culto de celebración").doesNotContain("Noche de oración").doesNotContain("borrador");
    }

    @Test
    void verifiedMembersAlsoSeeCommunityEventsAndUnverifiedOnesDoNot() {
        assertThat(mvc.get().uri("/api/v1/events").with(bearer(MEMBER))).bodyText().contains("Noche de oración");
        assertThat(mvc.get().uri("/api/v1/events").with(bearer("visitor"))).bodyText()
                .doesNotContain("Noche de oración");
    }

    @Test
    void welcomeContentIsPublicAndHidesDrafts() {
        assertThat(mvc.get().uri("/api/v1/welcome/contents")).hasStatusOk().bodyText()
                .contains("tu-primera-visita").doesNotContain("No debe mostrarse");
    }

    @Test
    void theAccountNeedsAValidIdentity() {
        assertThat(mvc.get().uri("/api/v1/me")).hasStatus(HttpStatus.UNAUTHORIZED).bodyJson()
                .extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
        assertThat(mvc.get().uri("/api/v1/me").with(bearer("invalid"))).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void simultaneousFirstRequestsCreateOneAccount() throws Exception {
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            final Callable<Integer> firstVisit = () ->
                    mvc.get().uri("/api/v1/me").with(bearer("newcomer")).exchange().getResponse().getStatus();
            for (var result : threads.invokeAll(IntStream.range(0, 12).mapToObj(i -> firstVisit).toList())) {
                assertThat(result.get()).isEqualTo(200);
            }
        }
        assertThat(jdbc.sql("SELECT count(*) FROM access.account WHERE identity_subject = 'newcomer'")
                .query(Integer.class).single()).isOne();
    }

    @Test
    void aSuspensionAppliesToTheNextRequestOfAValidToken() {
        assertThat(mvc.get().uri("/api/v1/me").with(bearer("suspended"))).hasStatusOk();
        jdbc.sql("UPDATE access.account SET status = 'SUSPENDED' WHERE identity_subject = 'suspended'").update();
        assertThat(mvc.get().uri("/api/v1/me").with(bearer("suspended"))).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.code").isEqualTo("ACCOUNT_NOT_ACTIVE");
    }

    @Test
    void theWebSessionUsesTheSameApiAndItsChangesNeedCsrf() {
        final RequestPostProcessor web = oidcLogin().idToken(token -> token.subject("web-user"));
        assertThat(rename("{\"displayName\":\"Ana\"}", web)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri("/api/v1/me/profile").with(web).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"Ana\"}"))
                .hasStatusOk().bodyJson().extractingPath("$.displayName").isEqualTo("Ana");
    }

    @Test
    void invalidNamesAreExplainedByField() {
        assertThat(rename("{\"displayName\":\" \"}", bearer("someone"))).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.details.displayName").asString().isNotBlank();
        assertThat(rename("no es json", bearer("someone"))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theSessionEndpointNeverExposesTokens() {
        assertThat(mvc.get().uri("/bff/session")).hasStatusOk().bodyJson()
                .extractingPath("$.authenticated").isEqualTo(false);
        assertThat(mvc.get().uri("/bff/session").with(oidcLogin())).bodyText()
                .contains("\"authenticated\":true").doesNotContain("id-token");
        assertThat(mvc.get().uri("/bff/session")).bodyJson().extractingPath("$.email").isNull();
        assertThat(mvc.get().uri("/bff/session").with(oidcLogin().idToken(token -> token.claim("email",
                "miembro@ejemplo.test")))).bodyJson().extractingPath("$.email").isEqualTo("miembro@ejemplo.test");
    }

    @Test
    void theAuthenticatorAppIsOnlyForTheWebSession() {
        assertThat(mvc.get().uri("/bff/session")).bodyJson().extractingPath("$.secondFactorHere").isEqualTo(false);
        assertThat(mvc.get().uri("/bff/second-factor")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/bff/second-factor").with(bearer(MEMBER))).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void thePasswordIsChangedAtTheProviderAndOnlyFromTheWebSession() {
        assertThat(mvc.post().uri("/bff/password").with(csrf())).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.post().uri("/bff/password").with(bearer(MEMBER))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/bff/password").with(oidcLogin())).hasStatus(HttpStatus.FORBIDDEN);
        // The browser goes through the provider first, or it would let them in again without the password.
        assertThat(mvc.post().uri("/bff/password").with(oidcLogin()).with(csrf())).hasStatusOk().bodyJson()
                .extractingPath("$.address").asString().contains("logout", "client_id=web");
    }

    @Test
    void whatIsNotListedIsDenied() {
        assertThat(mvc.get().uri("/actuator/env").with(oidcLogin())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/actuator/health").with(bearer(MEMBER))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/v3/api-docs").with(oidcLogin())).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/v1/nothing").with(bearer(MEMBER))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void signingInGoesToTheProviderOnlyWhenAsked() {
        assertThat(mvc.get().uri("/oauth2/authorization/koinonia")).hasStatus(HttpStatus.FOUND)
                .headers().hasHeaderSatisfying(HttpHeaders.LOCATION,
                        location -> assertThat(location.getFirst()).startsWith("https://id.test/auth"));
    }

    private org.springframework.test.web.servlet.assertj.MvcTestResult rename(String body, RequestPostProcessor who) {
        return mvc.patch().uri("/api/v1/me/profile").with(who)
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }
}
