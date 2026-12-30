package com.koinonia.assistant.language;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.ThinkingConfigDisabled;
import com.anthropic.models.messages.Usage;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Tokens;
import com.koinonia.assistant.model.gateways.LanguageModel;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Anthropic. The log never has what someone asked. */
class Claude implements Company {
    private static final Logger LOG = LoggerFactory.getLogger(Claude.class);
    private final AnthropicClient client;

    Claude(AnthropicClient client) {
        this.client = client;
    }

    /** The company itself cannot write anything but a choice. The server checks it again. */
    private static JsonOutputFormat shape(Prompt prompt) {
        return JsonOutputFormat.builder().schema(JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(Map.of("choice",
                        Map.of("type", "string", "enum", prompt.choices()))))
                .putAdditionalProperty("required", JsonValue.from(List.of("choice")))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false)).build()).build();
    }

    @Override
    public Reply ask(String model, Prompt prompt) {
        final MessageCreateParams params = MessageCreateParams.builder().model(model)
                .maxTokens(LanguageModel.ANSWER_TOKENS)
                .system(prompt.rules() + "\n\n" + prompt.texts())
                .thinking(ThinkingConfigDisabled.builder().build())
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).format(shape(prompt)).build())
                .addUserMessage(prompt.question()).build();
        try {
            return read(prompt, client.messages().create(params));
        } catch (AnthropicServiceException refused) {
            LOG.warn("Anthropic refused a question: {}", refused.statusCode());
            return Reply.without(Reply.Outcome.REFUSED);
        } catch (AnthropicException silent) {
            LOG.warn("Anthropic did not answer: {}", silent.getClass().getSimpleName());
            return Reply.without(Reply.Outcome.SILENT);
        }
    }

    @Override
    public LanguageModel.Check check(String model) {
        try {
            client.models().retrieve(model);
            return LanguageModel.Check.KNOWN;
        } catch (UnauthorizedException | PermissionDeniedException wrong) {
            return LanguageModel.Check.REFUSED;
        } catch (AnthropicException unknown) {
            LOG.warn("Anthropic did not check a key: {}", unknown.getClass().getSimpleName());
            return LanguageModel.Check.SILENT;
        }
    }

    private static Reply read(Prompt prompt, Message message) {
        final Usage usage = message.usage();
        final Tokens tokens = new Tokens(usage.inputTokens(), usage.cacheReadInputTokens().orElse(0L),
                usage.cacheCreationInputTokens().orElse(0L), usage.outputTokens());
        // It may decline, or stop before the end. Neither is an answer.
        if (!message.stopReason().filter(StopReason.END_TURN::equals).isPresent()) {
            LOG.info("Anthropic stopped a question: {}", message.stopReason().map(StopReason::toString).orElse("-"));
            return new Reply(Reply.Outcome.USELESS, null, tokens);
        }
        return Written.read(message.content().stream().flatMap(block -> block.text().stream())
                .map(block -> block.text()).collect(Collectors.joining()), prompt, tokens);
    }
}
