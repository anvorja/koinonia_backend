package com.koinonia.assistant.language;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.gateways.LanguageModel;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
class LanguageConfig {
    private static final Duration CONNECT = Duration.ofSeconds(3);
    /** Less than what the front door of the site waits. Nothing is repeated: the person may ask again. */
    private static final Duration READ = Duration.ofSeconds(25);

    @Bean
    LanguageModel languageModel(@Value("${koinonia.assistant.anthropic-key:}") String anthropic,
                                @Value("${koinonia.assistant.deepseek-key:}") String deepSeek) {
        final Map<AssistantModel, Company> ready = new EnumMap<>(AssistantModel.class);
        if (!anthropic.isBlank()) {
            ready.put(AssistantModel.CLAUDE_HAIKU, new Claude(AnthropicOkHttpClient.builder().apiKey(anthropic.strip())
                    .timeout(READ).maxRetries(0).build()));
        }
        if (!deepSeek.isBlank()) {
            final JdkClientHttpRequestFactory requests =
                    new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT).build());
            requests.setReadTimeout(READ);
            ready.put(AssistantModel.DEEPSEEK_FLASH,
                    new DeepSeek(RestClient.builder().requestFactory(requests), deepSeek.strip()));
        }
        return new Companies(ready);
    }
}
