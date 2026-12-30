package com.koinonia.access.model.gateways;

/** The browsers where someone is signed in. */
@FunctionalInterface
public interface WebSessions {
    void closeAll(String subject);
}
