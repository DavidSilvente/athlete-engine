package com.athleteengine.engine;

import static java.util.Objects.requireNonNull;

import java.util.Locale;

/**
 * A repository's refusal to log or skip a Session occurrence that is already logged or skipped in a
 * way that conflicts: a Session occurrence is either logged or skipped, never both, and logged at
 * most once. The repositories hold this rule atomically, so it also stops concurrent requests that
 * both passed the {@link Logbook}'s up-front checks.
 */
public final class OccurrenceConflictException extends RuntimeException {

  /** What the occurrence already is. */
  public enum Existing {
    LOGGED,
    SKIPPED
  }

  private final OccurrenceKey key;
  private final Existing existing;

  public OccurrenceConflictException(OccurrenceKey key, Existing existing) {
    super(
        requireNonNull(key).plannedSessionId()
            + " on "
            + key.date()
            + " is already "
            + requireNonNull(existing).name().toLowerCase(Locale.ROOT));
    this.key = key;
    this.existing = existing;
  }

  public OccurrenceKey key() {
    return key;
  }

  public Existing existing() {
    return existing;
  }
}
