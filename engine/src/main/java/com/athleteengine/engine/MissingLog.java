package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

/**
 * A recent Session the engine cannot reason about until the Athlete logs what is missing. The
 * Discipline is empty only for an Unplanned session logged without a Session type.
 *
 * @param unlogged the Session occurrence nothing was logged for, which the Athlete may log or mark
 *     as skipped; empty when the Missing log is an incomplete Logged session
 */
public record MissingLog(
    LocalDateTime sessionStart,
    Optional<Discipline> discipline,
    Set<Field> missing,
    Optional<SessionOccurrence> unlogged) {

  /** What the Athlete still has to log. */
  public enum Field {
    EFFORT,
    SESSION_TYPE
  }

  public MissingLog {
    requireNonNull(sessionStart);
    requireNonNull(discipline);
    requireNonNull(unlogged);
    missing = Set.copyOf(missing);
    if (missing.isEmpty()) {
      throw new IllegalArgumentException("nothing is missing");
    }
  }
}
