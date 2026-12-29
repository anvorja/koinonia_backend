package com.koinonia.family;

import java.util.UUID;

/** Someone under 18 whom an adult represents. @param id of the minor, the same for every adult who represents them */
public record Ward(UUID id, String firstName) {
}
