package com.koinonia.notices.push;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Service account that may only send messages. It proves who it is by signing, so the key never travels. */
final class FirebaseKey {
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final Duration VALID = Duration.ofMinutes(30);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Account account;
    private final PrivateKey key;

    private FirebaseKey(Account account, PrivateKey key) {
        this.account = account;
        this.key = key;
    }

    /** The server does not start with a key that cannot work. The error never shows it. */
    static FirebaseKey read(String base64) {
        try {
            final Account account = JSON.readValue(Base64.getDecoder().decode(base64.strip()), Account.class);
            final String body = account.privateKey().replaceAll("-----[A-Z ]+-----|\\s", "");
            return new FirebaseKey(account, KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(body))));
        } catch (JacksonException | IllegalArgumentException | GeneralSecurityException
                 | NullPointerException wrong) {
            throw new IllegalStateException("FIREBASE_KEY is not a service account key in base64: "
                    + wrong.getClass().getSimpleName());
        }
    }

    String projectId() {
        return account.projectId();
    }

    String tokenUri() {
        return account.tokenUri();
    }

    String assertion(Instant now) {
        final String claims = JSON.writeValueAsString(new Claims(account.clientEmail(), SCOPE, account.tokenUri(),
                now.getEpochSecond(), now.plus(VALID).getEpochSecond()));
        final String signed = encode("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + encode(claims.getBytes(StandardCharsets.UTF_8));
        try {
            final Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(key);
            signature.update(signed.getBytes(StandardCharsets.UTF_8));
            return signed + "." + encode(signature.sign());
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private record Claims(String iss, String scope, String aud, long iat, long exp) {
    }

    private record Account(@JsonProperty("project_id") String projectId,
                           @JsonProperty("client_email") String clientEmail,
                           @JsonProperty("private_key") String privateKey,
                           @JsonProperty("token_uri") String tokenUri) {
    }
}
