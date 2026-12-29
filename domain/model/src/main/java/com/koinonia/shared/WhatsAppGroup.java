package com.koinonia.shared;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Invitation to a group that a leader made outside the application. Any other address could be a trap. */
public final class WhatsAppGroup {
    public static final String HELP =
            "Grupo de WhatsApp: pega el enlace de invitación, que empieza por https://chat.whatsapp.com/.";
    private static final Pattern LINK =
            Pattern.compile("https://chat\\.whatsapp\\.com/(?:invite/)?([A-Za-z0-9_-]{10,60})/?(?:\\?\\S{0,200})?");

    private WhatsAppGroup() {
    }

    public static boolean isNone(String given) {
        return given == null || given.isBlank();
    }

    /** Without what WhatsApp adds to know who shared it. Empty when it is not one of its invitations. */
    public static Optional<String> clean(String given) {
        final Matcher found = LINK.matcher(given.strip());
        return found.matches() ? Optional.of("https://chat.whatsapp.com/" + found.group(1)) : Optional.empty();
    }
}
