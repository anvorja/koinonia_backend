package com.koinonia;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.koinonia.access.model.gateways.CredentialProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The whole application against a real PostgreSQL; only the identity provider is replaced. With a real Tomcat, because
 * the session cookie takes its settings from it.
 */
@AutoConfigureMockMvc
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "DB_API_PASSWORD=api-test-only", "ASSISTANT_EVEN_WAIT=false", "POLICIES_KEPT=0s",
    "LIMIT_ACCOUNT_PER_MINUTE=100000",
    "WEB_CLIENT_ID=web", "WEB_CLIENT_SECRET=test-only", "MOBILE_CLIENT_ID=mobile",
    "IDENTITY_PROVIDER=KEYCLOAK", "IDENTITY_ISSUER_URI=https://id.test", "IDENTITY_LOGOUT_URI=https://id.test/logout",
    "WEB_BASE_URL=https://app.test", "SUPER_ADMIN_SUBJECTS=0193f000-0000-7000-9000-000000000013",
    "spring.security.oauth2.client.registration.koinonia.provider=fake",
    "spring.security.oauth2.client.provider.fake.authorization-uri=https://id.test/auth",
    "spring.security.oauth2.client.provider.fake.token-uri=https://id.test/token",
    "spring.security.oauth2.client.provider.fake.jwk-set-uri=https://id.test/keys",
    "spring.flyway.locations=classpath:db/migration,classpath:db/seed"})
abstract class IntegrationTest {
    /** Prefix of the tokens of someone who signed in without a second factor. */
    protected static final String PASSWORD_ONLY = "password-only.";
    /** Prefix of the tokens of someone who has just written their code. */
    protected static final String JUST_NOW = "just-now.";

    static final PostgreSQLContainer DATABASE = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.6").asCompatibleSubstituteFor("postgres"));

    // One database for every test class; Testcontainers removes it when the tests end.
    static {
        DATABASE.start();
    }

    /** As in production: the application never uses the owner of the tables. */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", DATABASE::getJdbcUrl);
        properties.add("DB_USERNAME", DATABASE::getUsername);
        properties.add("DB_PASSWORD", DATABASE::getPassword);
        // The pg_dump of the container, which is of the same version.
        properties.add("BACKUP_COMMAND", () -> docker() + ",exec,-i," + DATABASE.getContainerId() + ",pg_dump");
        properties.add("BACKUP_HOST", () -> "localhost");
    }

    @Autowired
    protected MockMvcTester mvc;
    /** To prepare and look at the data as the owner of the tables. The application has its own user. */
    protected final JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(
            DATABASE.getJdbcUrl(), DATABASE.getUsername(), DATABASE.getPassword()));
    @MockitoBean
    protected CredentialProvider credentials;
    @MockitoBean
    private JwtDecoder tokens;

    @BeforeEach
    void aTokenIsItsSubject() {
        when(tokens.decode(anyString())).thenAnswer(call -> {
            final String subject = call.getArgument(0);
            if ("invalid".equals(subject)) {
                throw new BadJwtException("bad");
            }
            final boolean password = subject.startsWith(PASSWORD_ONLY);
            final Jwt.Builder token = Jwt.withTokenValue(subject).header("alg", "RS256")
                    .claim("acr", password ? "1" : "2")
                    .subject(subject.replace(PASSWORD_ONLY, "").replace(JUST_NOW, ""));
            return (subject.startsWith(JUST_NOW) ? token.claim("auth_time", Instant.now()) : token).build();
        });
    }

    private static String docker() {
        return Stream.of(System.getenv("PATH").split(":")).map(folder -> Path.of(folder, "docker"))
                .filter(Files::isExecutable).findFirst().map(Path::toString).orElse("/docker");
    }

    /** Accepting is only valid for the version that is published now. */
    protected int currentPolicy() {
        return jdbc.sql("SELECT max(version) FROM privacy.policy").query(Integer.class).single();
    }

    protected static RequestPostProcessor bearer(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }
}
