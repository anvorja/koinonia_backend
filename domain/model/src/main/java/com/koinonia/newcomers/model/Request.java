package com.koinonia.newcomers.model;

import com.koinonia.shared.PhoneNumber;
import java.util.EnumSet;
import java.util.Set;

/**
 * What someone new says about themselves.
 *
 * @param phone   {@code null} when they do not want to be called
 * @param message only for who accompanies them
 */
public record Request(Channel channel, String phone, Set<Interest> interests, String message) {
    public static final int MESSAGE_MAX = 300;

    public Request {
        interests = Set.copyOf(interests);
    }

    public static Request of(Channel channel, String phone, Set<Interest> interests, String message) {
        if (channel == null) {
            throw NewcomerException.invalid("Elige cómo prefieres que te contactemos.");
        }
        final String clean = message == null ? "" : message.strip();
        if (clean.length() > MESSAGE_MAX) {
            throw NewcomerException.invalid("Mensaje: escribe hasta " + MESSAGE_MAX + " caracteres.");
        }
        return new Request(channel, phone(channel, phone),
                interests == null || interests.isEmpty() ? EnumSet.noneOf(Interest.class) : interests,
                clean.isEmpty() ? null : clean);
    }

    /** One that is not needed is not kept. */
    private static String phone(Channel channel, String given) {
        return channel.needsPhone()
                ? PhoneNumber.clean(given).orElseThrow(() -> NewcomerException.invalid(PhoneNumber.HELP)) : null;
    }

    @Override
    public String toString() {
        return "Request[hidden]";
    }
}
