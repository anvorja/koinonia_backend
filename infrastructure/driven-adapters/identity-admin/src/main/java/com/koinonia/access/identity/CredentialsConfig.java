package com.koinonia.access.identity;

import com.koinonia.access.model.gateways.CredentialProvider;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;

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

    /** Credentials come from the role of the server, never from a key in the configuration. */
    @Bean
    @ConditionalOnProperty(name = "koinonia.identity.provider", havingValue = "COGNITO")
    CredentialProvider cognito(@Value("${koinonia.identity.issuer-uri}") String issuerUri) {
        final UserPool pool = UserPool.of(issuerUri);
        return new CognitoCredentials(CognitoIdentityProviderClient.builder().region(Region.of(pool.region()))
                .httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(CONNECT).socketTimeout(READ))
                .build(), pool.id());
    }

    /** The issuer has both: {@code https://cognito-idp.<region>.amazonaws.com/<pool>}. */
    record UserPool(String region, String id) {
        private static final Pattern ISSUER =
                Pattern.compile("https://cognito-idp\\.([a-z0-9-]+)\\.amazonaws\\.com/([A-Za-z0-9_-]+)");

        static UserPool of(String issuerUri) {
            final Matcher parts = ISSUER.matcher(issuerUri);
            if (!parts.matches()) {
                throw new IllegalStateException("The issuer is not a Cognito user pool");
            }
            return new UserPool(parts.group(1), parts.group(2));
        }
    }
}
