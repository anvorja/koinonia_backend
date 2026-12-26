package com.koinonia.access.model.gateways;

import java.util.Set;

/**
 * People of the software company who run the platform. They come from the configuration of the server and never
 * from the database, so nobody can add, change or remove one from inside the application.
 */
public interface SuperAdmins {
    Set<String> subjects();

    default boolean includes(String subject) {
        return subjects().contains(subject);
    }
}
