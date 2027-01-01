package com.koinonia.backups.api;

import com.koinonia.backups.model.Origin;
import com.koinonia.backups.model.gateways.RequestOrigin;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/** The server only believes the address that its own proxy gives. */
@Component
class WebRequestOrigin implements RequestOrigin {
    private final HttpServletRequest request;

    /** @param request of whoever is asking at each moment */
    WebRequestOrigin(HttpServletRequest request) {
        this.request = request;
    }

    @Override
    public Origin current() {
        return new Origin(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }

    /** The database keeps this mark: with the name of the session itself, whoever read it could get in. */
    @Override
    public Optional<String> window() {
        final HttpSession session = request.getHeader(HttpHeaders.AUTHORIZATION) == null
                ? request.getSession(false) : null;
        return Optional.ofNullable(session).map(HttpSession::getId).map(WebRequestOrigin::mark);
    }

    private static String mark(String name) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(name.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
