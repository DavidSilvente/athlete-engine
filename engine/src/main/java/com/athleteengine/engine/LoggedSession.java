package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A Session the Athlete actually did. Linked to a planned Session by id, or an Unplanned session
 * when {@code plannedSessionId} is empty. Effort is the CR-10 rating; the type may be left empty
 * when the planned Session already fixes it.
 */
public record LoggedSession(
    LocalDateTime start,
    int minutes,
    Optional<SessionType> type,
    OptionalInt effort,
    Optional<String> plannedSessionId) {
  public LoggedSession {
    requireNonNull(start);
    requireNonNull(type);
    requireNonNull(effort);
    requireNonNull(plannedSessionId);
    if (minutes < 1) {
      throw new IllegalArgumentException("minutes must be at least 1: " + minutes);
    }
    effort.ifPresent(e -> {
      if (e < 0 || e > 10) {
        throw new IllegalArgumentException("effort must be on the CR-10 scale: " + e);
      }
    });
  }

  /**
   * The key of the Session occurrence this is a log of: its planned Session and the day it started;
   * empty for an Unplanned session.
   */
  public Optional<OccurrenceKey> occurrenceKey() {
    return plannedSessionId.map(id -> new OccurrenceKey(id, start.toLocalDate()));
  }

  /**
   * The Session load: effort (CR-10) × minutes, in arbitrary units. Empty (not 0) when no effort
   * was logged; effort 0 gives a real load of 0. Per ADR 0001 it feeds load trends only; no
   * Adjustment reads it.
   */
  public OptionalInt sessionLoad() {
    return effort.isPresent() ? OptionalInt.of(effort.getAsInt() * minutes) : OptionalInt.empty();
  }
}
