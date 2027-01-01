package com.koinonia.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.json.JsonMapper;

class BodyLimitFilterTest {
    private final BodyLimitFilter filter =
            new BodyLimitFilter(DataSize.ofBytes(10), new SecurityErrorHandlers(new JsonMapper()));
    private int read = -1;
    private final FilterChain reader = (request, response) ->
            read = request.getInputStream().readAllBytes().length;

    @Test
    void aLongBodyIsNotEvenRead() throws Exception {
        assertThat(send(body(11), "application/json").getStatus()).isEqualTo(413);
        assertThat(read).isNegative();
        assertThat(send(body(10), "application/json").getStatus()).isEqualTo(200);
        assertThat(read).isEqualTo(10);
        // The files have their own limit.
        assertThat(send(body(50), "Multipart/form-data; boundary=x").getStatus()).isEqualTo(200);
    }

    @Test
    void theNullCharacterIsRefused() throws Exception {
        final MockHttpServletRequest request = body(1);
        request.setQueryString("text=a%00b");
        assertThat(send(request, "application/json").getStatus()).isEqualTo(400);
        assertThat(JsonRules.isStorable("Ñandú 🙏🏽")).isTrue();
        for (final String text : new String[] {"a\0", "\uD83D", "\uDE4F\uD83D", "\uD83Dx"}) {
            assertThat(JsonRules.isStorable(text)).isFalse();
        }
    }

    @Test
    void whoDoesNotSayHowLongItIsIsCounted() throws Exception {
        send(unknown(10), "application/json");
        assertThat(read).isEqualTo(10);
        assertThatThrownBy(() -> send(unknown(11), "application/json")).isInstanceOf(IOException.class);
        final MockHttpServletRequest slow = unknown(11);
        assertThatThrownBy(() -> filter.doFilter(slow, new MockHttpServletResponse(), (request, response) -> {
            while (request.getInputStream().read() >= 0) {
                read++;
            }
        })).isInstanceOf(IOException.class);
    }

    private MockHttpServletResponse send(MockHttpServletRequest request, String type) throws Exception {
        request.setContentType(type);
        final MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, reader);
        return response;
    }

    private static MockHttpServletRequest body(int length) {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/me");
        request.setContent(new byte[length]);
        return request;
    }

    private static MockHttpServletRequest unknown(int length) {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/me") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        };
        request.setContent(new byte[length]);
        return request;
    }
}
