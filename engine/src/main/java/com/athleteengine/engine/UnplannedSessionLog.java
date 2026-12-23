package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;

/**
 * What the Athlete logs for an Unplanned session: when it started, its minutes, its Session type
 * and its effort (CR-10). Session type and effort are required: an Unplanned session logged without
 * either would be a Missing log the Athlete could never complete, since Logged sessions cannot be
 * edited.
 */
public record UnplannedSessionLog(LocalDateTime start, int minutes, SessionType type, int effort) {
  public UnplannedSessionLog {
    requireNonNull(start);
    requireNonNull(type);
  }

  /** E.g. "Football · Match on 2026-12-20 at 09:00", as the engine's messages name it. */
  String describe() {
    return type.displayName() + " on " + start.toLocalDate() + " at " + start.toLocalTime();
  }
}
