package com.koinonia.assistant.language;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Reply.Outcome;
import com.koinonia.assistant.model.Tokens;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class CompaniesTest {
    private static final Prompt PROMPT = new Prompt("reglas", "agenda", "<pregunta>hora</pregunta>");
    private static final String CHAT = DeepSeek.URL + "/chat/completions";
    private static final String KNOWN = "{\"known\":true,\"answer\":\"A las 10\",\"source\":\"Agenda\"}";
    private static final Answer TEN = new Answer(Answer.Kind.ANSWERED, "A las 10", "Agenda");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void deepSeekIsAskedWithoutItsReasoning() {
        final RestClient.Builder http = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(http).build();
        final DeepSeek company = new DeepSeek(http, "key");
        server.expect(requestTo(CHAT)).andExpect(header("Authorization", "Bearer key"))
                .andExpect(jsonPath("$.model").value("deepseek-flash"))
                .andExpect(jsonPath("$.thinking.type").value("disabled"))
                .andExpect(jsonPath("$.response_format.type").value("json_object"))
                .andExpect(jsonPath("$.messages[0].content").value("reglas\n\nagenda"))
                .andExpect(jsonPath("$.messages[1].content").value(PROMPT.question()))
                .andRespond(withSuccess(completion(KNOWN, "stop"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(CHAT)).andRespond(withSuccess(completion(KNOWN, "length"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(CHAT)).andRespond(withStatus(HttpStatus.PAYMENT_REQUIRED));
        server.expect(requestTo(CHAT)).andRespond(withException(new IOException("slow")));
        server.expect(requestTo(CHAT)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(DeepSeek.URL + "/user/balance")).andRespond(withSuccess("""
                {"is_available":true,"balance_infos":[{"currency":"USD","total_balance":"4.20",
                 "granted_balance":"0.00","topped_up_balance":"4.20"}]}""", MediaType.APPLICATION_JSON));
        server.expect(requestTo(DeepSeek.URL + "/user/balance")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        final Tokens used = new Tokens(30, 70, 0, 9);
        assertThat(ask(company)).isEqualTo(new Reply(Outcome.ANSWERED, TEN, used));
        assertThat(ask(company)).isEqualTo(new Reply(Outcome.USELESS, null, used));
        assertThat(ask(company)).isEqualTo(Reply.without(Outcome.REFUSED));
        assertThat(ask(company)).isEqualTo(Reply.without(Outcome.SILENT));
        assertThat(ask(company)).isEqualTo(Reply.without(Outcome.SILENT));
        assertThat(company.balance()).contains("4.20 USD");
        assertThat(company.balance()).isEmpty();
        server.verify();
    }

    @Test
    void claudeIsAskedWithTheOfficialLibrary() throws IOException {
        final AtomicReference<String> asked = new AtomicReference<>();
        final AtomicReference<String> answer = new AtomicReference<>(message(KNOWN, "end_turn"));
        final AtomicReference<Integer> status = new AtomicReference<>(200);
        final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/messages", exchange -> {
            asked.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            final byte[] body = answer.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status.get(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        final Claude company = new Claude(AnthropicOkHttpClient.builder().apiKey("key").maxRetries(0)
                .timeout(Duration.ofSeconds(5)).baseUrl("http://localhost:" + server.getAddress().getPort()).build());
        try {
            final Tokens used = new Tokens(30, 70, 5, 9);
            assertThat(ask(company, AssistantModel.CLAUDE_HAIKU)).isEqualTo(new Reply(Outcome.ANSWERED, TEN, used));
            assertThat(asked.get()).contains("\"claude-haiku-5-5\"", "\"ephemeral\"", "\"json_schema\"",
                    "\"effort\":\"low\"", "reglas", "agenda", "hora");
            answer.set(message("", "refusal"));
            assertThat(ask(company, AssistantModel.CLAUDE_HAIKU)).isEqualTo(new Reply(Outcome.USELESS, null, used));
            status.set(429);
            answer.set("{\"type\":\"error\",\"error\":{\"type\":\"rate_limit_error\",\"message\":\"slow\"}}");
            assertThat(ask(company, AssistantModel.CLAUDE_HAIKU)).isEqualTo(Reply.without(Outcome.REFUSED));
        } finally {
            server.stop(0);
        }
        assertThat(ask(company, AssistantModel.CLAUDE_HAIKU)).isEqualTo(Reply.without(Outcome.SILENT));
        assertThat(company.balance()).isEmpty();
    }

    @Test
    void whatCannotBeReadIsNeverShown() {
        assertThat(Written.read("{\"known\":false,\"answer\":\"\",\"source\":\"\"}", Tokens.NONE).answer())
                .isEqualTo(Answer.UNKNOWN);
        assertThat(Written.read("{\"known\":true,\"answer\":\"Sí\",\"source\":\" \"}", Tokens.NONE).answer().source())
                .isNull();
        for (final String wrong : new String[]{null, "", "hola", "{}", "{\"known\":true}",
            "{\"known\":true,\"answer\":\" \"}",
            "{\"known\":true,\"answer\":\"" + "a".repeat(2001) + "\"}"}) {
            assertThat(Written.read(wrong, Tokens.NONE).outcome()).isEqualTo(Outcome.USELESS);
        }
    }

    @Test
    void withoutAKeyNobodyIsAsked() {
        final Companies none = (Companies) new LanguageConfig().languageModel("", " ");
        assertThat(none.isReady(AssistantModel.CLAUDE_HAIKU)).isFalse();
        assertThat(none.ask(AssistantModel.CLAUDE_HAIKU, PROMPT)).isEqualTo(Reply.without(Outcome.REFUSED));
        assertThat(none.balance(AssistantModel.DEEPSEEK_FLASH)).isEmpty();
        final Companies both = (Companies) new LanguageConfig().languageModel("a", "b");
        assertThat(both.ready()).containsOnlyKeys(AssistantModel.values());
    }

    private static Reply ask(Company company) {
        return ask(company, AssistantModel.DEEPSEEK_FLASH);
    }

    private static Reply ask(Company company, AssistantModel model) {
        return company.ask(model.id(), PROMPT);
    }

    private static String completion(String content, String reason) {
        return JSON.writeValueAsString(Map.of("choices", new Object[]{Map.of("message", Map.of("content", content),
                "finish_reason", reason)}, "usage", Map.of("prompt_cache_miss_tokens", 30,
                "prompt_cache_hit_tokens", 70, "completion_tokens", 9)));
    }

    private static String message(String text, String reason) {
        return JSON.writeValueAsString(Map.of("id", "msg_1", "type", "message", "role", "assistant", "model",
                "claude-haiku-5-5", "content", new Object[]{Map.of("type", "text", "text", text)},
                "stop_reason", reason, "usage", Map.of("input_tokens", 30, "output_tokens", 9,
                        "cache_read_input_tokens", 70, "cache_creation_input_tokens", 5)));
    }
}
