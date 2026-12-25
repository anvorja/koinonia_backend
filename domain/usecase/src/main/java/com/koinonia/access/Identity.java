package com.koinonia.access;

import java.util.UUID;

/** What other modules may know about an account: how to name it, never what it can do. */
public record Identity(UUID id, String displayName, String code) {
}
