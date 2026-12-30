package com.koinonia.welcome.model;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** Some hours of one day of the week in which the office attends. A day may have more than one. */
public record OfficeHour(DayOfWeek day, LocalTime opens, LocalTime closes) {
}
