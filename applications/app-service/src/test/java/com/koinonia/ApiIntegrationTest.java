package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** The whole application against a real PostgreSQL; only the identity provider is replaced. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "DB_URL=unused", "DB_USERNAME=unused", "DB_PASSWORD=unused",
    "WEB_CLIENT_ID=web", "WEB_CLIENT_SECRET=test-only", "MOBILE_CLIENT_ID=mobile",
    "IDENTITY_PROVIDER=KEYCLOAK", "IDENTITY_ISSUER_URI=https://id.test", "IDENTITY_LOGOUT_URI=https://id.test/logout",
    "WEB_BASE_URL=https://app.test",
    "spring.security.oauth2.client.registration.koinonia.provider=fake",
    "spring.security.oauth2.client.provider.fake.authorization-uri=https://id.test/auth",
    "spring.security.oauth2.client.provider.fake.token-uri=https://id.test/token",
    "spring.security.oauth2.client.provider.fake.jwk-set-uri=https://id.test/keys",
    "spring.flyway.locations=classpath:db/migration,classpath:db/seed"})
class ApiIntegrationTest {
    private static final String MEMBER = "0193f000-0000-7000-9000-000000000001";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.6").asCompatibleSubstituteFor("postgres"));

    @Autowired
    private MockMvcTester mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder tokens;

    @BeforeEach
    void aTokenIsItsSubject() {
        when(tokens.decode(anyString())).thenAnswer(call -> {
            final String subject = call.getArgument(0);
            if ("invalid".equals(subject)) {
                throw new BadJwtException("bad");
            }
            return Jwt.withTokenValue(subject).header("alg", "RS256").subject(subject).build();
        });
    }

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

    private static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }
}
