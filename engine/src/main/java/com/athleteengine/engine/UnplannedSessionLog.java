package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.OptionalInt;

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

  /** The minute it started in: the Athlete logs at most one Unplanned session per minute. */
  LocalDateTime minute() {
    return start.truncatedTo(ChronoUnit.MINUTES);
  }

  /**
   * Whether {@code logged} is this log: an Unplanned session with the same start, to the minute,
   * minutes, effort and Session type, its Discipline and name compared ignoring case as the
   * Athlete's Session types are, and its Demand profile exactly.
   */
  boolean isLoggedAs(LoggedSession logged) {
    return logged.plannedSessionId().isEmpty()
        && logged.start().truncatedTo(ChronoUnit.MINUTES).equals(minute())
        && logged.minutes() == minutes
        && logged.effort().equals(OptionalInt.of(effort))
        && logged.type().filter(this::isOfType).isPresent();
  }

  private boolean isOfType(SessionType logged) {
    return logged.discipline().name().equalsIgnoreCase(type.discipline().name())
        && logged.name().equalsIgnoreCase(type.name())
        && logged.demandProfile().equals(type.demandProfile());
  }

  /** E.g. "Football · Match on 2026-12-20 at 09:00", as the engine's messages name it. */
  String describe() {
    return type.displayName() + " on " + start.toLocalDate() + " at " + start.toLocalTime();
  }
}
