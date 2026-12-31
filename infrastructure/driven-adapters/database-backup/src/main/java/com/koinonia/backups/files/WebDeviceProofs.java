package com.koinonia.backups.files;

import com.koinonia.backups.model.BackupException;
import com.koinonia.backups.model.DeviceAnswer;
import com.koinonia.backups.model.DeviceKey;
import com.koinonia.backups.model.gateways.DeviceProofs;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The steps of WebAuthn (W3C, level 3, 7.1 and 7.2) that a page of its own needs, with the cryptography of the JDK. The
 * maker of the device is not asked for, so its attestation is not read; the browser gives the key already as X.509.
 */
class WebDeviceProofs implements DeviceProofs {
    private static final int ES256 = -7;
    private static final int RS256 = -257;
    private static final int P256_BITS = 256;
    private static final int RSA_BITS = 2048;
    private static final int HASH = 32;
    /** Hash of the site, flags and count. */
    private static final int HEADER = HASH + 1 + Integer.BYTES;
    private static final int MODEL = 16;
    private static final int HANDLE_MAX = 1023;
    private static final int PRESENT = 0x01;
    /** They used their fingerprint, their face or the PIN of the device. Touching it is not enough. */
    private static final int UNLOCKED = 0x04;
    private static final int NEW_KEY = 0x40;

    private final String origin;
    private final String site;
    private final JsonMapper json;

    WebDeviceProofs(URI page, JsonMapper json) {
        this.origin = page.getScheme() + "://" + page.getAuthority();
        this.site = page.getHost();
        this.json = json;
    }

    @Override
    public String site() {
        return site;
    }

    @Override
    public byte[] checkNew(byte[] challenge, DeviceAnswer answer, DeviceKey.PublicKeyData key) {
        checkClient(answer.clientData(), "webauthn.create", challenge);
        checkDevice(answer.deviceData());
        read(key);
        final ByteBuffer data = ByteBuffer.wrap(answer.deviceData());
        if ((answer.deviceData()[HASH] & NEW_KEY) == 0 || data.remaining() < HEADER + MODEL + Short.BYTES) {
            throw BackupException.notProved();
        }
        data.position(HEADER + MODEL);
        final int length = Short.toUnsignedInt(data.getShort());
        if (length == 0 || length > HANDLE_MAX || length > data.remaining()) {
            throw BackupException.notProved();
        }
        final byte[] handle = new byte[length];
        data.get(handle);
        return handle;
    }

    @Override
    public long check(byte[] challenge, DeviceAnswer answer, byte[] signature, DeviceKey device) {
        checkClient(answer.clientData(), "webauthn.get", challenge);
        final long uses = checkDevice(answer.deviceData());
        // Many devices do not count, and always answer zero.
        if ((uses != 0 || device.uses() != 0) && uses <= device.uses()) {
            throw BackupException.notProved();
        }
        try {
            final Signature check = Signature.getInstance(
                    device.key().algorithm() == ES256 ? "SHA256withECDSA" : "SHA256withRSA");
            check.initVerify(read(device.key()));
            check.update(answer.deviceData());
            check.update(sha256(answer.clientData()));
            if (!check.verify(signature)) {
                throw BackupException.notProved();
            }
        } catch (GeneralSecurityException malformed) {
            throw refused(malformed);
        }
        return uses;
    }

    private void checkClient(byte[] clientData, String type, byte[] challenge) {
        final JsonNode said;
        final byte[] answered;
        try {
            said = json.readTree(clientData);
            answered = Base64.getUrlDecoder().decode(said.path("challenge").asString(""));
        } catch (JacksonException | IllegalArgumentException malformed) {
            throw refused(malformed);
        }
        if (!type.equals(said.path("type").asString("")) || !MessageDigest.isEqual(challenge, answered)
                || !origin.equals(said.path("origin").asString("")) || said.path("crossOrigin").asBoolean(false)) {
            throw BackupException.notProved();
        }
    }

    /** @return the count of uses */
    private long checkDevice(byte[] data) {
        if (data.length < HEADER) {
            throw BackupException.notProved();
        }
        final byte[] whose = new byte[HASH];
        final ByteBuffer read = ByteBuffer.wrap(data).get(whose);
        final int flags = read.get();
        if (!MessageDigest.isEqual(whose, sha256(site.getBytes(StandardCharsets.UTF_8)))
                || (flags & PRESENT) == 0 || (flags & UNLOCKED) == 0) {
            throw BackupException.notProved();
        }
        return Integer.toUnsignedLong(read.getInt());
    }

    private static PublicKey read(DeviceKey.PublicKeyData key) {
        try {
            final PublicKey read = switch (key.algorithm()) {
                case ES256 -> KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(key.encoded()));
                case RS256 -> KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(key.encoded()));
                default -> throw BackupException.notProved();
            };
            final boolean strong = switch (read) {
                case ECPublicKey curve -> curve.getParams().getOrder().bitLength() == P256_BITS;
                case RSAPublicKey rsa -> rsa.getModulus().bitLength() >= RSA_BITS;
                default -> false;
            };
            if (!strong) {
                throw BackupException.notProved();
            }
            return read;
        } catch (GeneralSecurityException malformed) {
            throw refused(malformed);
        }
    }

    private static BackupException refused(Exception cause) {
        final BackupException refused = BackupException.notProved();
        refused.initCause(cause);
        return refused;
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
