package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * A repository's refusal to log an Unplanned session when one is already logged starting in the
 * same minute: the Athlete logs at most one per start, to the minute. The repository holds this
 * rule atomically, so it also stops concurrent requests that both passed the {@link Logbook}'s
 * up-front check.
 */
public final class UnplannedSessionConflictException extends RuntimeException {

  private final LocalDateTime start;

  public UnplannedSessionConflictException(LocalDateTime start) {
    super(
        "An Unplanned session starting at "
            + requireNonNull(start).truncatedTo(ChronoUnit.MINUTES)
            + " is already logged");
    this.start = start;
  }

  /** The start of the Unplanned session refused. */
  public LocalDateTime start() {
    return start;
  }
}
