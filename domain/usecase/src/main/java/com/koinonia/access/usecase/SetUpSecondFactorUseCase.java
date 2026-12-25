package com.koinonia.access.usecase;

import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.gateways.SecondFactorDevices;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/** A person adds Koinonía to their authenticator app. The key is shown once and never kept here. */
public class SetUpSecondFactorUseCase {
    private static final Pattern CODE = Pattern.compile("\\d{6}");
    private static final Pattern SPACES = Pattern.compile("\\s");

    private final SecondFactorDevices devices;

    public SetUpSecondFactorUseCase(SecondFactorDevices devices) {
        this.devices = devices;
    }

    public boolean isPending(String accessToken) {
        return devices.findPending(accessToken).isPresent();
    }

    public Key begin(String accessToken) {
        final String email = devices.findPending(accessToken).orElseThrow(AccessException::secondFactorReady);
        return Key.of(devices.begin(accessToken), email);
    }

    public void confirm(String accessToken, String code) {
        final String clean = SPACES.matcher(Optional.ofNullable(code).orElse("")).replaceAll("");
        if (!CODE.matcher(clean).matches() || !devices.confirm(accessToken, clean)) {
            throw AccessException.wrongCode();
        }
    }

    /** @param uri what the QR code has inside */
    public record Key(String secret, String uri) {
        static Key of(String secret, String email) {
            final String name = encode("Koinonía");
            return new Key(secret, "otpauth://totp/" + name + ":" + encode(email) + "?secret=" + secret
                    + "&issuer=" + name);
        }

        private static String encode(String text) {
            return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
        }

        @Override
        public String toString() {
            return "Key[hidden]";
        }
    }
}
