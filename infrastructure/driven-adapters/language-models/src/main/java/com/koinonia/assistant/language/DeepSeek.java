package com.koinonia.assistant.language;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Tokens;
import com.koinonia.assistant.model.gateways.LanguageModel;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** DeepSeek, without its reasoning. The log never has what someone asked. */
class DeepSeek implements Company {
    static final String URL = "https://api.deepseek.com";
    private static final Logger LOG = LoggerFactory.getLogger(DeepSeek.class);
    private static final String TYPE = "type";
    private static final String ROLE = "role";
    private static final String CONTENT = "content";

    private final RestClient http;

    DeepSeek(RestClient.Builder http, String key) {
        this.http = http.baseUrl(URL).defaultHeaders(headers -> headers.setBearerAuth(key)).build();
    }

    @Override
    public Reply ask(String model, Prompt prompt) {
        final Map<String, Object> body = Map.of("model", model, "max_tokens", LanguageModel.ANSWER_TOKENS,
                "thinking", Map.of(TYPE, "disabled"), "response_format", Map.of(TYPE, "json_object"),
                "messages", List.of(
                        Map.of(ROLE, "system", CONTENT, prompt.rules() + "\n\n" + prompt.texts()),
                        Map.of(ROLE, "user", CONTENT, prompt.question())));
        try {
            return read(prompt, http.post().uri("/chat/completions").contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().body(Completion.class));
        } catch (RestClientResponseException refused) {
            LOG.warn("DeepSeek refused a question: {}", refused.getStatusCode());
            return Reply.without(Reply.Outcome.REFUSED);
        } catch (RestClientException silent) {
            LOG.warn("DeepSeek did not answer: {}", silent.getClass().getSimpleName());
            return Reply.without(Reply.Outcome.SILENT);
        }
    }

    private static Reply read(Prompt prompt, Completion completion) {
        if (completion == null || completion.usage() == null || completion.choices() == null
                || completion.choices().isEmpty()) {
            return Reply.without(Reply.Outcome.SILENT);
        }
        final Tokens tokens = new Tokens(completion.usage().fresh(), completion.usage().cached(), 0,
                completion.usage().written());
        final Choice choice = completion.choices().getFirst();
        if (!"stop".equals(choice.finishReason())) {
            LOG.info("DeepSeek stopped a question: {}", choice.finishReason());
            return new Reply(Reply.Outcome.USELESS, null, tokens);
        }
        return Written.read(choice.message().content(), prompt, tokens);
    }

    @Override
    public Optional<String> balance() {
        try {
            final Balance balance = http.get().uri("/user/balance").retrieve().body(Balance.class);
            return Optional.ofNullable(balance).map(Balance::infos).map(infos -> infos.stream()
                    .map(each -> each.total() + " " + each.currency()).collect(Collectors.joining(", ")))
                    .filter(text -> !text.isBlank());
        } catch (RestClientException unknown) {
            LOG.warn("DeepSeek did not say its balance: {}", unknown.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @Override
    public LanguageModel.Check check(String model) {
        try {
            http.get().uri("/user/balance").retrieve().toBodilessEntity();
            return LanguageModel.Check.KNOWN;
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden wrong) {
            return LanguageModel.Check.REFUSED;
        } catch (RestClientException unknown) {
            LOG.warn("DeepSeek did not check a key: {}", unknown.getClass().getSimpleName());
            return LanguageModel.Check.SILENT;
        }
    }

    private record Completion(List<Choice> choices, Used usage) {
    }

    private record Choice(Said message, @JsonProperty("finish_reason") String finishReason) {
    }

    private record Said(String content) {
    }

    private record Used(@JsonProperty("prompt_cache_miss_tokens") long fresh,
                        @JsonProperty("prompt_cache_hit_tokens") long cached,
                        @JsonProperty("completion_tokens") long written) {
    }

    private record Balance(@JsonProperty("balance_infos") List<Info> infos) {
    }

    private record Info(String currency, @JsonProperty("total_balance") String total) {
    }
}
