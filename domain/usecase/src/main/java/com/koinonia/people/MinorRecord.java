package com.koinonia.people;

import java.time.LocalDate;
import java.util.UUID;

/** What the person who represents a minor reads about them. */
public record MinorRecord(UUID id, String legalName, LocalDate birthDate, LocalDate attendingSince,
                          LocalDate baptizedOn) {
}
