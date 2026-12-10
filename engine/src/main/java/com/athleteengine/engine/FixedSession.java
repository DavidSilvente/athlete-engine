package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;

/**
 * A Session whose day and time are set by someone else. No Prescription; its Session type may only
 * be known once it is logged.
 */
public record FixedSession(
    String id, Discipline discipline, DayOfWeek day, LocalTime time, Duration duration)
    implements PlannedSession {
  public FixedSession {
    requireNonNull(id);
    requireNonNull(discipline);
    requireNonNull(day);
    requireNonNull(time);
    requireNonNull(duration);
  }
}
