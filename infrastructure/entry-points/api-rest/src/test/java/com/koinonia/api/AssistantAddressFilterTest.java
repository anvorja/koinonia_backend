package com.koinonia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class AssistantAddressFilterTest {
    private static final String ASK = "/api/v1/me/assistant/questions";

    private final SecurityErrorHandlers errors = new SecurityErrorHandlers(new JsonMapper());
    private final AssistantAddressFilter filter =
            new AssistantAddressFilter(new AddressCounter(() -> 90_000), 2, errors);

    @Test
    void manyAccountsFromOneAddressAlsoHaveALimit() throws Exception {
        assertThat(send("POST", ASK, "203.0.113.7")).isEqualTo(200);
        assertThat(send("POST", ASK, "203.0.113.7")).isEqualTo(200);
        assertThat(send("POST", ASK, "203.0.113.7")).isEqualTo(429);
        assertThat(send("POST", ASK, "203.0.113.7")).isEqualTo(429);
        assertThat(send("POST", ASK, "203.0.113.8")).isEqualTo(200);
        assertThat(send("GET", ASK, "203.0.113.7")).isEqualTo(200);
        assertThat(send("POST", "/api/v1/me/assistant/requests", "203.0.113.7")).isEqualTo(200);
    }

    @Test
    void theLimitIsPositive() {
        assertThatThrownBy(() -> new AssistantAddressFilter(0, errors)).isInstanceOf(IllegalArgumentException.class);
    }

    private int send(String method, String path, String address) throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(address);
        final MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }
}
