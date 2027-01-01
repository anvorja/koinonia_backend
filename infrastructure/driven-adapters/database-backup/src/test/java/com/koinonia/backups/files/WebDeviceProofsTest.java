package com.koinonia.backups.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.backups.model.BackupException;
import com.koinonia.backups.model.DeviceAnswer;
import com.koinonia.backups.model.DeviceKey;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.RSAPublicKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

/** A device made with the cryptography of the JDK. */
class WebDeviceProofsTest {
    private static final String CREATE = "webauthn.create";
    private static final String GET = "webauthn.get";
    private static final String PAGE = "https://app.test";
    private static final String SITE = "app.test";
    private static final byte[] CHALLENGE = {1, 2, 3, 4};
    private static final byte[] HANDLE = {5, 6, 7};
    private static final int UNLOCKED = 0x05;
    private static final int WITH_KEY = 0x45;

    private final WebDeviceProofs proofs = new WebDeviceProofs(URI.create(PAGE), JsonMapper.shared());

    @Test
    void readsTheHandleOfANewKey() throws GeneralSecurityException {
        final DeviceKey.PublicKeyData key = data(curve("secp256r1"), -7);
        assertThat(proofs.site()).isEqualTo(SITE);
        assertThat(proofs.checkNew(CHALLENGE, created(WITH_KEY, HANDLE, 3), key)).isEqualTo(HANDLE);
        refuses(() -> proofs.checkNew(CHALLENGE, created(UNLOCKED, HANDLE, 3), key));
        refuses(() -> proofs.checkNew(CHALLENGE, created(0x41, HANDLE, 3), key));
        refuses(() -> proofs.checkNew(CHALLENGE, created(WITH_KEY, HANDLE, 900), key));
        refuses(() -> proofs.checkNew(CHALLENGE, created(WITH_KEY, new byte[0], 0), key));
        refuses(() -> proofs.checkNew(CHALLENGE, new DeviceAnswer(client(CREATE, CHALLENGE, PAGE, false),
                device(SITE, WITH_KEY, 0)), key));
        refuses(() -> proofs.checkNew(CHALLENGE, new DeviceAnswer(client(GET, CHALLENGE, PAGE, false),
                created(WITH_KEY, HANDLE, 3).deviceData()), key));
    }

    @Test
    void onlyStrongKeysOfTheExpectedKind() throws GeneralSecurityException {
        final PublicKey small = KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(
                BigInteger.TWO.pow(1023).add(BigInteger.ONE), BigInteger.valueOf(65_537)));
        final DeviceAnswer answer = created(WITH_KEY, HANDLE, 3);
        for (final DeviceKey.PublicKeyData weak : new DeviceKey.PublicKeyData[] {
            new DeviceKey.PublicKeyData(small.getEncoded(), -257),
            data(curve("secp384r1"), -7), data(curve("secp256r1"), -257),
            data(curve("secp256r1"), -8), new DeviceKey.PublicKeyData(new byte[] {1}, -7)}) {
            refuses(() -> proofs.checkNew(CHALLENGE, answer, weak));
        }
    }

    @Test
    void acceptsItsOwnSignatureWithEitherKind() throws GeneralSecurityException {
        final KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        final KeyPair windows = rsa.generateKeyPair();
        final KeyPair phone = curve("secp256r1");
        final DeviceAnswer answer = new DeviceAnswer(client(GET, CHALLENGE, PAGE, false), device(SITE, UNLOCKED, 9));
        assertThat(proofs.check(CHALLENGE, answer, sign("SHA256withRSA", windows, answer), key(windows, -257, 8)))
                .isEqualTo(9);
        final byte[] signature = sign("SHA256withECDSA", phone, answer);
        assertThat(proofs.check(CHALLENGE, answer, signature, key(phone, -7, 0))).isEqualTo(9);
        // Signed by another device, a copied key, and a signature that is not one.
        refuses(() -> proofs.check(CHALLENGE, answer, signature, key(curve("secp256r1"), -7, 0)));
        refuses(() -> proofs.check(CHALLENGE, answer, signature, key(phone, -7, 9)));
        refuses(() -> proofs.check(CHALLENGE, answer, new byte[] {1}, key(phone, -7, 0)));
        final DeviceAnswer uncounted = new DeviceAnswer(answer.clientData(), device(SITE, UNLOCKED, 0));
        assertThat(proofs.check(CHALLENGE, uncounted, sign("SHA256withECDSA", phone, uncounted), key(phone, -7, 0)))
                .isZero();
    }

    /** All well signed: what is wrong is what they say. */
    @ParameterizedTest
    @CsvSource({
        "webauthn.create, https://app.test, false, app.test, 5",
        "webauthn.get, https://evil.test, false, app.test, 5",
        "webauthn.get, http://app.test, false, app.test, 5",
        "webauthn.get, https://app.test, true, app.test, 5",
        "webauthn.get, https://app.test, false, evil.test, 5",
        "webauthn.get, https://app.test, false, app.test, 1",
        "webauthn.get, https://app.test, false, app.test, 4"})
    void refusesWhatIsForAnotherPageOrWithoutUnlocking(String type, String origin, boolean crossed, String site,
                                                       int flags) throws GeneralSecurityException {
        final KeyPair phone = curve("secp256r1");
        final DeviceAnswer answer = new DeviceAnswer(client(type, CHALLENGE, origin, crossed), device(site, flags, 1));
        final byte[] signature = sign("SHA256withECDSA", phone, answer);
        refuses(() -> proofs.check(CHALLENGE, answer, signature, key(phone, -7, 0)));
    }

    @Test
    void refusesAnotherChallengeAndWhatIsNotReadable() throws GeneralSecurityException {
        final DeviceKey device = key(curve("secp256r1"), -7, 0);
        final byte[] good = device(SITE, UNLOCKED, 1);
        for (final byte[] client : new byte[][] {client(GET, new byte[] {9}, PAGE, false), "no".getBytes(
                StandardCharsets.UTF_8), "{\"challenge\":\"**\"}".getBytes(StandardCharsets.UTF_8), new byte[0]}) {
            refuses(() -> proofs.check(CHALLENGE, new DeviceAnswer(client, good), new byte[] {1}, device));
        }
        refuses(() -> proofs.check(CHALLENGE, new DeviceAnswer(client(GET, CHALLENGE, PAGE, false), new byte[5]),
                new byte[] {1}, device));
    }

    private static void refuses(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(BackupException.class).extracting("code")
                .isEqualTo("DEVICE_NOT_PROVED");
    }

    private static DeviceAnswer created(int flags, byte[] handle, int length) {
        final ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.writeBytes(device(SITE, flags, 0));
        data.writeBytes(new byte[16]);
        data.writeBytes(ByteBuffer.allocate(2).putShort((short) length).array());
        data.writeBytes(handle);
        return new DeviceAnswer(client(CREATE, CHALLENGE, PAGE, false), data.toByteArray());
    }

    private static byte[] client(String type, byte[] challenge, String origin, boolean crossed) {
        return ("{\"type\":\"%s\",\"challenge\":\"%s\",\"origin\":\"%s\",\"crossOrigin\":%s}").formatted(type,
                Base64.getUrlEncoder().withoutPadding().encodeToString(challenge), origin, crossed)
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] device(String site, int flags, int uses) {
        return ByteBuffer.allocate(37).put(sha256(site.getBytes(StandardCharsets.UTF_8))).put((byte) flags)
                .putInt(uses).array();
    }

    private static byte[] sign(String how, KeyPair key, DeviceAnswer answer) throws GeneralSecurityException {
        final Signature signature = Signature.getInstance(how);
        signature.initSign(key.getPrivate());
        signature.update(answer.deviceData());
        signature.update(sha256(answer.clientData()));
        return signature.sign();
    }

    private static KeyPair curve(String name) throws GeneralSecurityException {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec(name));
        return generator.generateKeyPair();
    }

    private static DeviceKey.PublicKeyData data(KeyPair pair, int algorithm) {
        return new DeviceKey.PublicKeyData(pair.getPublic().getEncoded(), algorithm);
    }

    private static DeviceKey key(KeyPair pair, int algorithm, long uses) {
        return new DeviceKey(UUID.randomUUID(), UUID.randomUUID(), "PC", HANDLE, data(pair, algorithm), uses,
                Instant.EPOCH, Instant.EPOCH, null);
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
