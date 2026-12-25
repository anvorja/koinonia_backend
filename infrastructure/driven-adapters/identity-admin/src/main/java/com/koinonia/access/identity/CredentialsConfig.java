package com.koinonia.access.identity;

import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.gateways.CredentialProvider;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(AccountsClientProperties.class)
class CredentialsConfig {
    private static final Duration CONNECT = Duration.ofSeconds(3);
    private static final Duration READ = Duration.ofSeconds(5);

    @Bean
    @ConditionalOnProperty(name = "koinonia.identity.provider", havingValue = "KEYCLOAK")
    CredentialProvider keycloak(AccountsClientProperties client,
                                @Value("${koinonia.identity.issuer-uri}") String issuerUri) {
        final JdkClientHttpRequestFactory requests =
                new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT).build());
        requests.setReadTimeout(READ);
        return new KeycloakCredentials(RestClient.builder().requestFactory(requests), client, issuerUri);
    }

    /** Cognito has the same idea (AdminCreateUser). Until it is written, saying no is better than pretending. */
    @Bean
    @ConditionalOnMissingBean(CredentialProvider.class)
    CredentialProvider notAvailable() {
        return new CredentialProvider() {
            @Override
            public Optional<String> create(String email, String name, String temporaryPassword) {
                throw AccessException.unavailable();
            }

            @Override
            public Optional<String> findUnused(String email) {
                throw AccessException.unavailable();
            }

            @Override
            public boolean renew(String subject, String temporaryPassword) {
                throw AccessException.unavailable();
            }
        };
    }
}
