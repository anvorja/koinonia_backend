package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** From the code to the file, with a device made with the cryptography of the JDK and a real pg_dump. */
class BackupIntegrationTest extends IntegrationTest {
    private static final String BOSS = "0193f000-0000-7000-9000-000000000013";
    private static final String BACKUPS = "/api/v1/admin/backups";
    private static final String COPY = "{\"name\":\"copia.p7m\"}";
    private static final byte[] HANDLE = {5, 6, 7};
    private static final int UNLOCKED = 0x05;
    private static final int WITH_KEY = 0x45;

    @BeforeEach
    void clean() {
        jdbc.sql("DELETE FROM backups.device").update();
        jdbc.sql("DELETE FROM backups.permit").update();
        jdbc.sql("DELETE FROM backups.challenge").update();
        jdbc.sql("ALTER TABLE backups.event DISABLE TRIGGER USER").update();
        jdbc.sql("DELETE FROM backups.event").update();
        jdbc.sql("ALTER TABLE backups.event ENABLE TRIGGER USER").update();
    }

    @Test
    void aCopyNeedsTheCodeAndTheDevice() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        final KeyPair key = generator.generateKeyPair();
        assertThat(post("/devices/question", BOSS, "")).hasStatus(409);
        final byte[] created = client("webauthn.create", question("/devices/question"));
        assertThat(post("/devices", JUST_NOW + BOSS, """
                {"name":"PC","signed":true,"clientData":"%s","deviceData":"%s","publicKey":"%s","algorithm":-7}"""
                .formatted(text(created), text(ByteBuffer.allocate(37 + 16 + 2 + 3).put(device(WITH_KEY, 0))
                        .put(new byte[16]).putShort((short) 3).put(HANDLE).array()),
                        text(key.getPublic().getEncoded())))).hasStatus(204);
        assertThat(post("/copies", BOSS, COPY)).hasStatus(409);

        final byte[] asked = client("webauthn.get", question("/permit/question"));
        final byte[] answered = device(UNLOCKED, 1);
        final String permit = """
                {"handle":"%s","clientData":"%s","deviceData":"%s","signature":"%s"}""".formatted(text(HANDLE),
                text(asked), text(answered), text(sign(key, answered, asked)));
        assertThat(post("/permit", JUST_NOW + BOSS, permit)).hasStatus(204);
        // Heard by someone else, it does not serve again.
        assertThat(post("/permit", JUST_NOW + BOSS, permit)).hasStatus(422);

        final MvcTestResult copy = post("/copies", BOSS, COPY);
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
                    .containsExactly("COPY_MADE", "REFUSED", "PERMITTED", "DEVICE_ADDED");
            assertThat(body).extractingPath("$[0].copy.delivered").isEqualTo(true);
            assertThat(body).extractingPath("$[0].copy.name").isEqualTo("copia.p7m");
            assertThat(body).extractingPath("$[0].device").isEqualTo("PC");
            assertThat(body).extractingPath("$[0].browser").isEqualTo("Firefox 146");
            assertThat(body).extractingPath("$[0].system").isEqualTo("Linux");
            assertThat(body).extractingPath("$[0].address").isEqualTo("127.0.0.1");
        });
        assertThat(post("/copies", BOSS, COPY)).hasStatus(429);
        // Not even with the owner of the tables.
        for (final String change : List.of("UPDATE backups.event SET address = 'x'", "DELETE FROM backups.event",
                "TRUNCATE backups.event")) {
            assertThatThrownBy(() -> jdbc.sql(change).update()).hasMessageContaining("never changed");
        }
    }

    private MvcTestResult post(String path, String token, String body) {
        return mvc.post().uri(BACKUPS + path).with(bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64; rv:146.0) Gecko/20100101 Firefox/146.0")
                .content(body).exchange();
    }

    private String question(String path) throws Exception {
        return JsonPath.read(post(path, JUST_NOW + BOSS, "").getResponse().getContentAsString(), "$.challenge");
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
