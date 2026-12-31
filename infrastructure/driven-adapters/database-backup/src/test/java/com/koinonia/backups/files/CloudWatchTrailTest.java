package com.koinonia.backups.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.Origin;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Against a small server in the place of AWS. */
class CloudWatchTrailTest {
    private static final Instant AT = Instant.parse("2027-01-04T12:00:00Z");

    private final List<String> bodies = new ArrayList<>();
    private final List<String> headers = new ArrayList<>();
    private HttpServer server;
    private int status = 200;
    private String answer = "{}";

    @BeforeEach
    void aServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", call -> {
            bodies.add(new String(call.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            headers.add(call.getRequestHeaders().getFirst("X-Amz-Target") + " "
                    + call.getRequestHeaders().getFirst("Authorization"));
            final byte[] said = answer.getBytes(StandardCharsets.UTF_8);
            call.sendResponseHeaders(status, said.length);
            call.getResponseBody().write(said);
            call.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void addsOneSignedLineWithEverythingThatIsKnown() {
        trail(server.getAddress().getPort()).keep(event());
        assertThat(headers).singleElement().asString().startsWith("Logs_20140328.PutLogEvents AWS4-HMAC-SHA256 ")
                .contains("/us-east-2/logs/aws4_request");
        final JsonNode sent = JsonMapper.shared().readTree(bodies.getFirst());
        assertThat(sent.path("logGroupName").asString()).isEqualTo("/koinonia/auditoria");
        assertThat(sent.path("logStreamName").asString()).isEqualTo("respaldos");
        final JsonNode line = sent.path("logEvents").path(0);
        assertThat(line.path("timestamp").asLong()).isEqualTo(AT.toEpochMilli());
        final JsonNode said = JsonMapper.shared().readTree(line.path("message").asString());
        assertThat(said.path("event").asString()).isEqualTo("COPY_MADE");
        assertThat(said.path("address").asString()).isEqualTo("10.0.0.1");
        assertThat(said.path("browser").asString()).isEqualTo("Firefox 146");
        assertThat(said.path("device").asString()).isEqualTo("PC de la señora Inés");
        assertThat(said.path("digest").asString()).isEqualTo("abc");
    }

    @Test
    void itNeverStopsWhatWasBeingDone() {
        status = 400;
        assertThatCode(() -> trail(server.getAddress().getPort()).keep(event())).doesNotThrowAnyException();
        status = 200;
        answer = "{\"rejectedLogEventsInfo\":{\"tooOldLogEventEndIndex\":1}}";
        assertThatCode(() -> trail(server.getAddress().getPort()).keep(event())).doesNotThrowAnyException();
        assertThat(bodies).hasSize(2);
        assertThatCode(() -> trail(1).keep(event())).doesNotThrowAnyException();
    }

    private static CloudWatchTrail trail(int port) {
        return new CloudWatchTrail(UrlConnectionHttpClient.create(), StaticCredentialsProvider.create(
                AwsBasicCredentials.create("prueba", "prueba")), JsonMapper.shared(),
                URI.create("http://localhost:" + port + "/"), "us-east-2", "/koinonia/auditoria");
    }

    private static BackupEvent event() {
        return new BackupEvent(UUID.randomUUID(), UUID.randomUUID(), BackupEvent.Kind.COPY_MADE, UUID.randomUUID(),
                AT, new Origin("10.0.0.1", "Mozilla/5.0 (X11; Linux) Firefox/146.0"), "PC de la señora Inés",
                new BackupEvent.CopyFile("copia.p7m", 10, "abc"));
    }
}
