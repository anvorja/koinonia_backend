package com.koinonia.backups.model;

import java.time.Instant;

/**
 * @param device the one that confirmed it
 * @param window mark of the session of the browser that may download. In any other one it does not serve
 */
public record Permission(Instant until, String device, String window) {
}
