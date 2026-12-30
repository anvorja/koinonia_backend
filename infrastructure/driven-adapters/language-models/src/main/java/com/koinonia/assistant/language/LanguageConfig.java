package com.koinonia.assistant.language;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.gateways.LanguageModel;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.ssm.SsmClient;

@Configuration
class LanguageConfig {
    private static final Duration CONNECT = Duration.ofSeconds(3);
    /** Less than what the front door of the site waits. Nothing is repeated: the person may ask again. */
    private static final Duration READ = Duration.ofSeconds(25);
    private static final Duration READ_KEY = Duration.ofSeconds(5);

    /** @param path where AWS keeps the keys; without it they come from the configuration, for development */
    @Bean
    LanguageModel languageModel(@Value("${koinonia.assistant.keys-path:}") String path,
                                @Value("${koinonia.assistant.keys-region:}") String region,
                                @Value("${koinonia.assistant.anthropic-key:}") String anthropic,
                                @Value("${koinonia.assistant.deepseek-key:}") String deepSeek) {
        final Vault vault = path.isBlank()
                ? new Vault.InMemory(new HashMap<>(Map.of("ANTHROPIC_API_KEY", anthropic,
                        "DEEPSEEK_API_KEY", deepSeek)))
                // The permission comes from the role of the server.
                : new ParameterVault(SsmClient.builder().region(Region.of(region)).httpClientBuilder(
                        UrlConnectionHttpClient.builder().connectionTimeout(CONNECT).socketTimeout(READ_KEY)).build(),
                        path);
        return new Companies(vault, Map.of(AssistantModel.CLAUDE_HAIKU, LanguageConfig::claude,
                AssistantModel.DEEPSEEK_FLASH, LanguageConfig::deepSeek));
    }

    private static Company claude(String key) {
        return new Claude(AnthropicOkHttpClient.builder().apiKey(key).timeout(READ).maxRetries(0).build());
    }

    private static Company deepSeek(String key) {
        final JdkClientHttpRequestFactory requests =
                new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT).build());
        requests.setReadTimeout(READ);
        return new DeepSeek(RestClient.builder().requestFactory(requests), key);
    }
}
