package com.koinonia.groups.model;

import java.time.LocalDate;
import java.util.UUID;

/** Whether someone plans to go, only if they want to say it. Nobody writes it for them, nor who was there. */
public record Attendance(UUID groupId, UUID accountId, LocalDate day, boolean going) {
}
