package com.koinonia.notices.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.PushSender.Outcome;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class FirebasePushTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");
    private static final String TOKEN = "https://oauth.test/token";
    private static final String SEND = "https://fcm.googleapis.com/v1/projects/church-test/messages:send";
    private static final String GRANTED = "{\"access_token\":\"t\",\"expires_in\":3600}";

    private final Notice notice = Notice.send(UUID.randomUUID(), NoticeKind.URGENT_REPORT, NOW);
    private KeyPair pair;
    private MockRestServiceServer google;
    private FirebasePush push;

    @BeforeEach
    void aKeyMadeForTheTest() throws Exception {
        final KeyPairGenerator keys = KeyPairGenerator.getInstance("RSA");
        keys.initialize(2048);
        pair = keys.generateKeyPair();
        final RestClient.Builder http = RestClient.builder();
        google = MockRestServiceServer.bindTo(http).build();
        push = new FirebasePush(http, key(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void asksForAccessOnceAndSendsOnlyTheNeutralWords() {
        google.expect(requestTo(TOKEN)).andRespond(withSuccess(GRANTED, MediaType.APPLICATION_JSON));
        google.expect(requestTo(SEND)).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer t"))
                .andExpect(content().json("""
                        {"message":{"token":"phone","notification":{"title":"Denuncia urgente",
                         "body":"Hay una denuncia urgente por revisar."},"data":{"kind":"URGENT_REPORT"},
                         "android":{"priority":"HIGH","notification":{"channel_id":"avisos","tag":"%s"}}}}"""
                        .formatted(notice.id())))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        google.expect(requestTo(SEND)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThat(push.isEnabled()).isTrue();
        assertThat(push.send("phone", notice)).isEqualTo(Outcome.SENT);
        assertThat(push.send("other", notice)).isEqualTo(Outcome.SENT);
        google.verify();
    }

    @Test
    void tellsApartAPhoneThatIsGoneFromAServiceThatFails() {
        google.expect(requestTo(TOKEN)).andRespond(withSuccess(GRANTED, MediaType.APPLICATION_JSON));
        google.expect(requestTo(SEND)).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .body("{\"error\":{\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}"));
        google.expect(requestTo(SEND)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        google.expect(requestTo(SEND)).andRespond(withException(new IOException("silence")));
        google.expect(requestTo(SEND)).andRespond(withServerError());
        google.expect(requestTo(TOKEN)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        assertThat(push.send("phone", notice)).isEqualTo(Outcome.GONE);
        assertThat(push.send("phone", notice)).isEqualTo(Outcome.REFUSED);
        assertThat(push.send("phone", notice)).isEqualTo(Outcome.UNAVAILABLE);
        assertThat(push.send("phone", notice)).isEqualTo(Outcome.UNAVAILABLE);
        // After a refusal it asks for access again, and a bad key is not the fault of the phone.
        assertThat(push.send("phone", notice)).isEqualTo(Outcome.UNAVAILABLE);
        google.verify();
    }

    @Test
    void signsWithTheKeyAndNeverShowsIt() throws Exception {
        final String[] parts = key().assertion(NOW).split("\\.");
        final Signature check = Signature.getInstance("SHA256withRSA");
        check.initVerify(pair.getPublic());
        check.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8));
        assertThat(check.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
        assertThat(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8))
                .contains("firebase.messaging", "sender@church.test", TOKEN);

        final String wrong = Base64.getEncoder().encodeToString("{\"private_key\":\"secret\"}".getBytes());
        for (final String bad : new String[] {"no", wrong, "e30="}) {
            assertThatThrownBy(() -> FirebaseKey.read(bad)).isInstanceOf(IllegalStateException.class)
                    .hasMessageNotContaining("secret");
        }
    }

    @Test
    void withoutAKeyNothingIsSent() {
        final var none = new PushConfig().pushSender(" ", Clock.systemUTC());
        assertThat(none.isEnabled()).isFalse();
        assertThat(none.send("phone", notice)).isEqualTo(Outcome.UNAVAILABLE);
    }

    private FirebaseKey key() {
        final String body = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        final String label = "PRIVATE KEY-----";
        final String json = "{\"project_id\":\"church-test\",\"client_email\":\"sender@church.test\",\"token_uri\":\""
                + TOKEN + "\",\"private_key\":\"-----BEGIN " + label + "\\n" + body + "\\n-----END " + label + "\\n\"}";
        return FirebaseKey.read(Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8)));
    }
}
