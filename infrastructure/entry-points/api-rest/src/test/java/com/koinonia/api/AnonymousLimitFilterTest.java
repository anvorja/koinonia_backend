package com.koinonia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import tools.jackson.databind.json.JsonMapper;

class AnonymousLimitFilterTest {
    private static final String EVENTS = "/api/v1/events";
    private static final String HOME = "203.0.113.7";

    private long now = 90_000;
    private final SecurityErrorHandlers errors = new SecurityErrorHandlers(new JsonMapper());
    private final AnonymousLimitFilter filter =
            new AnonymousLimitFilter(new AddressCounter(() -> now), 2, "https://app.test", errors);

    @Test
    void oneAddressWaitsUntilTheNextMinuteAndTheOthersDoNot() throws Exception {
        assertThat(send(from(HOME, EVENTS)).getStatus()).isEqualTo(200);
        assertThat(send(from(HOME, EVENTS)).getStatus()).isEqualTo(200);
        final MockHttpServletResponse stopped = send(from(HOME, EVENTS));
        assertThat(stopped.getStatus()).isEqualTo(429);
        assertThat(stopped.getHeader("Retry-After")).isEqualTo("30");
        assertThat(stopped.getContentAsString()).contains("TOO_MANY_REQUESTS");
        assertThat(send(from("203.0.113.8", EVENTS)).getStatus()).isEqualTo(200);
        now = 120_000;
        assertThat(send(from(HOME, EVENTS)).getStatus()).isEqualTo(200);
    }

    @Test
    void theStartOfTheSignInReturnsToThePage() throws Exception {
        send(from(HOME, EVENTS));
        send(from(HOME, EVENTS));
        assertThat(send(from(HOME, "/oauth2/authorization/koinonia")).getRedirectedUrl())
                .isEqualTo("https://app.test/ingresar?error");
    }

    @Test
    void whoSignedInAndTheHealthChecksAreNotCounted() throws Exception {
        for (int i = 0; i < 5; i++) {
            final MockHttpServletRequest web = from(HOME, EVENTS);
            web.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, "someone");
            assertThat(send(web).getStatus()).isEqualTo(200);
            final MockHttpServletRequest mobile = from(HOME, EVENTS);
            mobile.addHeader("Authorization", "Bearer token");
            assertThat(send(mobile).getStatus()).isEqualTo(200);
            assertThat(send(from(HOME, "/actuator/health")).getStatus()).isEqualTo(200);
        }
        final MockHttpServletRequest unfinished = from(HOME, EVENTS);
        unfinished.getSession();
        send(unfinished);
        send(from(HOME, EVENTS));
        assertThat(send(from(HOME, EVENTS)).getStatus()).isEqualTo(429);
    }

    @Test
    void anIpv6ConnectionCannotMultiplyItsAddresses() throws Exception {
        send(from("2001:db8:0:1:0:0:0:1", EVENTS));
        send(from("2001:db8:0:1:0:0:0:2", EVENTS));
        assertThat(send(from("2001:db8:0:1:9:9:9:9", EVENTS)).getStatus()).isEqualTo(429);
        assertThat(send(from("2001:db8:0:2:0:0:0:1", EVENTS)).getStatus()).isEqualTo(200);
    }

    @Test
    void aLimitThatClosesEverythingIsRejected() {
        assertThatThrownBy(() -> new AnonymousLimitFilter(0, "https://app.test", errors))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static MockHttpServletRequest from(String address, String path) {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr(address);
        return request;
    }

    private MockHttpServletResponse send(MockHttpServletRequest request) throws Exception {
        final MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
