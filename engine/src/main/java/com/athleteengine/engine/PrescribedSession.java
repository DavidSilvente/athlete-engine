package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;

/** A non-fixed planned Session: the only kind the engine may adjust. */
public record PrescribedSession(
    String id,
    SessionType type,
    DayOfWeek day,
    LocalTime time,
    Duration duration,
    Prescription prescription)
    implements PlannedSession {
  public PrescribedSession {
    requireNonNull(id);
    requireNonNull(type);
    requireNonNull(day);
    requireNonNull(time);
    requireNonNull(duration);
    requireNonNull(prescription);
  }

  @Override
  public Discipline discipline() {
    return type.discipline();
  }
}
