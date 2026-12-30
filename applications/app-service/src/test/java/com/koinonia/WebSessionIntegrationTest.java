package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.access.model.gateways.WebSessions;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.TestPropertySource;

/**
 * The session is only in the database: nothing of it is left in the memory of the server between requests. Over real
 * HTTP, because the simulated requests replace the protection against forged requests.
 */
@TestPropertySource(properties = "LIMIT_ANONYMOUS_PER_MINUTE=5")
class WebSessionIntegrationTest extends IntegrationTest {
    @Autowired
    private SessionRepository<? extends Session> sessions;
    @Autowired
    private WebSessions browsers;
    @LocalServerPort
    private int port;

    @Test
    void whoeverSignedInIsReadFromTheDatabaseAndIsNotCountedAsAnonymous() throws Exception {
        final String cookie = signIn(sessions, "session-owner");
        for (int i = 0; i < 8; i++) {
            final var answer = get("/bff/session", "10.0.0.1", cookie);
            assertThat(answer.statusCode()).isEqualTo(200);
            assertThat(answer.body()).contains("\"authenticated\":true");
        }
        assertThat(get("/api/v1/me", "10.0.0.1", cookie).statusCode()).isEqualTo(200);
    }

    @Test
    void signingOutDeletesTheSession() throws Exception {
        final String cookie = signIn(sessions, "session-leaver");
        final var answer = send(to("/logout", "10.0.0.2", cookie + "; XSRF-TOKEN=known")
                .header("X-XSRF-TOKEN", "known").POST(HttpRequest.BodyPublishers.noBody()));
        assertThat(answer.statusCode()).isEqualTo(302);
        assertThat(get("/api/v1/me", "10.0.0.2", cookie).statusCode()).isEqualTo(401);
    }

    @Test
    void beforeANewPasswordEveryBrowserIsClosedAndOnlyOfThatPerson() throws Exception {
        final String here = signIn(sessions, "session-password");
        final String there = signIn(sessions, "session-password");
        final String other = signIn(sessions, "session-neighbour");
        browsers.closeAll("session-password");
        assertThat(get("/api/v1/me", "10.0.0.7", here).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/me", "10.0.0.7", there).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/me", "10.0.0.7", other).statusCode()).isEqualTo(200);
    }

    @Test
    void aSessionThatCannotBeReadAsksToSignInAgain() throws Exception {
        final String cookie = signIn(sessions, "session-broken");
        jdbc.sql("""
                UPDATE access.web_session_attributes SET attribute_bytes = '\\x00'
                WHERE session_primary_id = (SELECT primary_id FROM access.web_session WHERE principal_name = :name)
                """).param("name", "session-broken").update();
        assertThat(get("/api/v1/me", "10.0.0.3", cookie).statusCode()).isEqualTo(401);
    }

    @Test
    void visitorsHaveNoSessionUntilTheyStartToSignIn() throws Exception {
        assertThat(get("/bff/session", "10.0.0.4", "").headers().allValues("Set-Cookie"))
                .noneMatch(value -> value.startsWith("KOINONIA_SESSION"));
        assertThat(get("/api/v1/me", "10.0.0.4", "").headers().allValues("Set-Cookie"))
                .noneMatch(value -> value.startsWith("KOINONIA_SESSION"));
        assertThat(get("/oauth2/authorization/koinonia", "10.0.0.4", "").headers().allValues("Set-Cookie"))
                .filteredOn(value -> value.startsWith("KOINONIA_SESSION=")).singleElement().asString()
                .contains("Secure", "HttpOnly", "SameSite=Lax");
    }

    /** What another site can do: the browser adds the session cookie, but that site cannot read the CSRF one. */
    @Test
    void aRequestForgedFromAnotherSiteChangesNothing() throws Exception {
        final String cookie = signIn(sessions, "session-victim");
        for (final String cookies : List.of(cookie, cookie + "; XSRF-TOKEN=known")) {
            for (final String type : List.of("text/plain", "application/x-www-form-urlencoded", "application/json")) {
                final var forged = to("/api/v1/me/profile", "10.0.0.5", cookies).header("Content-Type", type)
                        .header("Origin", "https://evil.test")
                        .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"displayName\":\"Robado\"}"));
                assertThat(send(forged).statusCode()).isEqualTo(403);
            }
        }
        final var allowed = to("/api/v1/me", "10.0.0.6", "").header("Origin", "https://evil.test").GET();
        assertThat(send(allowed).headers().map()).doesNotContainKey("access-control-allow-origin");
    }

    @Test
    void anExpiredOrInventedSessionIsNobody() throws Exception {
        final String cookie = signIn(sessions, "session-expired");
        assertThat(get("/api/v1/me", "10.0.0.7", cookie).statusCode()).isEqualTo(200);
        jdbc.sql("UPDATE access.web_session SET expiry_time = 1, last_access_time = 0 WHERE principal_name = :name")
                .param("name", "session-expired").update();
        assertThat(get("/api/v1/me", "10.0.0.7", cookie).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/me", "10.0.0.7", "KOINONIA_SESSION=JyBPUiAnMSc9JzE=").statusCode()).isEqualTo(401);
    }

    /** Whoever has a stolen session loses it at once when the office suspends the account. */
    @Test
    void suspendingAnAccountStopsItsOpenSessions() throws Exception {
        final String leader = "0193f000-0000-7000-9000-000000000005";
        final String cookie = signIn(sessions, leader);
        assertThat(get("/api/v1/me/data", "10.0.0.8", cookie).statusCode()).isEqualTo(200);
        status("SUSPENDED", leader);
        try {
            assertThat(get("/api/v1/me/data", "10.0.0.8", cookie).statusCode()).isEqualTo(403);
        } finally {
            status("ACTIVE", leader);
        }
    }

    private void status(String status, String subject) {
        jdbc.sql("UPDATE access.account SET status = :status WHERE identity_subject = :subject")
                .param("status", status).param("subject", subject).update();
    }

    private HttpResponse<String> get(String path, String address, String cookies) throws Exception {
        return send(to(path, address, cookies).GET());
    }

    private HttpRequest.Builder to(String path, String address, String cookies) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("X-Forwarded-For", address).header("Cookie", cookies);
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private static <S extends Session> String signIn(SessionRepository<S> sessions, String subject) {
        final var authorities = List.of(new SimpleGrantedAuthority("OIDC_USER"));
        final var token = new OidcIdToken("id-token", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", subject));
        final S session = sessions.createSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new OAuth2AuthenticationToken(new DefaultOidcUser(authorities, token),
                        authorities, "koinonia")));
        sessions.save(session);
        return "KOINONIA_SESSION="
                + Base64.getEncoder().encodeToString(session.getId().getBytes(StandardCharsets.UTF_8));
    }
}
