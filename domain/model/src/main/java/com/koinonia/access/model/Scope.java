package com.koinonia.access.model;

import java.util.UUID;

/**
 * One group, ministry or sector where a role applies. It only says that it exists and how it is called; everything
 * else will belong to its own module, which will use the same id.
 */
public record Scope(UUID id, ScopeKind kind, String name) {
    public static final int NAME_MAX = 80;
    private static final int NAME_MIN = 2;

    public static Scope create(ScopeKind kind, String name) {
        return new Scope(UUID.randomUUID(), kind, cleanName(name));
    }

    public static String cleanName(String name) {
        final String clean = name == null ? "" : name.strip().replaceAll("\\s+", " ");
        if (clean.length() < NAME_MIN || clean.length() > NAME_MAX) {
            throw ScopeException.invalidName();
        }
        return clean;
    }
}
