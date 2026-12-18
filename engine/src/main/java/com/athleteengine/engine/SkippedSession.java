package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDate;

/**
 * A Session occurrence the Athlete marks as not done, before or after its time. It adds no load, is
 * never a Missing log, and the engine neither adjusts it nor exchanges with it.
 */
public record SkippedSession(String plannedSessionId, LocalDate date) {
  public SkippedSession {
    requireNonNull(plannedSessionId);
    requireNonNull(date);
  }

  /** The key of the Session occurrence this skips. */
  public OccurrenceKey occurrenceKey() {
    return new OccurrenceKey(plannedSessionId, date);
  }

  boolean isOf(SessionOccurrence occurrence) {
    return occurrenceKey().equals(occurrence.key());
  }
}
