package com.koinonia.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import tools.jackson.databind.json.JsonMapper;

class SignedInGuardTest {
    private static final Instant NOW = Instant.parse("2027-01-04T12:00:00Z");
    private final SignedInGuard guard = new SignedInGuard(new AddressCounter(NOW::toEpochMilli), 2,
            Duration.ofHours(12), new SecurityErrorHandlers(new JsonMapper()), Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @Test
    void oneAccountDoesNotTakeTheServerFromTheOthers() throws Exception {
        assertThat(asks("ana")).isTrue();
        assertThat(asks("ana")).isTrue();
        assertThat(asks("ana")).isFalse();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(asks("luz")).isTrue();
        assertThat(guard.preHandle(new MockHttpServletRequest(), response, this)).isTrue();
    }

    @Test
    void aSessionOfTheWebEndsAlthoughItNeverStoppedBeingUsed() throws Exception {
        assertThat(guard.preHandle(web("/api/v1/me", 11), response, this)).isTrue();
        final MockHttpServletRequest old = web("/api/v1/me", 13);
        old.getSession();
        assertThat(guard.preHandle(old, response, this)).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(old.getSession(false)).isNull();
        final MockHttpServletResponse again = new MockHttpServletResponse();
        assertThat(guard.preHandle(web("/bff/session", 13), again, this)).isFalse();
        assertThat(again.getRedirectedUrl()).isEqualTo("/bff/session");
    }

    private boolean asks(String who) throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest();
        request.setUserPrincipal(() -> who);
        return guard.preHandle(request, response, this);
    }

    private static MockHttpServletRequest web(String path, int hours) {
        final Instant since = NOW.minus(Duration.ofHours(hours));
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setUserPrincipal(new TestingAuthenticationToken(new DefaultOidcUser(List.of(), new OidcIdToken("x",
                since, NOW, Map.of("sub", "ana", "auth_time", since))), null));
        return request;
    }
}
