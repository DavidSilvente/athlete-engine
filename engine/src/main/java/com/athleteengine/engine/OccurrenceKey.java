package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDate;

/**
 * What identifies a Session occurrence: its planned Session's id and its date, whatever that
 * Session's content in the Plan (ADR 0005).
 */
public record OccurrenceKey(String plannedSessionId, LocalDate date) {
  public OccurrenceKey {
    requireNonNull(plannedSessionId);
    requireNonNull(date);
  }

  /** E.g. "thu-boxing on 2026-12-17", as the engine's messages name the occurrence. */
  String describe() {
    return plannedSessionId + " on " + date;
  }
}
