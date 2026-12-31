package com.koinonia.access.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.AccessException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;

/** Against a server that speaks the protocol of Cognito. */
class CognitoCredentialsTest {
    private static final int OK = 200;
    private static final int BAD = 400;
    private final Map<String, String> answers = new HashMap<>();
    private final List<String> received = new ArrayList<>();
    private HttpServer server;
    private CognitoCredentials credentials;
    private CognitoDevices devices;
    private CognitoIdentityProviderClient client;

    @BeforeEach
    void pool() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            final String action = exchange.getRequestHeaders().getFirst("X-Amz-Target").split("\\.")[1];
            received.add(action + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            final String answer = answers.getOrDefault(action, "{}");
            final byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(answer.contains("__type") ? BAD : OK, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        client = CognitoIdentityProviderClient.builder().region(Region.US_EAST_1)
                .endpointOverride(URI.create("http://localhost:" + server.getAddress().getPort()))
                .credentialsProvider(AnonymousCredentialsProvider.create())
                .httpClient(UrlConnectionHttpClient.create()).build();
        credentials = new CognitoCredentials(client, "us-east-1_Test");
        devices = new CognitoDevices(client);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void theAccountIsCreatedWithoutSendingAnything() {
        answers.put("AdminCreateUser", "{\"User\":{\"Username\":\"s1\"}}");
        assertThat(credentials.create("ana@ejemplo.test", "Ana Prueba", "secret")).contains("s1");
        assertThat(received.getFirst()).contains("\"MessageAction\":\"SUPPRESS\"", "\"TemporaryPassword\":\"secret\"",
                "email_verified");
        answers.put("AdminCreateUser", "{\"__type\":\"UsernameExistsException\"}");
        assertThat(credentials.create("ana@ejemplo.test", "Ana Prueba", "secret")).isEmpty();
    }

    @Test
    void onlyWhoHasNotChosenAPasswordGetsAnotherOne() {
        answers.put("AdminGetUser", "{\"Username\":\"s1\",\"UserStatus\":\"FORCE_CHANGE_PASSWORD\"}");
        assertThat(credentials.findUnused("ana@ejemplo.test")).contains("s1");
        assertThat(credentials.isUnused("s1")).isTrue();
        assertThat(credentials.renew("s1", "other")).isTrue();
        assertThat(received.getLast()).startsWith("AdminSetUserPassword").contains("\"Permanent\":false");
        credentials.expire("s1");
        assertThat(received.getLast()).startsWith("AdminSetUserPassword").doesNotContain("other");
        answers.put("AdminGetUser", "{\"Username\":\"s1\",\"UserStatus\":\"CONFIRMED\"}");
        final int before = received.size();
        assertThat(credentials.isUnused("s1")).isFalse();
        assertThat(credentials.renew("s1", "other")).isFalse();
        credentials.expire("s1");
        assertThat(received.subList(before, received.size())).allMatch(call -> call.startsWith("AdminGetUser"));
        assertThat(credentials.findUnused("ana@ejemplo.test")).isEmpty();
        answers.put("AdminGetUser", "{\"__type\":\"UserNotFoundException\"}");
        assertThat(credentials.findUnused("ana@ejemplo.test")).isEmpty();
    }

    @Test
    void everyPhoneOfAPersonIsSignedOut() {
        new CredentialsConfig().cognitoSessions(client, "https://cognito-idp.us-east-2.amazonaws.com/pool")
                .closeAll("s1");
        assertThat(received.getLast()).startsWith("AdminUserGlobalSignOut").contains("s1");
    }

    @Test
    void theAppOfALostPhoneIsRemovedAndThatPhoneIsOut() {
        answers.put("AdminGetUser", "{\"Username\":\"s1\"}");
        assertThat(credentials.removeAuthenticator("s1")).isFalse();
        assertThat(received).hasSize(1);
        answers.put("AdminGetUser", "{\"Username\":\"s1\",\"UserMFASettingList\":[\"SOFTWARE_TOKEN_MFA\"]}");
        assertThat(credentials.removeAuthenticator("s1")).isTrue();
        assertThat(received.get(2)).startsWith("AdminSetUserMFAPreference").contains("\"Enabled\":false");
        assertThat(received.getLast()).startsWith("AdminUserGlobalSignOut").contains("s1");
    }

    @Test
    void whoDidNotConfirmInTimeIsFoundAndDeleted() {
        answers.put("ListUsers", "{\"Users\":[{\"Username\":\"old\",\"UserCreateDate\":1},"
                + "{\"Username\":\"recent\",\"UserCreateDate\":9}]}");
        assertThat(credentials.findUnconfirmed(Instant.ofEpochSecond(5))).containsExactly("old");
        credentials.delete("old");
        assertThat(received.getLast()).startsWith("AdminDeleteUser");
        answers.put("AdminDeleteUser", "{\"__type\":\"UserNotFoundException\"}");
        credentials.delete("old");
    }

    @Test
    void aRefusalIsToldWithoutDetails() {
        answers.put("AdminGetUser", "{\"__type\":\"NotAuthorizedException\"}");
        assertThatThrownBy(() -> credentials.renew("s1", "x")).isInstanceOf(AccessException.class)
                .hasMessageContaining("no respondió");
    }

    @Test
    void theAppOfAPersonIsConfirmedWithItsCode() {
        answers.put("GetUser", "{\"Username\":\"s1\","
                + "\"UserAttributes\":[{\"Name\":\"email\",\"Value\":\"a@e.test\"}]}");
        assertThat(devices.findPending("token")).contains("a@e.test");
        answers.put("AssociateSoftwareToken", "{\"SecretCode\":\"KEY\"}");
        assertThat(devices.begin("token")).isEqualTo("KEY");
        answers.put("VerifySoftwareToken", "{\"__type\":\"EnableSoftwareTokenMFAException\"}");
        assertThat(devices.confirm("token", "000000")).isFalse();
        answers.put("VerifySoftwareToken", "{\"Status\":\"ERROR\"}");
        assertThat(devices.confirm("token", "000000")).isFalse();
        assertThat(received).noneMatch(call -> call.startsWith("SetUserMFAPreference"));
        answers.put("VerifySoftwareToken", "{\"Status\":\"SUCCESS\"}");
        assertThat(devices.confirm("token", "123456")).isTrue();
        assertThat(received.getLast()).startsWith("SetUserMFAPreference").contains("\"Enabled\":true");
        answers.put("GetUser", "{\"Username\":\"s1\",\"UserAttributes\":[],"
                + "\"UserMFASettingList\":[\"SOFTWARE_TOKEN_MFA\"]}");
        assertThat(devices.findPending("token")).isEmpty();
    }

    @Test
    void thePoolComesFromTheIssuer() {
        assertThat(CredentialsConfig.UserPool.of("https://cognito-idp.us-east-1.amazonaws.com/us-east-1_Ab1"))
                .isEqualTo(new CredentialsConfig.UserPool("us-east-1", "us-east-1_Ab1"));
        assertThatThrownBy(() -> CredentialsConfig.UserPool.of("https://id.test"))
                .isInstanceOf(IllegalStateException.class);
    }
}
