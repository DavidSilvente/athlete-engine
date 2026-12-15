package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDate;

/**
 * What identifies a Session occurrence: its planned Session's id and its date, whatever that
 * Session's content in the Plan (ADR 0005).
 */
record OccurrenceKey(String plannedSessionId, LocalDate date) {
  OccurrenceKey {
    requireNonNull(plannedSessionId);
    requireNonNull(date);
  }
}
