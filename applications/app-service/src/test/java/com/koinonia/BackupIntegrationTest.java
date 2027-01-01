package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** From the code to the file, with a device made with the cryptography of the JDK and a real pg_dump. */
class BackupIntegrationTest extends IntegrationTest {
    private static final String BOSS = "0193f000-0000-7000-9000-000000000013";
    private static final String BACKUPS = "/api/v1/admin/backups";
    private static final String COPY = "{\"name\":\"copia.p7m\"}";
    private static final byte[] HANDLE = {5, 6, 7};
    private static final int UNLOCKED = 0x05;
    private static final int WITH_KEY = 0x45;

    @Autowired
    private SessionRepository<?> sessions;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM backups.device").update();
        jdbc.sql("DELETE FROM backups.permit").update();
        jdbc.sql("DELETE FROM backups.request").update();
        jdbc.sql("DELETE FROM backups.challenge").update();
        jdbc.sql("ALTER TABLE backups.event DISABLE TRIGGER USER").update();
        jdbc.sql("DELETE FROM backups.event").update();
        jdbc.sql("ALTER TABLE backups.event ENABLE TRIGGER USER").update();
    }

    @Test
    void theAppApprovesWhatTheComputerAsked() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        final KeyPair key = generator.generateKeyPair();
        final Cookie computer = signIn(sessions);
        final Cookie thief = signIn(sessions);
        assertThat(app("/devices/question", BOSS, "")).hasStatus(409);
        final byte[] created = client("webauthn.create", question("/devices/question"));
        assertThat(app("/devices", JUST_NOW + BOSS, """
                {"name":"Celular","signed":true,"clientData":"%s","deviceData":"%s","publicKey":"%s","algorithm":-7}"""
                .formatted(text(created), text(ByteBuffer.allocate(37 + 16 + 2 + 3).put(device(WITH_KEY, 0))
                        .put(new byte[16]).putShort((short) 3).put(HANDLE).array()),
                        text(key.getPublic().getEncoded())))).hasStatus(204);
        assertThat(app("/request", JUST_NOW + BOSS, "")).hasStatus(409);

        final MvcTestResult asked = web("/request", computer, "");
        assertThat(asked).hasStatusOk();
        final String number = JsonPath.read(asked.getResponse().getContentAsString(), "$.number");
        final MvcTestResult waiting = mvc.get().uri(BACKUPS + "/request").with(bearer(BOSS)).exchange();
        assertThat(waiting).bodyText().doesNotContain("number").contains("Firefox 146");
        final String id = JsonPath.read(waiting.getResponse().getContentAsString(), "$.request.id");
        assertThat(app("/request/" + id + "/approval", JUST_NOW + BOSS, approval(key, "0" + number, 1)))
                .hasStatus(422);
        final String good = approval(key, number, 2);
        assertThat(app("/request/" + id + "/approval", JUST_NOW + BOSS, good)).hasStatus(204);
        // Heard by someone else, it does not serve again.
        assertThat(app("/request/" + id + "/approval", JUST_NOW + BOSS, good)).hasStatus(409);

        assertThat(app("/copies", JUST_NOW + BOSS, COPY)).hasStatus(409);
        assertThat(web("/copies", thief, COPY)).hasStatus(409);
        final MvcTestResult copy = web("/copies", computer, COPY);
        assertThat(copy).hasStatusOk().hasContentType(MediaType.APPLICATION_OCTET_STREAM);
        final byte[] file = copy.getResponse().getContentAsByteArray();
        assertThat(file).hasSizeGreaterThan(20_000);
        assertThat(new String(file, StandardCharsets.ISO_8859_1)).doesNotContain("PGDMP");
        assertThat(jdbc.sql("SELECT digest FROM backups.event WHERE kind = 'COPY_DELIVERED' AND size = :size")
                .param("size", file.length).query(String.class).single())
                .isEqualTo(HexFormat.of().formatHex(sha256(file)));
        assertThat(jdbc.sql("SELECT count(*) FROM notices.notice WHERE kind = 'BACKUP_MADE'").query(Integer.class)
                .single()).isPositive();
        assertThat(mvc.get().uri(BACKUPS + "/history").with(bearer(BOSS))).bodyJson().satisfies(body -> {
            assertThat(body).extractingPath("$[*].kind").asArray()
                    .containsExactly("COPY_MADE", "PERMITTED", "REFUSED", "REQUESTED", "DEVICE_ADDED");
            assertThat(body).extractingPath("$[0].copy.delivered").isEqualTo(true);
            assertThat(body).extractingPath("$[0].copy.name").isEqualTo("copia.p7m");
            assertThat(body).extractingPath("$[0].device").isEqualTo("Celular");
            assertThat(body).extractingPath("$[0].browser").isEqualTo("Firefox 146");
            assertThat(body).extractingPath("$[0].system").isEqualTo("Linux");
            assertThat(body).extractingPath("$[0].address").isEqualTo("127.0.0.1");
        });
        assertThat(web("/copies", computer, COPY)).hasStatus(429);
        // Not even with the owner of the tables.
        for (final String change : List.of("UPDATE backups.event SET address = 'x'", "DELETE FROM backups.event",
                "TRUNCATE backups.event")) {
            assertThatThrownBy(() -> jdbc.sql(change).update()).hasMessageContaining("never changed");
        }
    }

    private String approval(KeyPair key, String number, int uses) throws Exception {
        final byte[] asked = client("webauthn.get", question("/request/question"));
        final byte[] answered = device(UNLOCKED, uses);
        return """
                {"number":"%s","handle":"%s","clientData":"%s","deviceData":"%s","signature":"%s"}""".formatted(
                number, text(HANDLE), text(asked), text(answered), text(sign(key, answered, asked)));
    }

    /** With the session of a browser. */
    private MvcTestResult web(String path, Cookie session, String body) {
        return post(path, body, csrf(), request -> {
            request.setCookies(session);
            return request;
        });
    }

    private static <S extends Session> Cookie signIn(SessionRepository<S> sessions) {
        final var authorities = List.of(new SimpleGrantedAuthority("SECOND_FACTOR"));
        final var token = new OidcIdToken("id-token", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", BOSS));
        final S session = sessions.createSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new OAuth2AuthenticationToken(new DefaultOidcUser(authorities, token),
                        authorities, "koinonia")));
        sessions.save(session);
        return new Cookie("KOINONIA_SESSION",
                Base64.getEncoder().encodeToString(session.getId().getBytes(StandardCharsets.UTF_8)));
    }

    private MvcTestResult app(String path, String token, String body) {
        return post(path, body, bearer(token));
    }

    private MvcTestResult post(String path, String body, RequestPostProcessor... who) {
        var request = mvc.post().uri(BACKUPS + path).contentType(MediaType.APPLICATION_JSON)
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64; rv:146.0) Gecko/20100101 Firefox/146.0")
                .content(body);
        for (final RequestPostProcessor each : who) {
            request = request.with(each);
        }
        return request.exchange();
    }

    private String question(String path) throws Exception {
        return JsonPath.read(app(path, JUST_NOW + BOSS, "").getResponse().getContentAsString(), "$.challenge");
    }

    private static byte[] client(String type, String challenge) {
        return "{\"type\":\"%s\",\"challenge\":\"%s\",\"origin\":\"https://app.test\"}".formatted(type, challenge)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] device(int flags, int uses) throws GeneralSecurityException {
        return ByteBuffer.allocate(37).put(sha256("app.test".getBytes(StandardCharsets.UTF_8))).put((byte) flags)
                .putInt(uses).array();
    }

    private static byte[] sign(KeyPair key, byte[] device, byte[] client) throws GeneralSecurityException {
        final Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(key.getPrivate());
        signature.update(device);
        signature.update(sha256(client));
        return signature.sign();
    }

    private static byte[] sha256(byte[] data) throws GeneralSecurityException {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static String text(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
